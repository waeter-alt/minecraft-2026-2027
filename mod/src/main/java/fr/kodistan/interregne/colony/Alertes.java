package fr.kodistan.interregne.colony;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.Tool;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.network.AlertesPayload;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Tells a town's online members what waits at the Intendance as soon as it appears, whether or not the town hall is open and
 * whether or not the automatic purchases ({@link Intendance}) are on. {@link AlertesRegles} decides what is announced.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Alertes
{
    private static final int PAS = 40;
    /** MineColonies' names. A guard's sword, bow, shield or armour is no worker's tool: it counts on the badge only. */
    private static final Set<String> OUTILS = Set.of("pickaxe", "shovel", "axe", "hoe", "rod", "shears", "flintandsteel");

    private static final Map<Integer, AlertesRegles> VILLES = new HashMap<>();
    /** What each player was last told of each town: a packet leaves only when it changes. */
    private static final Map<UUID, Map<Integer, AlertesPayload>> DIT = new HashMap<>();
    /** Counts the unpaused ticks only: an admin's pause forgets nothing. */
    private static long now;

    private record Releve(Map<AlerteGenre, Set<String>> problemes, int total)
    {
    }

    private Alertes()
    {
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (Pause.active() || ++now % PAS != 0)
        {
            return;
        }
        // The Overworld's towns only: elsewhere nothing is settled at the Intendance, and the ids would collide
        final List<IColony> colonies = Membership.overworldColonies(event.getServer());
        VILLES.keySet().retainAll(colonies.stream().map(IColony::getID).collect(Collectors.toSet()));
        for (final IColony colony : colonies)
        {
            final List<ServerPlayer> membres = Membership.onlineMembers(event.getServer(), colony);
            if (membres.isEmpty())
            {
                continue;
            }
            try
            {
                final Releve releve = relever(colony);
                final AlertesPayload etat = etat(colony, releve);
                final List<AlertesRegles.Annonce> annonces = VILLES.computeIfAbsent(colony.getID(), id -> new AlertesRegles())
                                                               .passer(now, releve.problemes(), !etat.calme());
                for (final ServerPlayer membre : membres)
                {
                    dire(membre, etat);
                    annonces.forEach(a -> PacketDistributor.sendToPlayer(membre, etat.annoncer(a.genre(), a.nombre())));
                }
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Intendance alerts failed for colony {}", colony.getID(), e);
            }
        }
    }

    /** Something was just settled at the Intendance: the badge follows at once. */
    static void rafraichir(final MinecraftServer server, final IColony colony)
    {
        final List<ServerPlayer> membres = Membership.onlineMembers(server, colony);
        if (membres.isEmpty() || Membership.overworldColonies(server).stream().noneMatch(c -> c == colony))
        {
            return;
        }
        final AlertesPayload etat = etat(colony, relever(colony));
        membres.forEach(membre -> dire(membre, etat));
    }

    private static void dire(final ServerPlayer membre, final AlertesPayload etat)
    {
        if (!etat.equals(DIT.computeIfAbsent(membre.getUUID(), id -> new HashMap<>()).put(etat.ville(), etat)))
        {
            PacketDistributor.sendToPlayer(membre, etat);
        }
    }

    private static AlertesPayload etat(final IColony colony, final Releve releve)
    {
        final Map<AlerteGenre, Set<String>> p = releve.problemes();
        return new AlertesPayload(colony.getID(), !enAssaut(colony), p.get(AlerteGenre.MALADE).size(), p.get(AlerteGenre.FAIM).size(),
          AlertesRegles.qui(p.get(AlerteGenre.OUTIL)), releve.total(), null, 0);
    }

    private static boolean enAssaut(final IColony colony)
    {
        return WarAssaults.running().stream().anyMatch(camps -> camps[0].getID() == colony.getID() || camps[1].getID() == colony.getID());
    }

    /** The same lists as the Intendance's page ({@link IntendanceDesk#quote}), so the badge and the page say the same number. */
    private static Releve relever(final IColony colony)
    {
        final Map<AlerteGenre, Set<String>> problemes = new EnumMap<>(AlerteGenre.class);
        for (final AlerteGenre genre : AlerteGenre.values())
        {
            problemes.put(genre, new LinkedHashSet<>());
        }
        IntendanceDesk.sick(colony).forEach(citizen -> problemes.get(AlerteGenre.MALADE).add(Integer.toString(citizen.getId())));
        IntendanceDesk.hungry(colony).forEach(citizen -> problemes.get(AlerteGenre.FAIM).add(Integer.toString(citizen.getId())));
        final Intendance.Supplies supplies = Intendance.supplies(colony);
        final int total = problemes.get(AlerteGenre.MALADE).size() + problemes.get(AlerteGenre.FAIM).size() + supplies.buyable().size() + supplies.rare().size();
        // A rare tool is not sold here: « Appuie sur G pour le livrer » would be false
        for (final Intendance.Purchase purchase : supplies.buyable())
        {
            if (estOutil(colony.getRequestManager(), purchase))
            {
                problemes.get(AlerteGenre.OUTIL).add(purchase.building().getID().toShortString() + "/" + purchase.token().getIdentifier());
            }
        }
        return new Releve(problemes, total);
    }

    private static boolean estOutil(final IRequestManager manager, final Intendance.Purchase purchase)
    {
        final IRequest<?> request = manager.getRequestForToken(purchase.token());
        return request != null && request.getRequest() instanceof Tool tool && OUTILS.contains(tool.getEquipmentType().getRegistryName().getPath());
    }

    /** What this player was last told of this town (GameTests), or null. */
    @Nullable
    public static AlertesPayload dit(final UUID player, final int colony)
    {
        return DIT.getOrDefault(player, Map.of()).get(colony);
    }

    /** How many problems of this kind the town has had announced (GameTests). */
    public static int annonces(final int colony, final AlerteGenre genre)
    {
        final AlertesRegles regles = VILLES.get(colony);
        return regles == null ? 0 : regles.annonces(genre);
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        DIT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        VILLES.clear();
        DIT.clear();
        now = 0;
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
            Net.toClient(event.registrar("1"), AlertesPayload.TYPE, AlertesPayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.hud.AlertesHud.recevoir(p));
        }
    }
}
