package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.RouteSite;
import fr.kodistan.interregne.commerce.ImperialGate;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.Walls;
import fr.kodistan.interregne.war.WarAssaults;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * Keeps the standing roads off the towns that grow over them ({@link TerresRoutes}). A road caught at its end draws back to
 * the border or the gate; one caught in its middle goes round, else under the town, else it is closed. The ground of the
 * stretch it leaves is given back ({@link RouteMemoire}) once no caravan or troop has it ahead.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class TerresVeille
{
    private static final int EVERY = 100;
    /** A wall being replaced is down for a moment: its gate's road waits this long before drawing back to the border. */
    private static final int ATTENTE_MURAILLE = 20 * 120;
    /** How far from the town a way round leaves the road, and a tunnel starts down. */
    private static final int MARGE = 24;
    private static final int MARGE_TUNNEL = 60;
    /** A way round is worth building up to this many times the stretch it replaces, plus {@link #DETOUR_EN_PLUS}. */
    private static final int DETOUR_FOIS = 3;
    private static final int DETOUR_EN_PLUS = 200;
    /** A road left with fewer cells than this leads nowhere. */
    private static final int COURTE = 8;
    /** A line passing this close to a gate's threshold goes through it. */
    private static final int SEUIL = 2;
    /** Cells kept in mind past the threshold of a gate: through the wall, and as far as a tower is moved off a road. */
    private static final int PASSAGE = 12;
    /** Before the way to a gate is looked for again where none was found. */
    private static final int REPRISE = 20 * 300;

    /** Roads whose new stretch is being studied or built. */
    private static final Set<Integer> COUTURES = new HashSet<>();
    private static final List<TunnelVille> TUNNELS = new ArrayList<>();
    /** Towns whose gate a road was hooked to and is gone, with the tick it was first missed. */
    private static final Map<Integer, Integer> SANS_PORTE = new HashMap<>();
    /** Road ends no way to their gate was found for, with the tick to try again at. */
    private static final Map<RouteBout, Integer> RATES = new HashMap<>();
    /** The lands around each road when its edges were last looked at. */
    private static final Map<Integer, Long> LISIERES = new HashMap<>();
    /** The sites finished by the server's stop start nothing more: it would be left for the next world. */
    private static boolean arret;

    private record RouteBout(int route, boolean first)
    {
    }

    private TerresVeille()
    {
    }

    /** Whether a new stretch of this road is being studied or built. */
    public static boolean coud(final int road)
    {
        return COUTURES.contains(road);
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (fr.kodistan.interregne.admin.Pause.active() || server.overworld() == null)
        {
            return;
        }
        final ServerLevel level = server.overworld();
        RouteMemoire.get(server).avancer(level);
        final List<TunnelVille> finis = new ArrayList<>();
        for (final TunnelVille tunnel : List.copyOf(TUNNELS))
        {
            if (tunnel.tick())
            {
                finis.add(tunnel);
            }
        }
        TUNNELS.removeAll(finis);
        if (server.getTickCount() % EVERY == 0)
        {
            visiter(level);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        RouteMemoire.get(event.getServer()).orphelines(event.getServer());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        arret = true;
        abandonner();
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        abandonner();
        arret = false;
    }

    /** Drops what is being studied: the next visit finds it again. */
    public static void abandonner()
    {
        TUNNELS.forEach(TunnelVille::annuler);
        TUNNELS.clear();
        COUTURES.clear();
        SANS_PORTE.clear();
        RATES.clear();
        LISIERES.clear();
    }

    private static void visiter(final ServerLevel level)
    {
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        boolean lisiere = false;
        for (int route = 0; route < registry.roadCount(); route++)
        {
            if (!registry.standing(route) || COUTURES.contains(route) || enTravaux(level, registry, route))
            {
                continue;
            }
            // A road no site laid has no ground to give back
            if (registry.memoires(route).length == 0)
            {
                raccrocher(level, registry, route);
                continue;
            }
            if (attendSaPorte(level, registry, route))
            {
                continue;
            }
            final boolean[] fautes = fautes(level, registry, route);
            final int jonction = registry.jonction(route);
            if (jonction >= 0)
            {
                if (COUTURES.contains(jonction) || registry.standing(jonction) && premiere(fautes(level, registry, jonction)) >= 0)
                {
                    // The road it ends on moves first
                    continue;
                }
                if (registry.coupee(route) || !registry.standing(jonction))
                {
                    rebrancher(level, registry, route, fautes);
                    continue;
                }
            }
            final int debut = premiere(fautes);
            if (debut >= 0)
            {
                soigner(level, registry, route, fautes, debut);
            }
            else if (!raccrocher(level, registry, route) && !lisiere)
            {
                // One road a visit: its whole ground is gone through
                final long autour = autour(level, registry, route);
                lisiere = !Long.valueOf(autour).equals(LISIERES.put(route, autour));
                if (lisiere)
                {
                    debarrasser(level, registry, route);
                }
            }
        }
    }

    /** What the edges of a road depend on: its line, its gates, their walls, whose land lies along it. */
    private static long autour(final ServerLevel level, final RouteRegistry registry, final int route)
    {
        final RouteRegistry.Ligne ligne = registry.ligne(route);
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        long out = ligne.length();
        for (final boolean first : new boolean[] {true, false})
        {
            final IColony colony = ville(level, registry.colonies(route)[first ? 0 : 1]);
            final WallRegistry.Wall wall = colony == null ? null : WallRegistry.get(level.getServer()).of(colony);
            out = 31 * (31 * out + registry.porte(route, first)) + (wall == null ? 0 : wall.points().hashCode());
        }
        long ici = ChunkPos.INVALID_CHUNK_POS;
        for (int i = 0; i < ligne.length(); i++)
        {
            final long chunk = ChunkPos.asLong(ligne.x()[i] >> 4, ligne.z()[i] >> 4);
            if (chunk == ici)
            {
                continue;
            }
            ici = chunk;
            for (int dz = -16; dz <= 16; dz += 16)
            {
                for (int dx = -16; dx <= 16; dx += 16)
                {
                    out = 31 * out + terres.de(ligne.x()[i] + dx, ligne.z()[i] + dz);
                }
            }
        }
        return out;
    }

    private static int premiere(final boolean[] fautes)
    {
        for (int i = 0; i < fautes.length; i++)
        {
            if (fautes[i])
            {
                return i;
            }
        }
        return -1;
    }

    private static boolean[] fautes(final ServerLevel level, final RouteRegistry registry, final int route)
    {
        final RouteRegistry.Ligne ligne = registry.ligne(route);
        return TerresRoutes.interdites(ligne.x(), ligne.z(), ligne.mode(), TerresRoutes.terres(level), registry.bout(level, route, true), registry.bout(level, route, false));
    }

    /** Whether something else is at work on this road, on a wall it leads to, or marches along it. */
    private static boolean enTravaux(final ServerLevel level, final RouteRegistry registry, final int route)
    {
        if (RoadUpgrade.underWay(route))
        {
            return true;
        }
        for (final int ville : registry.colonies(route))
        {
            final IColony colony = ville(level, ville);
            if (colony != null && (Walls.building(colony) || WarAssaults.hasAssault(colony)))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean attendSaPorte(final ServerLevel level, final RouteRegistry registry, final int route)
    {
        for (final boolean first : new boolean[] {true, false})
        {
            final int ville = registry.colonies(route)[first ? 0 : 1];
            if (ville(level, ville) == null || registry.porte(route, first) < 0)
            {
                continue;
            }
            if (registry.bout(level, route, first).ville() > 0)
            {
                SANS_PORTE.remove(ville);
            }
            else if (level.getServer().getTickCount() - SANS_PORTE.computeIfAbsent(ville, key -> level.getServer().getTickCount()) < ATTENTE_MURAILLE)
            {
                return true;
            }
        }
        return false;
    }

    private static void soigner(final ServerLevel level, final RouteRegistry registry, final int route, final boolean[] fautes, final int debut)
    {
        final RouteRegistry.Ligne ligne = registry.ligne(route);
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        final int ville = terres.de(ligne.x()[debut], ligne.z()[debut]);
        int fin = debut;
        // A border that comes and goes over the road makes one stretch
        for (int i = debut; i < fautes.length && i <= fin + 2 * MARGE; i++)
        {
            fin = fautes[i] ? i : fin;
        }
        final int[] bouts = registry.colonies(route);
        if (ville == bouts[0] || debut == 0)
        {
            reculer(level, registry, route, fautes, true, ville);
        }
        else if (ville == bouts[1] || fin == fautes.length - 1)
        {
            if (registry.jonction(route) >= 0)
            {
                rebrancher(level, registry, route, fautes);
            }
            else
            {
                reculer(level, registry, route, fautes, false, ville);
            }
        }
        else
        {
            detourner(level, registry, route, fautes, debut, fin, ville);
        }
    }

    /**
     * The cell to leave the road by, from {@code depart} on: level, straight, on nobody's land and clear of it.
     *
     * @param loin how many cells to go when they are all good; the farthest good one is taken
     * @return -1 when there is none before the next town
     */
    private static int attache(final RouteRegistry.Ligne ligne, final TerresRoutes.Terres terres, final boolean[] fautes, final int depart, final int pas, final int loin)
    {
        int best = -1;
        for (int i = depart, n = 0; i >= 0 && i < ligne.length() && !fautes[i] && (n < loin || best < 0); i += pas, n++)
        {
            if (ligne.mode()[i] == RoutePlan.SURFACE && ligne.bend()[i] == 0 && RouteEnds.libre(terres, ligne.x()[i], ligne.z()[i]))
            {
                best = i;
            }
        }
        return best;
    }

    // --- At an end ---

    /** The road stops at the gate or at the border of the town that grew over its end. */
    private static void reculer(final ServerLevel level, final RouteRegistry registry, final int route, final boolean[] fautes, final boolean first, final int intruse)
    {
        final RouteRegistry.Ligne ligne = registry.ligne(route);
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        final int n = ligne.length();
        final int pas = first ? 1 : -1;
        final int ville = registry.colonies(route)[first ? 0 : 1];
        int faute = first ? 0 : n - 1;
        for (int i = faute; i >= 0 && i < n; i += pas)
        {
            if (fautes[i] && terres.de(ligne.x()[i], ligne.z()[i]) == intruse)
            {
                faute = i;
            }
        }
        int garde = -1;
        for (int i = faute + pas; i >= 0 && i < n && garde < 0; i += pas)
        {
            if (!fautes[i])
            {
                garde = attache(ligne, terres, fautes, i, pas, 1);
            }
        }
        final IColony colony = ville(level, ville);
        if (garde < 0 || colony == null || (first ? n - garde : garde + 1) < COURTE)
        {
            fermer(level, registry, route, intruse);
            return;
        }
        final RouteEnds.End frontiere = new RouteEnds.End(ligne.at(garde), null, ville, -1, true);
        // The gate the road goes through, else the one facing its other end
        final BlockPos loin = ligne.at(first ? n - 1 : 0);
        final RouteEnds.End bout = RouteEnds.of(level, colony, passage(level, colony, ligne, garde, first), loin);
        final int coupe = garde;
        final Runnable ici = () -> {
            if (bout.gate() >= 0)
            {
                plusTard(level, route, first);
            }
            coudre(level, route, ligne, first ? -1 : coupe, first ? coupe : n, null, 0, frontiere);
            annoncer(level, route, 0, "elle s'arrête désormais à la frontière de " + colony.getName() + ".");
        };
        if (bout.gate() < 0 && ville == intruse)
        {
            ici.run();
            return;
        }
        final int seuil = bout.gate() < 0 ? -1 : seuil(level, ligne, garde, first, bout);
        if (seuil >= 0)
        {
            coudre(level, route, ligne, first ? -1 : seuil, first ? seuil : n, null, 0, bout);
            annoncer(level, route, 0, "elle s'arrête désormais à la porte de " + colony.getName() + ".");
            return;
        }
        raccorder(level, route, ligne, coupe, first, bout, () -> annoncer(level, route, 0, "elle s'arrête désormais "
          + (bout.gate() < 0 ? "à la frontière de " : "à la porte de ") + colony.getName() + "."), () -> {
            if (ville == intruse)
            {
                ici.run();
            }
            else
            {
                fermer(level, registry, route, intruse);
            }
        });
    }

    /** Where the line enters the town's ring, its hall when it does not. */
    private static BlockPos passage(final ServerLevel level, final IColony colony, final RouteRegistry.Ligne ligne, final int garde, final boolean first)
    {
        final TerresRoutes.Bout dedans = TerresRoutes.bout(level, colony.getID(), 0);
        for (int i = garde; i >= 0 && i < ligne.length(); i += first ? -1 : 1)
        {
            if (dedans.enceinte().contient(ligne.x()[i], ligne.z()[i]))
            {
                return ligne.at(i);
            }
        }
        return colony.getCenter();
    }

    /** The cell of the line on the gate's threshold, when all the way from the border to it is allowed; -1 otherwise. */
    private static int seuil(final ServerLevel level, final RouteRegistry.Ligne ligne, final int garde, final boolean first, final RouteEnds.End porte)
    {
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        final TerresRoutes.Bout bout = TerresRoutes.bout(level, porte);
        boolean chezLui = false;
        for (int i = garde; i >= 0 && i < ligne.length(); i += first ? -1 : 1)
        {
            final int ville = terres.de(ligne.x()[i], ligne.z()[i]);
            if (ville != 0 && ville != porte.colony() || ville == 0 && chezLui || bout.enceinte().contient(ligne.x()[i], ligne.z()[i]))
            {
                return -1;
            }
            chezLui |= ville != 0;
            if (Math.abs(ligne.x()[i] - porte.at().getX()) <= SEUIL && Math.abs(ligne.z()[i] - porte.at().getZ()) <= SEUIL)
            {
                return i;
            }
        }
        return -1;
    }

    /** A town's wall is up: this end goes on to its gate, at once or when the road is free. */
    static void versPorte(final ServerLevel level, final int route, final boolean first)
    {
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        registry.aRaccorder(route, first, true);
        RATES.remove(new RouteBout(route, first));
        if (!arret && !COUTURES.contains(route) && !enTravaux(level, registry, route))
        {
            raccrocher(level, registry, route);
        }
    }

    /** No way to the gate for now. */
    private static void plusTard(final ServerLevel level, final int route, final boolean first)
    {
        RouteRegistry.get(level.getServer()).aRaccorder(route, first, true);
        RATES.put(new RouteBout(route, first), level.getServer().getTickCount() + REPRISE);
    }

    /**
     * Leads the ends that wait for it to the gate their town has now.
     *
     * @return whether a stretch is being sewn
     */
    private static boolean raccrocher(final ServerLevel level, final RouteRegistry registry, final int route)
    {
        for (final boolean first : new boolean[] {true, false})
        {
            if (!registry.aRaccorder(route, first) || RATES.getOrDefault(new RouteBout(route, first), 0) > level.getServer().getTickCount())
            {
                continue;
            }
            final int ville = registry.colonies(route)[first ? 0 : 1];
            final IColony colony = ville(level, ville);
            final RouteRegistry.Hook hook = registry.hooks(ville).stream().filter(one -> one.road() == route && one.first() == first).findFirst().orElse(null);
            final RouteRegistry.Ligne ligne = registry.ligne(route);
            final RouteEnds.End porte = colony == null || hook == null ? null : RouteEnds.of(level, colony, hook.at(), ligne.at(first ? ligne.length() - 1 : 0));
            if (porte == null || porte.gate() < 0)
            {
                registry.aRaccorder(route, first, false);
                continue;
            }
            if (RouteHooks.meme(porte, hook))
            {
                registry.rehook(hook, ville, porte.gate());
                registry.aRaccorder(route, first, false);
                registry.broadcast();
                continue;
            }
            raccorder(level, route, ligne, first ? 0 : ligne.length() - 1, first, porte, () -> {}, () -> {
                InterregneMod.LOGGER.warn("Route {} : aucun raccord possible jusqu'à la porte {} de la ville {}", route, porte.gate(), porte.colony());
                plusTard(level, route, first);
            });
            return true;
        }
        return false;
    }

    /** Studies and builds the stretch from a new end to the cell {@code coupe}. */
    private static void raccorder(final ServerLevel level, final int route, final RouteRegistry.Ligne ligne, final int coupe, final boolean first, final RouteEnds.End bout,
      final Runnable fait, final Runnable rate)
    {
        final RouteEnds.End ici = nu(ligne.at(coupe));
        etudier(level, route, first ? bout : ici, first ? ici : bout, -1, plan -> {
            if (plan == null)
            {
                COUTURES.remove(route);
                rate.run();
                return;
            }
            batir(level, route, ligne, first ? -1 : coupe, first ? coupe : ligne.length(), plan, first ? bout : null, first ? null : bout, fait);
        });
    }

    // --- In the middle ---

    private static void detourner(final ServerLevel level, final RouteRegistry registry, final int route, final boolean[] fautes, final int debut, final int fin,
      final int intruse)
    {
        final RouteRegistry.Ligne ligne = registry.ligne(route);
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        final int de = attache(ligne, terres, fautes, debut - 1, -1, MARGE);
        final int a = attache(ligne, terres, fautes, fin + 1, 1, MARGE);
        final IColony departA = ville(level, registry.colonies(route)[0]);
        final IColony departB = registry.jonction(route) >= 0 ? null : ville(level, registry.colonies(route)[1]);
        if (de < 0 && a < 0 || de < 0 && departA == null || a < 0 && departB == null)
        {
            fermer(level, registry, route, intruse);
            return;
        }
        // No room between the town and an end: that end is drawn again
        final RouteEnds.End endA = de < 0 ? RouteEnds.of(level, departA, departA.getCenter(), ligne.at(a)) : null;
        final RouteEnds.End endB = a < 0 ? RouteEnds.of(level, departB, departB.getCenter(), ligne.at(de)) : null;
        final int long0 = (a < 0 ? ligne.length() : a) - Math.max(0, de);
        etudier(level, route, endA != null ? endA : nu(ligne.at(de)), endB != null ? endB : nu(ligne.at(a)), -1, plan -> {
            if (plan != null && plan.length() <= DETOUR_FOIS * long0 + DETOUR_EN_PLUS)
            {
                batir(level, route, ligne, de, a < 0 ? ligne.length() : a, plan, endA, endB,
                  () -> annoncer(level, route, intruse, "elle contourne désormais " + nom(level, intruse) + "."));
                return;
            }
            passerDessous(level, registry, route, ligne, fautes, debut, fin, intruse);
        });
    }

    private static void passerDessous(final ServerLevel level, final RouteRegistry registry, final int route, final RouteRegistry.Ligne ligne, final boolean[] fautes,
      final int debut, final int fin, final int intruse)
    {
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        final int de = attache(ligne, terres, fautes, debut - 1, -1, MARGE_TUNNEL);
        final int a = attache(ligne, terres, fautes, fin + 1, 1, MARGE_TUNNEL);
        if (de < 0 || a < 0)
        {
            COUTURES.remove(route);
            fermer(level, registry, route, intruse);
            return;
        }
        TUNNELS.add(new TunnelVille(level, route, de, a, plan -> {
            if (plan == null)
            {
                COUTURES.remove(route);
                fermer(level, registry, route, intruse);
                return;
            }
            batir(level, route, ligne, de, a, plan, null, null, () -> tunnelAnnonce(level, route, intruse));
        }));
    }

    private static void tunnelAnnonce(final ServerLevel level, final int route, final int intruse)
    {
        dire(level, route, intruse, "⚒ Tunnel sous la ville : la route " + trajet(level, route) + " passe sous " + nom(level, intruse) + ".");
    }

    // --- Branches ---

    /** A branch whose junction is gone meets its road again, or goes to its town by itself. */
    private static void rebrancher(final ServerLevel level, final RouteRegistry registry, final int route, final boolean[] fautes)
    {
        final RouteRegistry.Ligne ligne = registry.ligne(route);
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        int coupe = -1;
        for (int i = ligne.length() - 1; i >= 0 && coupe < 0; i--)
        {
            if (!fautes[i])
            {
                coupe = attache(ligne, terres, fautes, i, -1, 1);
            }
        }
        if (coupe < COURTE)
        {
            fermer(level, registry, route, 0);
            return;
        }
        final int de = coupe;
        final int tronc = registry.jonction(route);
        final int but = registry.standing(tronc) ? proche(registry.ligne(tronc), terres, ligne.at(de)) : -1;
        if (but < 0)
        {
            seule(level, registry, route, ligne, de);
            return;
        }
        etudier(level, route, nu(ligne.at(de)), nu(registry.ligne(tronc).at(but)), tronc, plan -> {
            if (plan == null)
            {
                COUTURES.remove(route);
                seule(level, registry, route, ligne, de);
                return;
            }
            final RouteBuilder chantier = chantier(level, registry, route, plan, null, null);
            RouteSite.launch(level, chantier, secondes(plan), Component.literal("⚒ Raccord de route"), () -> {
                COUTURES.remove(route);
                final int[] avant = registry.memoires(route);
                if (!registry.standing(route) || !registry.standing(tronc) || registry.ligne(route).x() != ligne.x()
                      || !registry.rejoindre(route, de, plan, chantier.memoire(), tronc))
                {
                    RouteMemoire.get(level.getServer()).effacer(chantier.memoire(), null, new long[0]);
                    return;
                }
                rendre(level, route, ligne, de, ligne.length(), avant, registry.ligne(route));
            });
        });
    }

    private static int proche(final RouteRegistry.Ligne tronc, final TerresRoutes.Terres terres, final BlockPos de)
    {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < tronc.length(); i++)
        {
            final double d = tronc.at(i).distSqr(de);
            if (d < bestD && tronc.mode()[i] == RoutePlan.SURFACE && tronc.bend()[i] == 0 && RouteEnds.libre(terres, tronc.x()[i], tronc.z()[i]))
            {
                best = i;
                bestD = d;
            }
        }
        return best;
    }

    /** The branch goes on alone to where the road it ended on used to lead it. */
    private static void seule(final ServerLevel level, final RouteRegistry registry, final int route, final RouteRegistry.Ligne ligne, final int de)
    {
        final int but = registry.colonies(route)[1];
        final IColony colony = ville(level, but);
        final BlockPos marche = but == RouteRegistry.EMPIRE ? ImperialRoutes.get(level.getServer()).arrivee(level, route) : null;
        if (colony == null && marche == null)
        {
            fermer(level, registry, route, 0);
            return;
        }
        final RouteEnds.End bout = colony != null ? RouteEnds.of(level, colony, colony.getCenter(), ligne.at(de))
                                     : ImperialGate.estPorteSud(marche) ? RouteEnds.empire(marche) : RouteEnds.of(level, null, marche, ligne.at(de));
        etudier(level, route, nu(ligne.at(de)), bout, -1, plan -> {
            if (plan == null)
            {
                COUTURES.remove(route);
                fermer(level, registry, route, 0);
                return;
            }
            batir(level, route, ligne, de, ligne.length(), plan, null, bout, () -> {});
        });
    }

    // --- Sewing ---

    private static RouteEnds.End nu(final BlockPos at)
    {
        return new RouteEnds.End(at, null, 0, -1, false);
    }

    /** Studies a new stretch; the road counts as being sewn from here on, until the callback or its site says otherwise. */
    private static void etudier(final ServerLevel level, final int route, final RouteEnds.End endA, final RouteEnds.End endB, final int tronc, final Consumer<RoutePlan> fini)
    {
        if (arret)
        {
            return;
        }
        COUTURES.add(route);
        final Consumer<RoutePlan> encore = plan -> {
            // Dropped meanwhile (server stopping)
            if (COUTURES.contains(route))
            {
                fini.accept(plan);
            }
        };
        final boolean parti = RouteRegistry.get(level.getServer()).colonies(route)[1] == RouteRegistry.EMPIRE && tronc < 0
                                ? RoutePlanning.study(level, endA, endB, RoutePlanning.SEULE, null, RoutePlanning.porteeImperiale(level), RoutePlanning.IMPERIAL_BUDGET_MILLIS, encore)
                                : RoutePlanning.study(level, endA, endB, tronc < 0 ? RoutePlanning.SEULE : tronc, encore);
        if (!parti)
        {
            fini.accept(null);
        }
    }

    private static int secondes(final RoutePlan plan)
    {
        return Math.max(3, Math.min(10, 3 + plan.length() / 100));
    }

    private static RouteBuilder chantier(final ServerLevel level, final RouteRegistry registry, final int route, final RoutePlan plan, @Nullable final RouteEnds.End endA,
      @Nullable final RouteEnds.End endB)
    {
        return new RouteBuilder(level, plan, registry.war(route) ? RoadStyle.WAR : RoadStyle.of(registry.level(route)), route, TerresRoutes.bout(level, endA),
          TerresRoutes.bout(level, endB));
    }

    /** Builds a stretch of a road, then puts it in the place of the cells between {@code de} and {@code a}. */
    private static void batir(final ServerLevel level, final int route, final RouteRegistry.Ligne ligne, final int de, final int a, final RoutePlan plan,
      @Nullable final RouteEnds.End endA, @Nullable final RouteEnds.End endB, final Runnable fait)
    {
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        final RouteBuilder chantier = chantier(level, registry, route, plan, endA, endB);
        RouteSite.launch(level, chantier, secondes(plan), Component.literal("⚒ Raccord de route"), () -> {
            COUTURES.remove(route);
            if (!registry.standing(route) || registry.ligne(route).x() != ligne.x())
            {
                RouteMemoire.get(level.getServer()).effacer(chantier.memoire(), null, new long[0]);
                return;
            }
            coudre(level, route, ligne, de, a, plan, chantier.memoire(), endA != null ? endA : endB);
            fait.run();
        });
    }

    private static void coudre(final ServerLevel level, final int route, final RouteRegistry.Ligne ligne, final int de, final int a, @Nullable final RoutePlan plan,
      final int memoire, @Nullable final RouteEnds.End bout)
    {
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        final int[] avant = registry.memoires(route);
        registry.recoudre(route, de, a, plan, memoire, bout);
        if (bout != null)
        {
            registry.passage(route, de < 0, bout.gate() < 0 ? null : plan == null ? passage(ligne, de < 0 ? a : de, de < 0 ? -1 : 1) : passage(bout));
            if (bout.gate() >= 0)
            {
                registry.aRaccorder(route, de < 0, false);
            }
        }
        rendre(level, route, ligne, de, a, avant, registry.ligne(route));
    }

    /** The cells the road had through the gate it now stops at. */
    private static int[] passage(final RouteRegistry.Ligne ligne, final int seuil, final int pas)
    {
        final List<Integer> out = new ArrayList<>();
        for (int k = 1, i = seuil + pas; k <= PASSAGE && i >= 0 && i < ligne.length(); k++, i += pas)
        {
            out.add(ligne.x()[i]);
            out.add(ligne.z()[i]);
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Straight through the gate. */
    private static int[] passage(final RouteEnds.End porte)
    {
        final int[] out = new int[2 * PASSAGE];
        for (int k = 1; k <= PASSAGE; k++)
        {
            out[2 * k - 2] = porte.lead().x() - k * porte.lead().nx();
            out[2 * k - 1] = porte.lead().z() - k * porte.lead().nz();
        }
        return out;
    }

    /** Gives back the ground of the cells strictly between {@code de} and {@code a} of a line that has just been changed. */
    private static void rendre(final ServerLevel level, final int route, final RouteRegistry.Ligne ancienne, final int de, final int a, final int[] memoires, final RouteRegistry.Ligne nouvelle)
    {
        final RouteMemoire memoire = RouteMemoire.get(level.getServer());
        if (a - de > 1 && memoires.length > 0)
        {
            final Proches cellules = new Proches();
            final long[] trace = new long[a - de - 1];
            for (int i = 0; i < ancienne.length(); i++)
            {
                cellules.ajouter(ancienne.x()[i], ancienne.z()[i], i);
                if (i > de && i < a)
                {
                    trace[i - de - 1] = ancienne.at(i).asLong();
                }
            }
            for (final int one : memoires)
            {
                final LongOpenHashSet colonnes = memoire.colonnes(one);
                colonnes.removeIf((long column) -> {
                    final int proche = cellules.proche(BlockPos.getX(column), BlockPos.getZ(column));
                    return proche <= de || proche >= a;
                });
                memoire.effacer(one, colonnes, trace);
            }
        }
        debarrasser(level, RouteRegistry.get(level.getServer()), route);
        ImperialRoutes.get(level.getServer()).suivre(RouteRegistry.get(level.getServer()));
        RouteRegistry.get(level.getServer()).broadcast();
        InterregneMod.LOGGER.info("Route recousue : {} cellules au lieu de {}", nouvelle.length(), ancienne.length());
    }

    /** The edges, banks and trees of a road on a town's land go as well, but along its stretch from the border to the gate. */
    private static void debarrasser(final ServerLevel level, final RouteRegistry registry, final int route)
    {
        final RouteRegistry.Ligne ligne = registry.ligne(route);
        final TerresRoutes.Terres terres = TerresRoutes.terres(level);
        final TerresRoutes.Bout boutA = registry.bout(level, route, true);
        final TerresRoutes.Bout boutB = registry.bout(level, route, false);
        final int[] permis = TerresRoutes.permis(ligne.x(), ligne.z(), terres, boutA, boutB);
        final Proches cellules = new Proches();
        for (int i = 0; i < ligne.length(); i++)
        {
            cellules.ajouter(ligne.x()[i], ligne.z()[i], i);
        }
        for (final int memoire : registry.memoires(route))
        {
            final LongOpenHashSet colonnes = RouteMemoire.get(level.getServer()).colonnes(memoire);
            colonnes.removeIf((long column) -> {
                final int x = BlockPos.getX(column);
                final int z = BlockPos.getZ(column);
                if (terres.de(x, z) == 0)
                {
                    return true;
                }
                final int i = cellules.proche(x, z);
                return sousTerre(ligne, i) || TerresRoutes.admet(terres, x, z, permis[i], boutA, boutB);
            });
            RouteMemoire.get(level.getServer()).effacer(memoire, colonnes, new long[0]);
        }
    }

    /** In a tunnel, past its portals. */
    private static boolean sousTerre(final RouteRegistry.Ligne ligne, final int i)
    {
        return i > 0 && i + 1 < ligne.length() && ligne.mode()[i - 1] == RoutePlan.TUNNEL && ligne.mode()[i] == RoutePlan.TUNNEL && ligne.mode()[i + 1] == RoutePlan.TUNNEL;
    }

    /** The nearest cell of a line to a column. */
    private static final class Proches
    {
        private final Map<Long, List<int[]>> cases = new HashMap<>();
        private final List<int[]> toutes = new ArrayList<>();

        void ajouter(final int x, final int z, final int i)
        {
            final int[] cell = {x, z, i};
            toutes.add(cell);
            cases.computeIfAbsent(BlockPos.asLong(x >> 4, 0, z >> 4), key -> new ArrayList<>()).add(cell);
        }

        int proche(final int x, final int z)
        {
            int[] best = null;
            for (int dz = -1; dz <= 1; dz++)
            {
                for (int dx = -1; dx <= 1; dx++)
                {
                    best = plusProche(cases.getOrDefault(BlockPos.asLong((x >> 4) + dx, 0, (z >> 4) + dz), List.of()), best, x, z);
                }
            }
            best = best == null ? plusProche(toutes, null, x, z) : best;
            return best[2];
        }

        private static int[] plusProche(final List<int[]> cells, @Nullable final int[] known, final int x, final int z)
        {
            int[] best = known;
            for (final int[] cell : cells)
            {
                best = best == null || carre(cell, x, z) < carre(best, x, z) ? cell : best;
            }
            return best;
        }

        private static long carre(final int[] cell, final int x, final int z)
        {
            return (long) (cell[0] - x) * (cell[0] - x) + (long) (cell[1] - z) * (cell[1] - z);
        }
    }

    // --- Closing ---

    /** Takes a road out, its ground given back once nobody has it ahead. */
    static void effacer(final ServerLevel level, final int route)
    {
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        final RouteRegistry.Ligne ligne = registry.ligne(route);
        final long[] trace = new long[ligne.length()];
        for (int i = 0; i < trace.length; i++)
        {
            trace[i] = ligne.at(i).asLong();
        }
        for (final int memoire : registry.memoires(route))
        {
            RouteMemoire.get(level.getServer()).effacer(memoire, null, trace);
        }
        final int[] bouts = registry.colonies(route);
        registry.erase(route);
        registry.delier(bouts[0], bouts[1]);
        ImperialRoutes.get(level.getServer()).fermer(route);
        registry.broadcast();
    }

    private static void fermer(final ServerLevel level, final RouteRegistry registry, final int route, final int intruse)
    {
        final String trajet = trajet(level, route);
        final int[] bouts = registry.colonies(route);
        final boolean chezLui = intruse == 0 || intruse == bouts[0] || intruse == bouts[1];
        effacer(level, route);
        dire(level, route, intruse, "§cRoute " + trajet + " fermée§r" + (chezLui ? "." : " : " + nom(level, intruse) + " lui barre le passage."));
    }

    // --- Words ---

    @Nullable
    private static IColony ville(final ServerLevel level, final int id)
    {
        return id <= 0 ? null : IColonyManager.getInstance().getColonyByWorld(id, level);
    }

    private static String nom(final ServerLevel level, final int id)
    {
        final IColony colony = ville(level, id);
        return colony != null ? colony.getName() : id == RouteRegistry.EMPIRE ? "l'Empire" : "un poste commercial";
    }

    private static String trajet(final ServerLevel level, final int route)
    {
        final int[] bouts = RouteRegistry.get(level.getServer()).colonies(route);
        return "de " + nom(level, bouts[0]) + " à " + nom(level, bouts[1]);
    }

    private static void annoncer(final ServerLevel level, final int route, final int intruse, final String quoi)
    {
        dire(level, route, intruse, "⚒ Route " + trajet(level, route) + " : " + quoi);
    }

    private static void dire(final ServerLevel level, final int route, final int intruse, final String text)
    {
        final int[] bouts = RouteRegistry.get(level.getServer()).colonies(route);
        for (final int id : new TreeSet<>(List.of(bouts[0], bouts[1], intruse)))
        {
            final IColony colony = ville(level, id);
            if (colony != null)
            {
                Diplomacy.notifyMembers(level.getServer(), colony, text);
            }
        }
        InterregneMod.LOGGER.info("Route {} : {}", route, text);
    }
}
