package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.commerce.ImperialGate;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.routes.plan.HeightField;
import fr.kodistan.interregne.routes.plan.Lead;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.routes.plan.RoutePlanner;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Studies a route between two points without ever holding up the server: the country between them is surveyed a few
 * chunks per tick ({@link RouteSurvey}), then the line and its profile are worked out on a worker thread
 * ({@link RoutePlanner}), and the caller is called back on the server thread with the plan.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class RoutePlanning
{
    /** As the crow flies, between two towns. Neighbouring colonies stand about a thousand blocks apart. */
    public static final int MAX_DISTANCE = 2600;
    private static final long PLAN_BUDGET_MILLIS = 6000;
    /** Planning time of a route to the imperial city: longer, and it goes round the city's lands. */
    public static final long IMPERIAL_BUDGET_MILLIS = 12000;
    /**
     * How far a wall gate may stand from its town's centre on each axis: {@code Walls.MAX_REACH}, private there
     * ({@code PorteeRouteImperialeTest} checks the two agree).
     */
    public static final int WALL_REACH = 160;
    /** Room left over in the imperial reach, for a town hall a little off its colony's centre and rounding. */
    public static final int IMPERIAL_SLACK = 200;
    private static final float SURVEY_SHARE = 0.85F;

    private static final List<Study> STUDIES = new ArrayList<>();
    /**
     * Studies beyond {@link #MAX_DISTANCE} waiting for their turn, in order of arrival. Their survey field covers the whole box
     * around both ends (a few hundred MB for a town at the kingdom's edge), so only one runs at a time; nothing is allocated
     * while they wait.
     */
    private static final List<Study> PENDING_IMPERIAL = new ArrayList<>();

    private static final class Study
    {
        private final BlockPos a;
        private final BlockPos b;
        private final ServerLevel level;
        @Nullable
        private final RouteEnds.End endA;
        @Nullable
        private final RouteEnds.End endB;
        private final Consumer<RoutePlan> done;
        private final ServerBossEvent bar;
        /** Farthest the two ends may stand apart, also for the fallback study. */
        private final int maxDistance;
        private final long budgetMillis;
        @Nullable
        private RouteSurvey survey;
        @Nullable
        private CompletableFuture<RoutePlan> planning;
        private int ticks;
        /** This study already stands in for one whose ends no route could reach. */
        private boolean fallback;

        private Study(final ServerLevel level, final BlockPos a, final BlockPos b, @Nullable final RouteEnds.End endA,
          @Nullable final RouteEnds.End endB, @Nullable final ServerPlayer watcher, final int maxDistance, final long budgetMillis,
          final Consumer<RoutePlan> done)
        {
            this.a = a;
            this.b = b;
            this.level = level;
            this.endA = endA;
            this.endB = endB;
            this.done = done;
            this.maxDistance = maxDistance;
            this.budgetMillis = budgetMillis;
            this.bar = new ServerBossEvent(Component.literal("Étude de la route : arpentage du terrain"), BossEvent.BossBarColor.BLUE,
              BossEvent.BossBarOverlay.PROGRESS);
            this.bar.setProgress(0);
            if (watcher != null)
            {
                this.bar.addPlayer(watcher);
            }
        }

        /** A study that may need the survey of a whole kingdom's quarter: one at a time. */
        private boolean imperial()
        {
            return maxDistance > MAX_DISTANCE;
        }

        /** Starts the survey (allocates its field). */
        private Study start()
        {
            this.survey = new RouteSurvey(level, a, b, RouteCite.detour(RouteCite.zone(level), CiteGarde.marge(), a.getX(), a.getZ(), b.getX(), b.getZ(),
              RouteSurvey.halfWidth(Math.sqrt(a.distSqr(b)))));
            this.bar.setName(Component.literal("Étude de la route : arpentage du terrain"));
            return this;
        }
    }

    private RoutePlanning()
    {
    }

    /**
     * The reach of a route bound for the imperial city, as the crow flies: a town hall may stand {@code rayonRoyaume} from the
     * city's centre, its wall gate (where the route starts) up to {@link #WALL_REACH} further on each axis, and the route ends
     * {@code distCentreArrivee} from the centre on the other side (the end of the south bridge, out of the lands). Never less
     * than {@code marge} plus the lands' buffer for that last leg: the arrival always lies beyond the lands.
     * Pure; {@code PorteeRouteImperialeTest}.
     *
     * @param rayonRoyaume      {@code fondation.rayonRoyaume}, 0 when the rule is off
     * @param marge             {@code cite.marge}, the width of the city's lands around its zone
     * @param distCentreArrivee from the city's centre to where imperial routes end
     */
    public static int porteeImperiale(final int rayonRoyaume, final int marge, final int distCentreArrivee)
    {
        final int arrivee = Math.max(distCentreArrivee, marge + RouteCite.BUFFER);
        return Math.max(0, rayonRoyaume) + (int) Math.ceil(WALL_REACH * Math.sqrt(2)) + arrivee + IMPERIAL_SLACK;
    }

    /**
     * The same for this level, from the config and the city's real zone; {@link #MAX_DISTANCE} in a world without a city (its
     * imperial docks are trading posts set like any other, no kingdom's radius applies).
     */
    public static int porteeImperiale(final ServerLevel level)
    {
        final CityZone zone = RouteCite.zone(level);
        if (zone == null)
        {
            return MAX_DISTANCE;
        }
        final int marge = CiteGarde.marge();
        final BlockPos arrivee = ImperialGate.porteSud(level);
        final double[] centre = FondationLimites.centre(zone);
        final int dist = (int) Math.ceil(Math.hypot(arrivee.getX() - centre[0], arrivee.getZ() - centre[1]));
        int rayon;
        try
        {
            rayon = Config.FONDATION_RAYON_ROYAUME.get();
        }
        catch (final IllegalStateException e)
        {
            rayon = FondationLimites.RAYON_ROYAUME_DEFAUT;
        }
        // The rule off (0): towns may stand anywhere, the reach of an ordinary route at least
        return rayon <= 0 ? Math.max(MAX_DISTANCE, porteeImperiale(0, marge, dist)) : porteeImperiale(rayon, marge, dist);
    }

    /**
     * Whether two ends stand too far apart for a route of this reach (straight distance, height included).
     */
    public static boolean depasse(final BlockPos a, final BlockPos b, final int portee)
    {
        return a.distSqr(b) > (double) portee * portee;
    }

    /**
     * Starts studying the route from a to b, the two blocks of ground it starts and ends on (whatever stands on
     * them, a trading post for one, is ignored).
     *
     * @param watcher shown the progress, when not null
     * @param done    called on the server thread with the plan, or with null when no route could be found
     * @return false when the two ends are too far apart: nothing was started
     */
    public static boolean study(final ServerLevel level, final BlockPos a, final BlockPos b, @Nullable final ServerPlayer watcher,
      final Consumer<RoutePlan> done)
    {
        return study(level, a, b, null, null, watcher, MAX_DISTANCE, PLAN_BUDGET_MILLIS, done);
    }

    /**
     * Same, between two colony ends: the route keeps off the towns, their walls and every other colony's land, and
     * leaves straight out of the gates it is hooked to.
     */
    public static boolean study(final ServerLevel level, final RouteEnds.End endA, final RouteEnds.End endB, @Nullable final ServerPlayer watcher,
      final Consumer<RoutePlan> done)
    {
        return study(level, endA.at(), endB.at(), endA, endB, watcher, MAX_DISTANCE, PLAN_BUDGET_MILLIS, done);
    }

    /**
     * Same, with a reach and a planning time of its own: a route to the imperial city ({@link #porteeImperiale},
     * {@link #IMPERIAL_BUDGET_MILLIS}). A study allowed beyond {@link #MAX_DISTANCE} waits for any other such study to end
     * (one at a time, for memory); its bar says how many stand before it.
     */
    public static boolean study(final ServerLevel level, final RouteEnds.End endA, final RouteEnds.End endB, @Nullable final ServerPlayer watcher,
      final int maxDistance, final long budgetMillis, final Consumer<RoutePlan> done)
    {
        return study(level, endA.at(), endB.at(), endA, endB, watcher, maxDistance, budgetMillis, done);
    }

    private static boolean study(final ServerLevel level, BlockPos a, BlockPos b, @Nullable RouteEnds.End endA,
      @Nullable RouteEnds.End endB, @Nullable final ServerPlayer watcher, final int maxDistance, final long budgetMillis,
      final Consumer<RoutePlan> done)
    {
        // An end in the imperial city's lands (a dock or post set there) stops at their edge, by the south bridge
        if (endA != null)
        {
            endA = RouteCite.horsDesTerres(level, endA);
            a = endA.at();
        }
        else
        {
            a = RouteCite.horsDesTerres(level, a);
        }
        if (endB != null)
        {
            endB = RouteCite.horsDesTerres(level, endB);
            b = endB.at();
        }
        else
        {
            b = RouteCite.horsDesTerres(level, b);
        }
        if (depasse(a, b, maxDistance))
        {
            return false;
        }
        final Study study = new Study(level, a, b, endA, endB, watcher, maxDistance, budgetMillis, done);
        if (study.imperial() && (imperialRunning() || !PENDING_IMPERIAL.isEmpty()))
        {
            PENDING_IMPERIAL.add(study);
            nameWaiting();
        }
        else
        {
            STUDIES.add(study.start());
        }
        return true;
    }

    private static boolean imperialRunning()
    {
        for (final Study study : STUDIES)
        {
            if (study.imperial())
            {
                return true;
            }
        }
        return false;
    }

    /** « en attente (N avant toi) » on each waiting study's bar: the running one and those ahead in the queue. */
    private static void nameWaiting()
    {
        for (int i = 0; i < PENDING_IMPERIAL.size(); i++)
        {
            PENDING_IMPERIAL.get(i).bar.setName(Component.literal("Étude de la route : en attente (" + (i + 1) + " avant toi)"));
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final Iterator<Study> iterator = STUDIES.iterator();
        final List<Runnable> callbacks = new ArrayList<>();
        final List<Study> retries = new ArrayList<>();
        while (iterator.hasNext())
        {
            final Study study = iterator.next();
            study.ticks++;
            if (study.survey != null)
            {
                final boolean surveyed = study.survey.tick();
                study.bar.setProgress(SURVEY_SHARE * study.survey.progress());
                if (surveyed)
                {
                    final HeightField field = study.survey.field();
                    InterregneMod.LOGGER.info("Route surveyed in {} ticks: {} chunks, {} of them loaded or generated", study.ticks, study.survey.chunks(),
                      study.survey.generated());
                    study.survey = null;
                    final RouteRegistry registry = RouteRegistry.get(event.getServer());
                    registry.overlay(field);
                    // A road that already leads to B may be met square on instead of run alongside to B's gate
                    final List<int[][]> joinable = study.endB == null ? List.of() : registry.joinRoads(study.endA == null ? 0 : study.endA.colony(),
                      study.endB.colony());
                    final byte[] join = joinable.isEmpty() ? null : RoutePlanner.joinMask(field, joinable);
                    for (final BlockPos end : new BlockPos[] {study.a, study.b})
                    {
                        field.set(end.getX(), end.getZ(), end.getY(), end.getY(), 0);
                    }
                    if (study.endA != null && study.endB != null)
                    {
                        RouteEnds.exclude(study.level, field, study.endA, study.endB);
                    }
                    RouteCite.exclude(field, RouteCite.zone(study.level), CiteGarde.marge());
                    final Lead leadA = study.endA == null ? null : study.endA.lead();
                    final Lead leadB = study.endB == null ? null : study.endB.lead();
                    study.bar.setName(Component.literal("Étude de la route : calcul du tracé"));
                    final BlockPos a = study.a;
                    final BlockPos b = study.b;
                    final long budget = study.budgetMillis;
                    study.planning = CompletableFuture.supplyAsync(
                      () -> RoutePlanner.plan(field, a.getX(), a.getZ(), b.getX(), b.getZ(), budget, leadA, leadB, join), Util.backgroundExecutor());
                }
            }
            else if (study.planning != null && study.planning.isDone())
            {
                RoutePlan plan = null;
                try
                {
                    plan = study.planning.join();
                }
                catch (final RuntimeException e)
                {
                    InterregneMod.LOGGER.error("Route planning failed", e);
                }
                InterregneMod.LOGGER.info("Route studied from {} to {} in {} ticks: {}", study.a.toShortString(), study.b.toShortString(), study.ticks,
                  plan == null ? "no route" : plan.length() + " cells, " + plan.count(RoutePlan.BRIDGE) + " bridges, " + plan.count(RoutePlan.TUNNEL)
                                                + " tunnels");
                final Study retry = plan == null ? fallback(study) : null;
                final List<ServerPlayer> watchers = new ArrayList<>(study.bar.getPlayers());
                study.bar.removeAllPlayers();
                iterator.remove();
                if (retry != null)
                {
                    // A town hall's door the road cannot get out of: the road stops at the edge of that colony's land
                    InterregneMod.LOGGER.info("Route from {} to {}: no way out of a town hall's door, trying from {} to {} (edge of the colony's land)",
                      study.a.toShortString(), study.b.toShortString(), retry.a.toShortString(), retry.b.toShortString());
                    watchers.forEach(retry.bar::addPlayer);
                    retries.add(retry);
                    continue;
                }
                final RoutePlan result = plan;
                callbacks.add(() -> study.done.accept(result));
            }
            else if (study.planning != null)
            {
                study.bar.setProgress(Math.min(0.99F, study.bar.getProgress() + 0.002F));
            }
        }
        STUDIES.addAll(retries);
        if (!PENDING_IMPERIAL.isEmpty() && !imperialRunning())
        {
            STUDIES.add(PENDING_IMPERIAL.remove(0).start());
            nameWaiting();
        }
        callbacks.forEach(Runnable::run);
    }

    /**
     * The same study with each end at a town hall's door moved to the edge of its colony's land, null when neither
     * end can be moved or this study is already such a fallback.
     */
    @Nullable
    private static Study fallback(final Study study)
    {
        if (study.fallback || study.endA == null || study.endB == null)
        {
            return null;
        }
        final RouteEnds.End movedA = RouteEnds.fallback(study.level, study.endA, study.endB.at());
        final RouteEnds.End movedB = RouteEnds.fallback(study.level, study.endB, study.endA.at());
        if (movedA == null && movedB == null)
        {
            return null;
        }
        final RouteEnds.End endA = movedA == null ? study.endA : movedA;
        final RouteEnds.End endB = movedB == null ? study.endB : movedB;
        if (depasse(endA.at(), endB.at(), study.maxDistance) || endA.at().equals(endB.at()))
        {
            return null;
        }
        final Study retry = new Study(study.level, endA.at(), endB.at(), endA, endB, null, study.maxDistance, study.budgetMillis, study.done).start();
        retry.fallback = true;
        retry.ticks = study.ticks;
        return retry;
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        for (final Study study : STUDIES)
        {
            if (study.survey != null)
            {
                study.survey.cancel();
            }
            study.bar.removeAllPlayers();
        }
        STUDIES.clear();
        PENDING_IMPERIAL.forEach(study -> study.bar.removeAllPlayers());
        PENDING_IMPERIAL.clear();
    }
}
