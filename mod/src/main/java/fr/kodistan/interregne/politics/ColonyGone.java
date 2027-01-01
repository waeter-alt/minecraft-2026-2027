package fr.kodistan.interregne.politics;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.eventbus.events.colony.ColonyDeletedModEvent;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.colony.Immigration;
import fr.kodistan.interregne.colony.Intendance;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.commerce.Pillages;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.garrison.GarrisonRoster;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.production.MenuCuisine;
import fr.kodistan.interregne.production.Workshops;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.tutorial.TutorialData;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarRuinsData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * What follows when a MineColonies colony is deleted: everything of ours that names it is closed or forgotten, with no
 * winner, no Influence, no loot and no shield; its own Influence is lost with it. The roads stay in the world (they never disappear), only the registry
 * links that name the gone colony go.
 * <p>
 * Triggered by MineColonies' own {@code ColonyDeletedModEvent}, which it posts while the colony is still in its list:
 * the clean-up therefore waits for the next server tick. At server start, colonies our data names that MineColonies did
 * not load are only reported: a town file that failed to load is no proof of deletion, and its treasury, region, wall,
 * Influence or alliances could not be given back. Their data goes when a town is founded under the same id.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ColonyGone
{
    /** Colonies deleted and not yet cleaned up, by id, with their name. */
    private static final Map<Integer, String> PENDING = new LinkedHashMap<>();
    private static boolean subscribed;

    private ColonyGone()
    {
    }

    /**
     * Cleans up after a colony that was deleted.
     *
     * @param name the colony's name, for the other colonies' members
     */
    public static void purge(final MinecraftServer server, final int colony, final String name)
    {
        purge(server, colony, name, id -> IColonyManager.getInstance().getColonyByWorld(id, server.overworld()));
    }

    /**
     * {@link #purge(MinecraftServer, int, String)} with the colonies found by {@code colonies}.
     */
    public static void purge(final MinecraftServer server, final int colony, final String name, final IntFunction<IColony> colonies)
    {
        purge(server, colony, name, colonies, false);
    }

    /**
     * @param founding the id was just given to a new town: what MineColonies' creation event already set up for it
     *                 (its color, its tutorial entry) stays
     */
    private static void purge(final MinecraftServer server, final int colony, final String name, final IntFunction<IColony> colonies, final boolean founding)
    {
        endRelations(server, colony, colonies, "La ville " + name + " a disparu : la guerre prend fin.");
        RouteRegistry.get(server).forgetColony(colony);
        forgetOwnData(server, colony, founding);
        InterregneMod.LOGGER.info("[colonie supprimée] #{} ({}) : guerres, assauts, aides, alliances, contrats, pillages, routes, Influence, trésor, région, murailles, "
                                    + "dîme, garnison, cartes et couleur effacés", colony, name);
    }

    /**
     * Ends everything that ties this colony to the others (assaults, wars, lent guards, alliances, contracts, plunders) and forgets
     * its Influence, with no winner and no loot; the opponents are told {@code warEnd} and every touched colony's
     * alliances are sent again. Shared by a deletion and an abandoned town (politics/membres/Abandon), which keeps its
     * roads, treasury, region, walls and the rest.
     */
    public static void endRelations(final MinecraftServer server, final int colony, final IntFunction<IColony> colonies, final String warEnd)
    {
        final IntFunction<IColony> others = id -> id == colony ? null : colonies.apply(id);
        // Assaults first: the troops must leave before the war is erased
        WarAssaults.colonyGone(server, colony);

        final Set<Integer> touched = new HashSet<>();
        for (final Wars.War war : Wars.get(server).all())
        {
            // Nobody won: the attacker left without a target gets back what it paid
            if (war.defender() == colony && war.influence() > 0 && others.apply(war.attacker()) != null)
            {
                Influence.add(server, war.attacker(), war.influence(), "guerre annulée");
            }
        }
        final Set<Integer> opponents = Wars.get(server).removeColony(colony);
        touched.addAll(opponents);

        final List<Map.Entry<Integer, AllyAid.Guest>> guests = AllyAid.get(server).removeColony(colony);
        for (final Map.Entry<Integer, AllyAid.Guest> entry : guests)
        {
            touched.add(entry.getKey());
            final IColony helped = others.apply(entry.getKey());
            if (helped == null)
            {
                continue;
            }
            final ICitizenData citizen = helped.getCitizenManager().getCivilian(entry.getValue().citizen());
            if (citizen != null && citizen.getUUID().equals(entry.getValue().uuid()))
            {
                Garrison.dismiss(server, helped, citizen);
            }
        }

        touched.addAll(Alliances.get(server).removeColony(colony));
        Contracts.get(server).cancelOf(server, colony, others);
        Pillages.get(server).forget(colony);
        Influence.forget(server, colony);

        for (final int other : opponents)
        {
            final IColony survivor = others.apply(other);
            if (survivor != null)
            {
                Diplomacy.prevenir(server, survivor, warEnd, warEnd);
            }
        }
        for (final int other : touched)
        {
            final IColony survivor = others.apply(other);
            if (survivor != null)
            {
                PacketDistributor.sendToAllPlayers(Alliances.syncOf(server, survivor, server.overworld()));
            }
        }
    }

    /**
     * Everything else we keep under the colony's id and that only it uses: MineColonies hands a freed id to the next town
     * founded, which would otherwise inherit the treasury, the region and its reserve, the imperial roads, the wall (and
     * its refund), the tithe already delivered, the bought guards, the map tiles and the color.
     */
    private static void forgetOwnData(final MinecraftServer server, final int colony, final boolean founding)
    {
        final String treasuryKey = RegionalTreasury.keyOf(Level.OVERWORLD, colony);
        RegionalTreasury.get(server).forget(treasuryKey);
        RegionData.get(server).forget(Level.OVERWORLD.location() + "#" + colony);
        ImperialRoutes.get(server).forget(colony);
        Contracts.get(server).oublierOffre(colony);
        if (!founding)
        {
            ColonyColors.get(server).forget(colony);
            TutorialData.get(server).forget(treasuryKey);
        }
        WallRegistry.get(server).forget(treasuryKey);
        WarRuinsData.forget(server, treasuryKey);
        Empire.get(server).forgetDelivered(Level.OVERWORLD.location() + ":" + colony);
        GarrisonRoster.get(server).forget(colony);
        // A beaten rival's entry would leave the next town of this id without one; a standing rival goes with its driver
        final var rivale = fr.kodistan.interregne.tutorial.RivaleData.get(server).entreeSiPresente(colony);
        if (rivale != null && rivale.rivale < 0)
        {
            fr.kodistan.interregne.tutorial.RivaleData.get(server).oublier(colony);
        }
        if (!founding)
        {
            // At a founding, the new town may just have become a test player's reference
            fr.kodistan.interregne.admin.AdminData.get(server).forgetTown(colony);
        }
        Farms.forget(server, colony);
        Workshops.forget(colony);
        MenuCuisine.forget(server, colony);
        fr.kodistan.interregne.production.ServiceHuts.forget(colony);
        Immigration.forget(colony);
        Intendance.forget(colony);
    }

    /**
     * A town was just founded: nothing of ours may still name its id. MineColonies reuses the ids of deleted colonies,
     * and a deletion can escape the purge (server off, a crash before the next tick, the only colony of the world
     * deleted so the start purge is skipped). A purge still pending for that id is dropped: run after the founding, it
     * would wipe the new town's founding money. The tutorial resets its own entry on the same event.
     */
    public static void onFounded(final MinecraftServer server, final IColony colony)
    {
        if (!Level.OVERWORLD.equals(colony.getDimension()))
        {
            return;
        }
        final int id = colony.getID();
        synchronized (PENDING)
        {
            PENDING.remove(id);
        }
        if (!referenced(server).contains(id) && !hasOwnData(server, id))
        {
            return;
        }
        InterregneMod.LOGGER.warn("[colonie fondée] #{} : des données d'une ancienne colonie au même numéro traînaient, effacées", id);
        purge(server, id, "Une ancienne ville", other -> other == id ? null : IColonyManager.getInstance().getColonyByWorld(other, server.overworld()), true);
    }

    /**
     * Whether data {@link #referenced} does not list still names this id (the color and the tutorial entry are set up
     * by the creation event itself, so they prove nothing).
     */
    private static boolean hasOwnData(final MinecraftServer server, final int colony)
    {
        return Contracts.get(server).offrePrise(colony)
                 || MenuCuisine.knows(server, colony)
                 || WarRuinsData.marked(server, RegionalTreasury.keyOf(Level.OVERWORLD, colony))
                 || fr.kodistan.interregne.tutorial.RivaleData.get(server).entreeSiPresente(colony) != null
                 || Empire.get(server).hasDelivered(Level.OVERWORLD.location() + ":" + colony);
    }

    /**
     * Every colony id our saved data still names, to find those that no longer exist.
     */
    static Set<Integer> referenced(final MinecraftServer server)
    {
        final Set<Integer> ids = new HashSet<>();
        ids.addAll(Alliances.get(server).colonyIds());
        ids.addAll(Wars.get(server).colonyIds());
        ids.addAll(AllyAid.get(server).colonyIds());
        ids.addAll(Contracts.get(server).colonyIds());
        ids.addAll(Pillages.get(server).colonyIds());
        ids.addAll(RouteRegistry.get(server).colonyIds());
        ids.addAll(Influence.colonyIds(server));
        ids.addAll(ImperialRoutes.get(server).colonyIds());
        ids.addAll(GarrisonRoster.get(server).colonyIds());
        final String treasuryPrefix = Level.OVERWORLD.location() + "|";
        for (final String key : RegionalTreasury.get(server).keysIn(Level.OVERWORLD))
        {
            addId(ids, key.substring(treasuryPrefix.length()));
        }
        for (final String key : WallRegistry.get(server).all().keySet())
        {
            if (key.startsWith(treasuryPrefix))
            {
                addId(ids, key.substring(treasuryPrefix.length()));
            }
        }
        final String regionPrefix = Level.OVERWORLD.location() + "#";
        for (final String key : RegionData.get(server).keys())
        {
            if (key.startsWith(regionPrefix))
            {
                addId(ids, key.substring(regionPrefix.length()));
            }
        }
        return ids;
    }

    private static void addId(final Set<Integer> ids, final String id)
    {
        try
        {
            ids.add(Integer.parseInt(id));
        }
        catch (final NumberFormatException e)
        {
            // Not a colony key of ours
        }
    }

    /**
     * Colonies deleted while the server was off (or around MineColonies' own event) leave their ids in our saved data:
     * purged once the colonies are loaded. Skipped when no colony is loaded at all, which is not proof that they were
     * all deleted.
     */
    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        if (!subscribed)
        {
            subscribed = true;
            IMinecoloniesAPI.getInstance().getEventBus().subscribe(ColonyCreatedModEvent.class, created -> {
                final MinecraftServer current = ServerLifecycleHooks.getCurrentServer();
                if (current != null)
                {
                    onFounded(current, created.getColony());
                }
            });
            IMinecoloniesAPI.getInstance().getEventBus().subscribe(ColonyDeletedModEvent.class, deleted -> {
                final IColony colony = deleted.getColony();
                // Colony ids are counted per dimension: everything we keep names Overworld colonies, so a colony of
                // another dimension sharing the id must not purge them
                if (!Level.OVERWORLD.equals(colony.getDimension()))
                {
                    return;
                }
                synchronized (PENDING)
                {
                    PENDING.put(colony.getID(), colony.getName());
                }
            });
        }
        final MinecraftServer server = event.getServer();
        if (server.overworld() == null || IColonyManager.getInstance().getColonies(server.overworld()).isEmpty())
        {
            return;
        }
        atStart(server, id -> IColonyManager.getInstance().getColonyByWorld(id, server.overworld()) != null);
    }

    /**
     * The colonies our data names that {@code exists} does not know are reported, never purged.
     *
     * @return their ids
     */
    public static Set<Integer> atStart(final MinecraftServer server, final java.util.function.IntPredicate exists)
    {
        final Set<Integer> absent = unknown(server, exists);
        if (!absent.isEmpty())
        {
            InterregneMod.LOGGER.warn("[colonies absentes] MineColonies n'a pas chargé les colonies {} au démarrage alors que nos données les nomment "
                                        + "(trésor, région, muraille, guerres, alliances…). Rien n'est effacé : si une ville a vraiment été supprimée, "
                                        + "ses données partiront à la fondation d'une ville sous le même numéro ; si son fichier n'a pas pu être lu, "
                                        + "restaure-le et tout est encore là.", absent);
        }
        return absent;
    }

    /** The colonies our saved data names that {@code exists} does not know. */
    public static Set<Integer> unknown(final MinecraftServer server, final java.util.function.IntPredicate exists)
    {
        final Set<Integer> absent = new java.util.TreeSet<>();
        for (final int id : referenced(server))
        {
            if (!exists.test(id))
            {
                absent.add(id);
            }
        }
        return absent;
    }

    /** Queues a purge as MineColonies' deletion event does. */
    public static void pending(final int colony, final String name)
    {
        synchronized (PENDING)
        {
            PENDING.put(colony, name);
        }
    }

    /** The colonies MineColonies deleted since the last tick are out of its list by now: clean up after them. */
    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final Map<Integer, String> gone;
        synchronized (PENDING)
        {
            if (PENDING.isEmpty())
            {
                return;
            }
            gone = new LinkedHashMap<>(PENDING);
            PENDING.clear();
        }
        gone.forEach((id, name) -> purge(event.getServer(), id, name));
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        synchronized (PENDING)
        {
            PENDING.clear();
        }
    }
}
