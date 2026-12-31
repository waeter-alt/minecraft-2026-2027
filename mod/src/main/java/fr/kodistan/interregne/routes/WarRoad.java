package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.RouteSite;
import fr.kodistan.interregne.economy.PaiementVille;
import fr.kodistan.interregne.politics.Diplomacy;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The road a declaration of war lays between two colonies that have none: same tracing and building as a trade road,
 * dressed for war (deepslate, blackstone, soul lanterns). The declarer pays for it (its treasury, then the coins of
 * whoever declares); if no road can be traced, the price goes back where it came from and the troops will have to come without one.
 * <p>
 * Once built it is an ordinary road of the registry: it stays after the war, like every road, but for the one to the tutorial's
 * rival ({@link RouteTuto}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class WarRoad
{
    /** Pairs whose war road is being studied or built: one site at a time. */
    private static final Set<RouteRegistry.Pair> BUILDING = new HashSet<>();

    /** Of {@link #BUILDING}, what was paid for those still being studied: a study lost with the server gives it back. */
    private static final Map<RouteRegistry.Pair, PaiementVille> PAID = new HashMap<>();

    /** Pairs for which no road can be traced: troops of these wars come without one. */
    private static final Set<RouteRegistry.Pair> IMPOSSIBLE = new HashSet<>();

    private WarRoad()
    {
    }

    public static boolean building(final int a, final int b)
    {
        return BUILDING.contains(RouteRegistry.Pair.ofColonies(a, b));
    }

    public static boolean impossible(final int a, final int b)
    {
        return IMPOSSIBLE.contains(RouteRegistry.Pair.ofColonies(a, b));
    }

    /**
     * Starts the road from the declarer to the target; what was {@code paid} (null for a free one) goes back if it cannot
     * be traced.
     */
    public static void start(final ServerLevel level, final IColony declarer, final IColony target, @Nullable final PaiementVille paid)
    {
        final RouteRegistry.Pair pair = RouteRegistry.Pair.ofColonies(declarer.getID(), target.getID());
        if (!BUILDING.add(pair))
        {
            return;
        }
        IMPOSSIBLE.remove(pair);
        if (paid != null)
        {
            PAID.put(pair, paid);
        }
        final RouteEnds.End endA = RouteEnds.of(level, declarer, declarer.getCenter(), target.getCenter());
        final RouteEnds.End endB = RouteEnds.of(level, target, target.getCenter(), declarer.getCenter());
        final int a = declarer.getID();
        final int b = target.getID();
        final boolean started = RoutePlanning.study(level, endA, endB, null, plan -> {
            if (!BUILDING.contains(pair))
            {
                // The server is stopping: already given back
                return;
            }
            if (!debout(level, declarer, target))
            {
                BUILDING.remove(pair);
                refund(level.getServer(), pair);
                return;
            }
            if (plan == null)
            {
                fail(level, pair, a, b);
                return;
            }
            PAID.remove(pair);
            final int seconds = Config.WAR_ROAD_SECONDS.get();
            final RouteBuilder chantier = new RouteBuilder(level, plan, endA, endB, true);
            RouteTuto.get(level.getServer()).ouvrir(level.getServer(), chantier.memoire(), declarer, target);
            RouteSite.launch(level, chantier, seconds, Component.literal("⚔ Route de guerre"), () -> {
                BUILDING.remove(pair);
                if (!debout(level, declarer, target))
                {
                    // One of the towns went during the works: the ground goes back to what it was
                    RouteMemoire.get(level.getServer()).effacer(chantier.memoire(), null, new long[0]);
                    RouteTuto.get(level.getServer()).oublier(chantier.memoire());
                    return;
                }
                final RouteRegistry registry = RouteRegistry.get(level.getServer());
                registry.linkColonies(a, b);
                registry.record(chantier, endA, endB, true);
                RouteTuto.get(level.getServer()).batie(chantier.memoire(), registry.roadCount() - 1);
                registry.broadcast();
                if (fr.kodistan.interregne.politics.Alliances.get(level.getServer()).areAllied(a, b))
                {
                    // Allied during the works: the road is a trade road at once
                    AllianceRoad.start(level.getServer(), declarer, target);
                    return;
                }
                // The tutorial's troops take no road: they already stand before the rival
                if (!fr.kodistan.interregne.tutorial.Rivale.estRivaleDe(level.getServer(), a, b)
                      || !fr.kodistan.interregne.war.WarMarches.marching(a, b) && !fr.kodistan.interregne.war.WarAssaults.assaulting(a, b))
                {
                    tell(level, a, "⚔ La route de guerre est achevée : les troupes peuvent marcher.");
                }
                tell(level, b, "⚔ La route de guerre de l'ennemi atteint tes terres.");
                AllianceRoad.sync(level.getServer(), a, b);
            });
            tell(level, a, "⚒ Chantier de la route de guerre : " + seconds + " s.");
            tell(level, b, "⚒ L'ennemi trace une route de guerre jusqu'à toi.");
            AllianceRoad.sync(level.getServer(), a, b);
        });
        if (!started)
        {
            fail(level, pair, a, b);
        }
    }

    /**
     * Whether both towns still stand. The very same ones: MineColonies gives a deleted town's number to the next one, and a
     * road studied for the first would then be traced to the second.
     */
    private static boolean debout(final ServerLevel level, final IColony declarer, final IColony target)
    {
        return colony(level, declarer.getID()) == declarer && colony(level, target.getID()) == target;
    }

    private static void fail(final ServerLevel level, final RouteRegistry.Pair pair, final int a, final int b)
    {
        BUILDING.remove(pair);
        IMPOSSIBLE.add(pair);
        final String rendu = refund(level.getServer(), pair);
        AllianceRoad.sync(level.getServer(), a, b);
        if (fr.kodistan.interregne.tutorial.Rivale.estRivale(level.getServer(), b) || fr.kodistan.interregne.tutorial.Rivale.estRivale(level.getServer(), a))
        {
            // The tutorial's troops take no road
            return;
        }
        tell(level, a, "Aucune route de guerre possible jusqu'à l'ennemi" + (rendu.isEmpty() ? "." : " : " + rendu + ".")
          + " Les troupes partiront sans route.");
    }

    private static String refund(final MinecraftServer server, final RouteRegistry.Pair pair)
    {
        final PaiementVille paid = PAID.remove(pair);
        return paid == null || paid.total() <= 0 ? "" : paid.rendre(server);
    }

    private static IColony colony(final ServerLevel level, final int id)
    {
        return IColonyManager.getInstance().getColonyByWorld(id, level.getServer().overworld());
    }

    private static void tell(final ServerLevel level, final int id, final String text)
    {
        final IColony colony = colony(level, id);
        if (colony != null)
        {
            Diplomacy.notifyMembers(level.getServer(), colony, text);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        refundUnbuilt(event.getServer());
    }

    /** At the stop, the roads paid and still being studied give their price back; the sites under way are finished by the stop. */
    public static void refundUnbuilt(final MinecraftServer server)
    {
        PAID.values().forEach(paid -> paid.rendre(server));
        PAID.clear();
        BUILDING.clear();
        IMPOSSIBLE.clear();
    }
}
