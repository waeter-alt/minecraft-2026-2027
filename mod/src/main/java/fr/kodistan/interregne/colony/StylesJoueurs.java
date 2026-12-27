package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.network.StyleChoisiPayload;
import fr.kodistan.interregne.network.StyleEtatPayload;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The style each player chose in this world, saved with it (overworld). It used to be a file of the player's computer, by
 * save folder or server address: a new world of the same name, or a server reinstalled at the same address, inherited the
 * old choice, and a new player never saw the gallery (R28).
 */
public final class StylesJoueurs extends SavedData
{
    public static final String NAME = "interregne_styles";

    private final Map<UUID, String> styles = new LinkedHashMap<>();

    public static StylesJoueurs get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(StylesJoueurs::new, StylesJoueurs::load, null), NAME);
    }

    /** The style he chose here, empty when he has not. */
    public String de(final UUID joueur)
    {
        return styles.getOrDefault(joueur, "");
    }

    public void choisir(final UUID joueur, final String pack)
    {
        if (!pack.isBlank() && !pack.equals(styles.put(joueur, pack)))
        {
            setDirty();
        }
    }

    /**
     * He joins a town: its style is his from now on, whatever he had chosen while alone. A style picked afterwards holds.
     */
    public static void rejointVille(final MinecraftServer server, final UUID joueur)
    {
        final StylesJoueurs data = get(server);
        if (data.styles.remove(joueur) != null)
        {
            data.setDirty();
            final ServerPlayer enLigne = server.getPlayerList().getPlayer(joueur);
            if (enLigne != null)
            {
                PacketDistributor.sendToPlayer(enLigne, new StyleEtatPayload(""));
            }
        }
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final CompoundTag liste = new CompoundTag();
        styles.forEach((joueur, pack) -> liste.putString(joueur.toString(), pack));
        tag.put("styles", liste);
        return tag;
    }

    public static StylesJoueurs load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final StylesJoueurs data = new StylesJoueurs();
        final CompoundTag liste = tag.getCompound("styles");
        for (final String cle : liste.getAllKeys())
        {
            data.styles.put(UUID.fromString(cle), liste.getString(cle));
        }
        return data;
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Reseau
    {
        private Reseau()
        {
        }

        @SubscribeEvent
        public static void enregistrer(final RegisterPayloadHandlersEvent event)
        {
            event.registrar("1").playToServer(StyleChoisiPayload.TYPE, StyleChoisiPayload.STREAM_CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player)
                {
                    get(player.server).choisir(player.getUUID(), payload.pack());
                }
            });
            Net.toClient(event.registrar("1"), StyleEtatPayload.TYPE, StyleEtatPayload.STREAM_CODEC,
              p -> fr.kodistan.interregne.client.catalogue.ChoixStyle.recevoir(p));
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID)
    public static final class Connexion
    {
        private Connexion()
        {
        }

        @SubscribeEvent
        public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
        {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                PacketDistributor.sendToPlayer(player, new StyleEtatPayload(get(player.server).de(player.getUUID())));
            }
        }
    }
}
