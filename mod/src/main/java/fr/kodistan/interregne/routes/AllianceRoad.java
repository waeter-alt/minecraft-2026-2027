package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.RouteSite;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.rpg.xp.XpColonie;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The trade road between two allied colonies: same tracing and animated site as {@link WarRoad} but an ordinary trade
 * road (level 1, raised later with a Poste commercial), which the Relais commercial needs for every contract. It stays
 * after a break, like every road.
 * <p>
 * The signing of an alliance lays it for free ({@link #start}). When that one could not be traced, either colony traces
 * it again from its Diplomatie tab ({@link #request}), paid by its treasury ({@code allianceRoadCost}) and given back if
 * there is still no way.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class AllianceRoad
{
    /** Why the last attempt between two colonies failed. */
    public static final int WHY_NONE = 0;
    /** The two ends lie further apart than a road may run ({@link RoutePlanning#MAX_DISTANCE}). */
    public static final int WHY_TOO_FAR = 1;
    /** The planner found no way across the land between them. */
    public static final int WHY_NO_PATH = 2;

    /** Pairs whose road is being studied or built: one site at a time. */
    private static final Set<RouteRegistry.Pair> BUILDING = new HashSet<>();
    /** Of {@link #BUILDING}, the pairs still at the study, before the site starts. */
    private static final Set<RouteRegistry.Pair> STUDYING = new HashSet<>();
    /** Pairs whose last attempt failed, and why. Not saved: a restart tries the allied pairs again anyway. */
    private static final Map<RouteRegistry.Pair, Integer> IMPOSSIBLE = new HashMap<>();

    private AllianceRoad()
    {
    }

    public static boolean building(final int a, final int b)
    {
        return BUILDING.contains(RouteRegistry.Pair.ofColonies(a, b));
    }

    public static boolean studying(final int a, final int b)
    {
        return STUDYING.contains(RouteRegistry.Pair.ofColonies(a, b));
    }

    /**
     * Why the last attempt between the two failed ({@link #WHY_TOO_FAR}, {@link #WHY_NO_PATH}), {@link #WHY_NONE} when
     * none did.
     */
    public static int impossible(final int a, final int b)
    {
        return IMPOSSIBLE.getOrDefault(RouteRegistry.Pair.ofColonies(a, b), WHY_NONE);
    }

    /**
     * Starts the road between two colonies that just became allies, for free; does nothing if they already have a road
     * or the site is already open.
     */
    public static void start(final MinecraftServer server, final IColony first, final IColony second)
    {
        final RouteRegistry existing = RouteRegistry.get(server);
        final int road = existing.roadBetween(first.getID(), second.getID());
        if (road >= 0)
        {
            peace(server, existing, road, first.getID(), second.getID());
            return;
        }
        final ServerLevel level = server.overworld();
        trace(server, first, second, RouteEnds.of(level, first, first.getCenter(), second.getCenter()),
          RouteEnds.of(level, second, second.getCenter(), first.getCenter()), null, 0);
    }

    /**
     * The « Tracer la route » button of the Diplomatie tab: {@code from} pays {@code allianceRoadCost} from its treasury
     * and the road to its ally is studied, then built.
     *
     * @return a refusal for the player, or null once the study is under way
     */
    @Nullable
    public static String request(final MinecraftServer server, final IColony from, final IColony to)
    {
        final ServerLevel level = server.overworld();
        return request(server, from, to, RouteEnds.of(level, from, from.getCenter(), to.getCenter()), RouteEnds.of(level, to, to.getCenter(), from.getCenter()));
    }

    /**
     * Same, between two ends already worked out (the GameTests give their own, having no real colony).
     */
    @Nullable
    public static String request(final MinecraftServer server, final IColony from, final IColony to, final RouteEnds.End endA, final RouteEnds.End endB)
    {
        final int a = from.getID();
        final int b = to.getID();
        if (!Alliances.get(server).areAllied(a, b))
        {
            return "Il faut être alliés pour tracer une route commerciale.";
        }
        final RouteRegistry registry = RouteRegistry.get(server);
        final int road = registry.roadBetween(a, b);
        if (road >= 0)
        {
            if (registry.war(road))
            {
                peace(server, registry, road, a, b);
                return null;
            }
            return "Une route relie déjà vos deux colonies.";
        }
        if (building(a, b) || WarRoad.building(a, b))
        {
            return "La route est déjà à l'étude ou en chantier.";
        }
        if (tooFar(endA, endB))
        {
            IMPOSSIBLE.put(RouteRegistry.Pair.ofColonies(a, b), WHY_TOO_FAR);
            return to.getName() + " est trop loin : une route ne dépasse pas " + RoutePlanning.MAX_DISTANCE + " blocs.";
        }
        final long cost = Config.ALLIANCE_ROAD_COST.get();
        if (cost > 0 && !RegionalTreasury.get(server).spend(from, cost))
        {
            return "Il faut " + cost + " couronnes au trésor régional pour tracer la route.";
        }
        trace(server, from, to, endA, endB, from, cost);
        return null;
    }

    static boolean tooFar(final RouteEnds.End endA, final RouteEnds.End endB)
    {
        return endA.at().distSqr(endB.at()) > (double) RoutePlanning.MAX_DISTANCE * RoutePlanning.MAX_DISTANCE;
    }

    /**
     * Studies then builds the road; {@code paid} couronnes go back to {@code payer}'s treasury if it cannot be traced.
     */
    private static void trace(final MinecraftServer server, final IColony first, final IColony second, final RouteEnds.End endA, final RouteEnds.End endB,
      @Nullable final IColony payer, final long paid)
    {
        final ServerLevel level = server.overworld();
        final int a = first.getID();
        final int b = second.getID();
        final RouteRegistry.Pair pair = RouteRegistry.Pair.ofColonies(a, b);
        if (WarRoad.building(a, b) || !BUILDING.add(pair))
        {
            refund(server, payer, paid);
            return;
        }
        STUDYING.add(pair);
        IMPOSSIBLE.remove(pair);
        final boolean started = RoutePlanning.study(level, endA, endB, null, plan -> {
            STUDYING.remove(pair);
            if (plan == null)
            {
                fail(server, pair, a, b, WHY_NO_PATH, payer, paid);
                return;
            }
            final int seconds = Config.WAR_ROAD_SECONDS.get();
            RouteSite.launch(level, new RouteBuilder(level, plan), seconds, Component.literal("⚒ Route commerciale"), () -> {
                BUILDING.remove(pair);
                final RouteRegistry registry = RouteRegistry.get(server);
                registry.linkColonies(a, b);
                registry.record(plan, endA, endB);
                registry.broadcast();
                tell(server, a, "⚒ La route de l'alliance est achevée : vos contrats peuvent partir.");
                tell(server, b, "⚒ La route de l'alliance est achevée : vos contrats peuvent partir.");
                sync(server, a, b);
                XpColonie.gagner(server, XpColonie.Source.ROUTE, 0, first, second);
            });
            tell(server, a, "⚒ Chantier de la route commerciale : " + plan.length() + " blocs, " + seconds + " s.");
            tell(server, b, "⚒ Chantier de la route commerciale : " + plan.length() + " blocs, " + seconds + " s.");
            sync(server, a, b);
        });
        if (!started)
        {
            STUDYING.remove(pair);
            fail(server, pair, a, b, WHY_TOO_FAR, payer, paid);
            return;
        }
        sync(server, a, b);
    }

    /** A standing war road between the new allies becomes their trade road (level 1, raised like any other). */
    private static void peace(final MinecraftServer server, final RouteRegistry registry, final int road, final int a, final int b)
    {
        if (!registry.war(road))
        {
            return;
        }
        registry.makePeace(road);
        registry.broadcast();
        tell(server, a, "⚒ La route de guerre qui vous relie devient votre route commerciale.");
        tell(server, b, "⚒ La route de guerre qui vous relie devient votre route commerciale.");
        sync(server, a, b);
    }

    private static void fail(final MinecraftServer server, final RouteRegistry.Pair pair, final int a, final int b, final int why, @Nullable final IColony payer,
      final long paid)
    {
        BUILDING.remove(pair);
        IMPOSSIBLE.put(pair, why);
        refund(server, payer, paid);
        final String text = (why == WHY_TOO_FAR ? "Les deux villes alliées sont trop loin l'une de l'autre"
                                                  : "Aucun tracé de route trouvé entre les deux villes alliées (relief, eau, autres villes, ou terres de la cité impériale, qu'aucune route ne traverse)")
                              + " : pas de contrats commerciaux tant qu'une route ne les relie pas."
                              + (paid > 0 ? " " + paid + " couronnes rendues au trésor." : "");
        tell(server, a, text);
        tell(server, b, text);
        sync(server, a, b);
    }

    private static void refund(final MinecraftServer server, @Nullable final IColony payer, final long paid)
    {
        if (payer != null && paid > 0)
        {
            RegionalTreasury.get(server).credit(payer, paid);
        }
    }

    @Nullable
    private static IColony colony(final MinecraftServer server, final int id)
    {
        return IColonyManager.getInstance().getColonyByWorld(id, server.overworld());
    }

    private static void tell(final MinecraftServer server, final int id, final String text)
    {
        final IColony colony = colony(server, id);
        if (colony != null)
        {
            Diplomacy.notifyMembers(server, colony, text);
        }
    }

    /** Both Diplomatie tabs follow the road's state (study, site, done, impossible) without being reopened. */
    private static void sync(final MinecraftServer server, final int a, final int b)
    {
        final IColony first = colony(server, a);
        final IColony second = colony(server, b);
        if (first != null && second != null)
        {
            Alliances.broadcast(server, first, second);
        }
    }

    /** A crash or stop during a site loses it: allied pairs still without a road get theirs again. */
    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        // MineColonies has not loaded its colonies yet at this point: look a little later
        relaunchIn = 200;
    }

    private static int relaunchIn = -1;

    @SubscribeEvent
    public static void onServerTick(final net.neoforged.neoforge.event.tick.ServerTickEvent.Post event)
    {
        if (relaunchIn < 0 || --relaunchIn > 0)
        {
            return;
        }
        relaunchIn = -1;
        final MinecraftServer server = event.getServer();
        for (final int[] pair : Alliances.get(server).alliedPairs())
        {
            final IColony a = IColonyManager.getInstance().getColonyByWorld(pair[0], server.overworld());
            final IColony b = IColonyManager.getInstance().getColonyByWorld(pair[1], server.overworld());
            if (a != null && b != null)
            {
                start(server, a, b);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        BUILDING.clear();
        STUDYING.clear();
        IMPOSSIBLE.clear();
    }
}
