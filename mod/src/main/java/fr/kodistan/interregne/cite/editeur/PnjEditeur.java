package fr.kodistan.interregne.cite.editeur;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.editeur.PnjEcarts.Ecart;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server side of the NPC editor (key F7 on the client): who is in the editor mode, and every move, reset and undo,
 * checked again here each time (operator or Intendant, a city NPC within 64 blocks, at most 16 blocks from its marker).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PnjEditeur
{
    public static final double PORTEE = 64;

    private static final Set<UUID> EN_EDITION = ConcurrentHashMap.newKeySet();

    public record Resultat(boolean ok, String message)
    {
    }

    private PnjEditeur()
    {
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(PnjEditPayload.TYPE, PnjEditPayload.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player)
            {
                final Resultat result = handle(player, payload);
                PacketDistributor.sendToPlayer(player, new PnjEditStatePayload(enEdition(player), payload.entity(), result.ok(), result.message()));
            }
        });
        Net.toClient(r, PnjEditStatePayload.TYPE, PnjEditStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.editeur.PnjEditorMode.receive(p));
    }

    public static boolean enEdition(final Player player)
    {
        return EN_EDITION.contains(player.getUUID());
    }

    /**
     * Operators and Intendants only: a move is written in the world and in the file every server shares, so creative alone
     * (any player a server puts in creative) is not enough (CIT-07).
     */
    public static boolean autorise(final ServerPlayer player)
    {
        return player.hasPermissions(2) || Empire.get(player.server).isIntendant(player.getUUID());
    }

    public static Resultat handle(final ServerPlayer player, final PnjEditPayload payload)
    {
        if (payload.action() == PnjEditPayload.QUITTER)
        {
            EN_EDITION.remove(player.getUUID());
            return new Resultat(true, "Éditeur de PNJ fermé.");
        }
        if (!autorise(player))
        {
            EN_EDITION.remove(player.getUUID());
            return new Resultat(false, "Éditeur de PNJ réservé aux opérateurs et aux Intendants.");
        }
        if (payload.action() == PnjEditPayload.ENTRER)
        {
            EN_EDITION.add(player.getUUID());
            return new Resultat(true, "Éditeur de PNJ ouvert.");
        }
        final Entity entity = player.serverLevel().getEntity(payload.entity());
        if (!(entity instanceof ShopkeeperEntity keeper) || !keeper.isAlive() || !entity.getPersistentData().contains(CiteSpawns.TAG))
        {
            return new Resultat(false, "Ce n'est pas un PNJ de la cité.");
        }
        if (player.distanceToSqr(keeper) > PORTEE * PORTEE)
        {
            return new Resultat(false, "PNJ trop loin (64 blocs au plus).");
        }
        final String key = entity.getPersistentData().getString(CiteSpawns.TAG);
        Vec3 base = keeper.citeBase();
        if (base == null)
        {
            // An NPC made before the editor: its marker is where it stands now
            keeper.setCite(key, keeper.getX(), keeper.getY(), keeper.getZ(), keeper.getYRot());
            base = keeper.citeBase();
        }
        final Ecart ecart;
        switch (payload.action())
        {
            case PnjEditPayload.RESET -> ecart = Ecart.ORIGINE;
            case PnjEditPayload.SAVE, PnjEditPayload.UNDO_TO ->
            {
                if (payload.action() == PnjEditPayload.UNDO_TO && Float.isNaN(payload.yaw()))
                {
                    ecart = Ecart.ORIGINE;
                }
                else if (!PnjEcarts.dansLesBornes(payload.dx(), payload.dy(), payload.dz()) || !Float.isFinite(payload.yaw()))
                {
                    return new Resultat(false, "Trop loin de sa place d'origine (16 blocs au plus).");
                }
                else
                {
                    ecart = Ecart.of(payload.dx(), payload.dy(), payload.dz(), payload.yaw());
                }
            }
            default ->
            {
                return new Resultat(false, "Action inconnue.");
            }
        }
        if (ecart.origine())
        {
            keeper.place(base.x, base.y, base.z, keeper.citeBaseYaw(), false);
        }
        else
        {
            keeper.place(base.x + ecart.dx(), base.y + ecart.dy(), base.z + ecart.dz(), ecart.lacet(), true);
        }
        PnjPositions.get(player.server).put(key, ecart);
        NeoForge.EVENT_BUS.post(new PnjPositions.Changed(player.serverLevel(), key));
        final String name = keeper.getCustomName() == null ? key : keeper.getCustomName().getString();
        return new Resultat(true, switch (payload.action())
        {
            case PnjEditPayload.SAVE -> name + " enregistré.";
            case PnjEditPayload.RESET -> name + " remis à sa place d'origine.";
            default -> name + " : modification annulée.";
        });
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        EN_EDITION.remove(event.getEntity().getUUID());
    }
}
