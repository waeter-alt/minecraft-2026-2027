package fr.kodistan.interregne.ecurie;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.ecurie.hutte.EcurieHutte;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * The player's horses shown in the boxes of their own town's Écurie: computed here, drawn by the client without any entity
 * (client/ecurie/ExpositionClient). Each member gets only their own horses; a visitor of another town gets nothing, and sees
 * empty boxes.
 * <p>
 * Sent right after anything that moves a horse in or out of its box (the stables' actions, the whistle, a wound), and checked
 * every {@link #FILET} ticks for the rest (the hut built, raised, moved or torn down, a town joined or left, a look changed by
 * hand and photographed as the body left): that check only reads what is kept ({@link Monture#apparence()}, never a horse
 * rebuilt) and sends only when the signature changed.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class EcurieVille
{
    /** Ticks between two checks of one player. */
    public static final int FILET = 10;

    /** By default the town of the boxes' window ({@link EcurieService#villeDe}): the same stand-in in a test that sets only that one. */
    public static final BiFunction<MinecraftServer, UUID, IColony> VILLE_DU_JOUEUR = (server, joueur) -> EcurieService.villeDe.apply(server, joueur);
    public static final BiConsumer<ServerPlayer, EcurieExpositionPayload> RESEAU = (player, payload) -> PacketDistributor.sendToPlayer(player, payload);

    /** The town a player is a member of. The GameTest server has no town: its tests put a stand-in here, and put this back. */
    public static BiFunction<MinecraftServer, UUID, IColony> villeDe = VILLE_DU_JOUEUR;
    /** How an exhibition leaves for its player: the GameTests catch it here, and put this back. */
    public static BiConsumer<ServerPlayer, EcurieExpositionPayload> envoi = RESEAU;

    /** The signature of the last exhibition each player got; forgotten when what the client holds may no longer be it. */
    private static final Map<UUID, Integer> SIGNATURES = new ConcurrentHashMap<>();

    private EcurieVille()
    {
    }

    /** What this player is shown: empty without a town, without a built Écurie, or without the horse mod. */
    public static Optional<EcurieExpositionPayload> exposition(final ServerPlayer player)
    {
        return exposition(player.getUUID(), villeDe.apply(player.server, player.getUUID()), EcurieData.get(player.server).trouver(player.getUUID()));
    }

    /** The same from what it rests on, so a test can give it a town; {@code ecurie} null: a player who never had a horse. */
    public static Optional<EcurieExpositionPayload> exposition(final UUID joueur, @Nullable final IColony ville, @Nullable final EcurieData.Ecurie ecurie)
    {
        final IBuilding hutte = ville == null || !Montures.disponible() ? null : hutte(ville);
        if (hutte == null)
        {
            return Optional.empty();
        }
        final int niveau = Math.min(hutte.getBuildingLevel(), Ecuries.NIVEAU_MAX);
        final List<Optional<EcurieExpositionPayload.Apparence>> chevaux = parRang(ecurie, Ecuries.places(niveau));
        final List<EcurieExpositionPayload.Box> boxes = new ArrayList<>();
        for (int rang = 0; rang < chevaux.size(); rang++)
        {
            final EcurieAncres.Ancre ancre = EcurieAncres.rang(rang);
            if (ancre != null)
            {
                final EcurieAncres.Pose pose = EcurieAncres.monde(hutte.getPosition(), hutte.getRotationMirror(), ancre);
                boxes.add(new EcurieExpositionPayload.Box(rang, pose.pos().x, pose.pos().y, pose.pos().z, pose.lacet(), chevaux.get(rang)));
            }
        }
        final BannerPatternLayers armes = ville.getColonyFlag();
        return Optional.of(new EcurieExpositionPayload(ville.getDimension(), hutte.getPosition(), niveau, total(ecurie),
          Optional.of(armes == null ? BannerPatternLayers.EMPTY : armes), List.copyOf(boxes)));
    }

    /**
     * The town's Écurie: the highest built level if an old world or a test command left two ({@link Montures#niveau}), the
     * others being refused by UniqueHuts. Null if none is built.
     */
    @Nullable
    public static IBuilding hutte(final IColony ville)
    {
        IBuilding meilleure = null;
        for (final IBuilding building : ville.getBuildingManager().getBuildings().values())
        {
            if (building.getBuildingType() == EcurieHutte.ENTRY.get() && building.getBuildingLevel() >= 1
                  && (meilleure == null || building.getBuildingLevel() > meilleure.getBuildingLevel()))
            {
                meilleure = building;
            }
        }
        return meilleure;
    }

    /**
     * The horse in each of the {@code places} boxes, rank = its index among the player's horses (the order of the boxes'
     * window): one that is out leaves its box empty, a resting one is in it; beyond the player's horses, empty.
     */
    public static List<Optional<EcurieExpositionPayload.Apparence>> parRang(@Nullable final EcurieData.Ecurie ecurie, final int places)
    {
        final List<Optional<EcurieExpositionPayload.Apparence>> chevaux = new ArrayList<>(places);
        for (int rang = 0; rang < places; rang++)
        {
            final Monture monture = ecurie == null || rang >= ecurie.montures.size() ? null : ecurie.montures.get(rang);
            chevaux.add(monture == null || monture.dehors() ? Optional.empty() : Optional.of(new EcurieExpositionPayload.Apparence(monture.race, monture.apparence())));
        }
        return chevaux;
    }

    /** Every horse the player owns, those out and those beyond the places included. */
    public static int total(@Nullable final EcurieData.Ecurie ecurie)
    {
        return ecurie == null ? 0 : ecurie.montures.size();
    }

    // ------------------------------------------------------------------------------------------------ Sending

    /** Sends this player what they are shown now, whatever they had. */
    public static void envoyer(final ServerPlayer player)
    {
        final EcurieExpositionPayload payload = calculer(player);
        SIGNATURES.put(player.getUUID(), payload.hashCode());
        envoi.accept(player, payload);
    }

    /** The safety net: sends only if what the player is shown changed since the last time. True if it sent. */
    public static boolean filet(final ServerPlayer player)
    {
        final EcurieExpositionPayload payload = calculer(player);
        final Integer avant = SIGNATURES.put(player.getUUID(), payload.hashCode());
        if (avant != null && avant == payload.hashCode())
        {
            return false;
        }
        envoi.accept(player, payload);
        return true;
    }

    private static EcurieExpositionPayload calculer(final ServerPlayer player)
    {
        final EcurieData.Ecurie ecurie = EcurieData.get(player.server).trouver(player.getUUID());
        return exposition(player.getUUID(), villeDe.apply(player.server, player.getUUID()), ecurie).orElseGet(() -> EcurieExpositionPayload.aucune(total(ecurie)));
    }

    /** What the client holds may no longer be the last thing sent: the next check sends everything again. */
    public static void oublier(final UUID joueur)
    {
        SIGNATURES.remove(joueur);
    }

    /** Has this player's last exhibition been remembered? For the tests. */
    public static boolean connu(final UUID joueur)
    {
        return SIGNATURES.containsKey(joueur);
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final int tick = event.getServer().getTickCount();
        for (final ServerPlayer player : event.getServer().getPlayerList().getPlayers())
        {
            // Spread over the ticks: one player in ten each tick, not everybody on the same one
            if (Math.floorMod(tick + player.getId(), FILET) == 0)
            {
                filet(player);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        oublier(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onChangeDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        oublier(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event)
    {
        oublier(event.getEntity().getUUID());
    }
}
