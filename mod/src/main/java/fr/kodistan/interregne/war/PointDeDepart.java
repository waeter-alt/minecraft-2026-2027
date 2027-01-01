package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.walls.Walls;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Where an assault starts. One place for the banner and for its troops: they used to be picked apart, and the troops stood
 * on the far side of the town while the banner was in front of its gate (S14, 2026-12-31).
 * <p>
 * It is on the war road {@code siegeBannerDistance} blocks before the town, or on the straight line between the two towns:
 * flat dry ground outside every town, from which one can walk, dry-shod, to the wall aimed at or to the edge of the town.
 * Failing that, the least bad place of the same sweep. Only loaded ground is ever read ({@link ZoneDeBataille} brings it).
 */
public final class PointDeDepart
{
    /** No troop stands further than this from its banner. */
    public static final int PRES = 12;
    /** Cells read per tick while the troops approach. */
    public static final int BUDGET = 1500;
    /** Time the ground gets to load before the troops' arrival, then the most the arrival is put off, in ticks. */
    public static final int AVANCE = 90 * 20;
    static final int REPORT = 30 * 20;

    private static final int COTE_ROUTE = 11;
    private static final int[] RECULS = {0, -16, -28, -34, 16, 32, 48, 64, 80, 96, 112, 128};
    private static final int PAS_ANGLE = 20;
    private static final int LARGE = 12;
    /** Places tried around the same point, when a river or a cliff runs through it. */
    private static final int REPRISES = 4;
    /**
     * Cells of one walk to the town, then of all those of one side of the town. The cap is per side: a vast country without a
     * way in, on the attacker's side, must not use up the search before the other sides are tried.
     */
    private static final int MARCHE_MAX = 40_000;
    private static final int COTE_MAX = 50_000;

    /**
     * @param etendard the banner's feet
     * @param rangs    one place per troop, the légionnaires first: they stand in front
     * @param face     towards the town
     * @param route    « oui », « non », « rivale » or « imposé », for the log
     */
    public record Depart(BlockPos etendard, List<BlockPos> rangs, Direction face, String route)
    {
        /** The troop standing furthest from the banner, in blocks. */
        public int ecart()
        {
            return (int) Math.ceil(rangs.stream().mapToDouble(r -> Math.sqrt(r.distSqr(etendard))).max().orElse(0));
        }
    }

    private PointDeDepart()
    {
    }

    /** The whole search at once on what is loaded (GameTests, benches); null when nothing is. {@code impose} is a place picked by the caller. */
    @Nullable
    public static Depart immediat(final ServerLevel level, final IColony attaquante, final IColony defenseure, final int legionnaires, final int archeres,
      @Nullable final BlockPos impose)
    {
        if (impose != null)
        {
            // From the ground itself: on good ground, exactly there
            final BlockPos libre = WarAssaults.debout(level, impose.below(), 4, 3);
            // Nothing to stand on nearby (water, a cliff): the surface right there
            final BlockPos etendard = libre != null ? libre : level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, impose);
            return ranger(level, etendard, defenseure.getCenter(), legionnaires, archeres, "imposé");
        }
        final Recherche recherche = new Recherche(level, attaquante, defenseure);
        while (!recherche.avancer(Integer.MAX_VALUE))
        {
        }
        return recherche.depart(legionnaires, archeres);
    }

    /** Roughly where it will be, before any ground is loaded. */
    static BlockPos estimer(final IColony attaquante, final IColony defenseure, @Nullable final BlockPos[] route)
    {
        final BlockPos c = defenseure.getCenter();
        final double loin = Walls.COLONY_RADIUS * 16 + 8 + Config.SIEGE_BANNER_DISTANCE.get();
        for (int i = route == null ? -1 : route.length - 1; i >= 0; i--)
        {
            if (Math.hypot(route[i].getX() - c.getX(), route[i].getZ() - c.getZ()) >= loin)
            {
                return route[i];
            }
        }
        final double angle = angle(c, attaquante.getCenter());
        return new BlockPos(c.getX() + (int) Math.round(Math.cos(angle) * loin), c.getY(), c.getZ() + (int) Math.round(Math.sin(angle) * loin));
    }

    /** From {@code de} towards {@code vers}; north when they are the same place. */
    private static double angle(final BlockPos de, final BlockPos vers)
    {
        final int dx = vers.getX() - de.getX();
        final int dz = vers.getZ() - de.getZ();
        return dx == 0 && dz == 0 ? -Math.PI / 2 : Math.atan2(dz, dx);
    }

    /**
     * A band getting near its target: waits for its battlefield, then looks for its starting place a little every tick. The
     * same for the player's troops, the rival's and those on the war road.
     */
    public static final class Approche
    {
        public enum Etat
        {
            ATTEND, PRETE, IMPOSSIBLE
        }

        private final ServerLevel level;
        private final IColony attaquante;
        private final IColony defenseure;
        @Nullable private Recherche recherche;
        private boolean finie;

        public Approche(final ServerLevel level, final IColony attaquante, final IColony defenseure)
        {
            this.level = level;
            this.attaquante = attaquante;
            this.defenseure = defenseure;
            ZoneDeBataille.ouvrir(level, attaquante, defenseure);
        }

        public Etat avancer(final int budget)
        {
            if (!finie && ZoneDeBataille.prete(attaquante.getID(), defenseure.getID()))
            {
                if (recherche == null)
                {
                    recherche = new Recherche(level, attaquante, defenseure);
                }
                finie = recherche.avancer(budget);
            }
            return !finie ? Etat.ATTEND : recherche.trouve == null ? Etat.IMPOSSIBLE : Etat.PRETE;
        }

        /** Whether troops due at {@code arrivee} (game time) have waited for the ground as long as they may. */
        public boolean tropTard(final long arrivee)
        {
            final long depuis = ZoneDeBataille.depuis(attaquante.getID(), defenseure.getID());
            return level.getGameTime() > Math.max(arrivee, depuis + AVANCE) + REPORT;
        }

        public Depart depart(final int legionnaires, final int archeres)
        {
            return recherche.depart(legionnaires, archeres);
        }
    }

    /** The sweep itself, cut into slices. */
    private static final class Recherche
    {
        private record Centre(int x, int z, boolean route) {}

        private record Case(BlockPos pos, double reste) {}

        private final ServerLevel level;
        private final IColony defenseure;
        private final BlockPos ville;
        private final boolean rivale;
        private final Deque<Centre> centres = new ArrayDeque<>();
        private final double angle;
        private int essai;
        private double bord = -1;

        /** Cells from which this aim cannot be walked to: another place among them is no better. */
        private final LongSet mortes = new LongOpenHashSet();
        /** Cells of the walks given up half-way on this side of the town: not walked twice, but forgotten on the next side. */
        private final LongSet abandonnees = new LongOpenHashSet();
        @Nullable private BlockPos vise;
        @Nullable private PriorityQueue<Case> file;
        private final LongSet vues = new LongOpenHashSet();
        @Nullable private Centre courant;
        /** Further tries left around {@link #courant}. */
        private int reprises;
        private BlockPos candidat;
        /** The walk ran into {@link #abandonnees}: its end proves nothing. */
        private boolean douteuse;
        private long lues;
        /** {@link #lues} when this side of the town was begun. */
        private long debutCote;

        @Nullable private BlockPos trouve;
        private boolean parRoute;
        @Nullable private BlockPos sansChemin;
        private boolean sansCheminRoute;
        @Nullable private BlockPos penteSeche;

        Recherche(final ServerLevel level, final IColony attaquante, final IColony defenseure)
        {
            this.level = level;
            this.defenseure = defenseure;
            this.ville = defenseure.getCenter();
            this.rivale = Rivale.estRivaleDe(level.getServer(), attaquante.getID(), defenseure.getID())
                            || Rivale.estRivaleDe(level.getServer(), defenseure.getID(), attaquante.getID());
            final BlockPos[] route = RouteRegistry.get(level.getServer()).pathBetween(attaquante.getID(), defenseure.getID());
            BlockPos vers = attaquante.getCenter();
            if (route != null && route.length > 1)
            {
                vers = surLaRoute(route);
            }
            this.angle = PointDeDepart.angle(ville, vers);
        }

        /** The road runs from the attacker to the defender: back up from its end to the first cell outside the town. */
        private BlockPos surLaRoute(final BlockPos[] route)
        {
            int sortie = route.length - 1;
            while (sortie > 0 && (!charge(level, route[sortie].getX(), route[sortie].getZ()) || defenseure.isCoordInColony(level, route[sortie])))
            {
                sortie--;
            }
            // Counted from the town, not along the road: it may follow the edge a long way before going in
            int depart = sortie;
            while (depart > 0 && horsDeVille(route[depart]) < Config.SIEGE_BANNER_DISTANCE.get())
            {
                depart -= Math.min(4, depart);
            }
            for (final int recul : RECULS)
            {
                final int at = depart - recul;
                // A short road ends before some of these places, on either side
                if (at < 0 || at >= route.length)
                {
                    continue;
                }
                final BlockPos suivant = route[Math.min(route.length - 1, at + 1)];
                final BlockPos avant = route[Math.max(0, at - 1)];
                // Beside the road, not on it: to its left first
                final double cx = -(suivant.getZ() - avant.getZ());
                final double cz = suivant.getX() - avant.getX();
                final double n = Math.max(1, Math.hypot(cx, cz));
                for (final int cote : new int[] {COTE_ROUTE, -COTE_ROUTE})
                {
                    centres.add(new Centre(route[at].getX() + (int) Math.round(cx / n * cote), route[at].getZ() + (int) Math.round(cz / n * cote), true));
                }
            }
            return route[depart];
        }

        /** Blocks between this place and the edge of the town, straight towards its centre. */
        private double horsDeVille(final BlockPos pos)
        {
            return Math.hypot(pos.getX() - ville.getX(), pos.getZ() - ville.getZ()) - bord(PointDeDepart.angle(ville, pos));
        }

        /** The next place to try: along the road, then along the straight line, then further and further around the town. */
        @Nullable
        private Centre suivant()
        {
            if (!centres.isEmpty())
            {
                return centres.poll();
            }
            final int tours = 360 / PAS_ANGLE;
            if (essai >= tours * RECULS.length)
            {
                return null;
            }
            final int k = essai / RECULS.length;
            final double a = angle + Math.toRadians(PAS_ANGLE * ((k + 1) / 2) * (k % 2 == 0 ? -1 : 1));
            if (essai % RECULS.length == 0)
            {
                bord = bord(a);
                debutCote = lues;
                abandonnees.clear();
            }
            final double loin = bord + Config.SIEGE_BANNER_DISTANCE.get() + RECULS[essai++ % RECULS.length];
            return new Centre(ville.getX() + (int) Math.round(Math.cos(a) * loin), ville.getZ() + (int) Math.round(Math.sin(a) * loin), false);
        }

        /** Enough was read on this side: on to the next one. */
        private void changerDeCote()
        {
            reprises = 0;
            if (!centres.isEmpty())
            {
                centres.clear();
            }
            else
            {
                essai = (essai + RECULS.length - 1) / RECULS.length * RECULS.length;
            }
        }

        /** How far the town's land goes this way. Unloaded land is taken as its first radius. */
        private double bord(final double a)
        {
            for (int d = 8; d < 240; d += 4)
            {
                final int x = ville.getX() + (int) Math.round(Math.cos(a) * d);
                final int z = ville.getZ() + (int) Math.round(Math.sin(a) * d);
                if (charge(level, x, z) ? !defenseure.isCoordInColony(level, new BlockPos(x, ville.getY(), z)) : d >= Walls.COLONY_RADIUS * 16)
                {
                    return d;
                }
            }
            return 240;
        }

        /** @return whether the search is over */
        boolean avancer(final int budget)
        {
            final long fin = lues + budget;
            while (trouve == null && lues < fin)
            {
                if (file != null)
                {
                    marcher();
                    continue;
                }
                if (lues - debutCote > COTE_MAX)
                {
                    changerDeCote();
                }
                if (reprises > 0)
                {
                    reprises--;
                }
                else
                {
                    courant = suivant();
                    reprises = REPRISES;
                }
                if (courant == null)
                {
                    replier();
                    return true;
                }
                candidat = plat(courant.x(), courant.z());
                if (candidat == null)
                {
                    reprises = 0;
                    continue;
                }
                final BlockPos mur = WarAssaults.piedDuMur(level, defenseure, candidat);
                if (mur == null ? vise != null : !mur.equals(vise))
                {
                    mortes.clear();
                    abandonnees.clear();
                    vise = mur;
                }
                vues.clear();
                douteuse = false;
                file = new PriorityQueue<>(Comparator.comparingDouble(Case::reste));
                vues.add(cle(candidat));
                file.add(new Case(candidat, 0));
            }
            return trouve != null;
        }

        /** One more cell of the walk from the candidate. */
        private void marcher()
        {
            final Case ici = file.poll();
            if (ici == null || vues.size() > MARCHE_MAX || lues - debutCote > COTE_MAX)
            {
                (ici == null && !douteuse ? mortes : abandonnees).addAll(vues);
                file = null;
                retenir(candidat);
                return;
            }
            lues++;
            for (final Direction cote : Direction.Plane.HORIZONTAL)
            {
                final BlockPos la = pas(level, ici.pos(), cote);
                if (la == null || mortes.contains(cle(la)))
                {
                    continue;
                }
                if (abandonnees.contains(cle(la)))
                {
                    douteuse = true;
                    continue;
                }
                if (!vues.add(cle(la)))
                {
                    continue;
                }
                if (vise == null ? defenseure.isCoordInColony(level, la) : Math.abs(la.getX() - vise.getX()) <= 3 && Math.abs(la.getZ() - vise.getZ()) <= 3)
                {
                    file = null;
                    trouve = candidat;
                    parRoute = courant.route();
                    return;
                }
                final BlockPos but = vise == null ? ville : vise;
                file.add(new Case(la, Math.hypot(la.getX() - but.getX(), la.getZ() - but.getZ())));
            }
        }

        /** Good ground with no way to the town: the highest of them, troops gathered at the bottom of a ravine never climb out. */
        private void retenir(final BlockPos pos)
        {
            if (sansChemin == null || pos.getY() > sansChemin.getY())
            {
                sansChemin = pos;
                sansCheminRoute = courant.route();
            }
        }

        /** Nothing suits: the least bad of what was seen, down to the first loaded ground from outside to the town centre. */
        private void replier()
        {
            trouve = sansChemin != null ? sansChemin : penteSeche;
            vise = null;
            parRoute = sansChemin != null && sansCheminRoute;
            for (int passe = 0; passe < 2 && trouve == null; passe++)
            {
                for (double d = bord(angle) + Config.SIEGE_BANNER_DISTANCE.get(); d >= 0 && trouve == null; d -= 2)
                {
                    final int x = ville.getX() + (int) Math.round(Math.cos(angle) * d);
                    final int z = ville.getZ() + (int) Math.round(Math.sin(angle) * d);
                    final BlockPos pos = charge(level, x, z) ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)) : null;
                    trouve = pos != null && (passe == 1 || sec(level, pos)) ? pos : null;
                }
            }
            InterregneMod.LOGGER.warn("[war] aucun bon départ devant {} ({} cases lues) : le moins mauvais est {}", defenseure.getName(), lues,
              trouve == null ? "introuvable, rien n'est chargé" : trouve.toShortString());
        }

        /** The banner's 3x3 footprint on dry ground, one block of slope at most, outside every town, the closest to this place. */
        @Nullable
        private BlockPos plat(final int cx, final int cz)
        {
            for (int r = 0; r <= LARGE; r += 2)
            {
                for (int dx = -r; dx <= r; dx += 2)
                {
                    for (int dz = -r; dz <= r; dz += 2)
                    {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r)
                        {
                            continue;
                        }
                        lues += 3;
                        final BlockPos pos = plante(cx + dx, cz + dz);
                        if (pos != null && (mortes.contains(cle(pos)) || abandonnees.contains(cle(pos))))
                        {
                            retenir(pos);
                        }
                        else if (pos != null)
                        {
                            return pos;
                        }
                    }
                }
            }
            return null;
        }

        @Nullable
        private BlockPos plante(final int x, final int z)
        {
            int bas = Integer.MAX_VALUE;
            int haut = Integer.MIN_VALUE;
            boolean seche = true;
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    if (!charge(level, x + dx, z + dz))
                    {
                        return null;
                    }
                    final int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz);
                    final BlockPos sol = new BlockPos(x + dx, h - 1, z + dz);
                    seche &= sec(level, sol.above()) && level.getBlockState(sol).isFaceSturdy(level, sol, Direction.UP);
                    bas = Math.min(bas, h);
                    haut = Math.max(haut, h);
                }
            }
            final BlockPos pos = new BlockPos(x, haut, z);
            if (!seche || IColonyManager.getInstance().getColonyByPosFromWorld(level, pos) != null)
            {
                return null;
            }
            if (haut - bas > 1)
            {
                penteSeche = penteSeche == null ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos) : penteSeche;
                return null;
            }
            return pos;
        }

        @Nullable
        Depart depart(final int legionnaires, final int archeres)
        {
            return trouve == null ? null
                     : ranger(level, trouve, vise == null ? ville : vise, legionnaires, archeres, rivale ? "rivale" : parRoute ? "oui" : "non");
        }
    }

    /**
     * Draws the troops up around the banner, facing the town: rows two blocks apart, the first four blocks ahead (more for a
     * large band), only where one can walk to from the banner. A band too big for the ground shares places.
     */
    private static Depart ranger(final ServerLevel level, final BlockPos etendard, final BlockPos vers, final int legionnaires, final int archeres, final String route)
    {
        final int dx = vers.getX() - etendard.getX();
        final int dz = vers.getZ() - etendard.getZ();
        final Direction face = dx == 0 && dz == 0 ? Direction.NORTH : Direction.getNearest(Math.abs(dx) >= Math.abs(dz) ? dx : 0, 0, Math.abs(dx) >= Math.abs(dz) ? 0 : dz);
        final Direction cote = face.getClockWise();
        final int total = legionnaires + archeres;

        final List<BlockPos> libres = new ArrayList<>();
        final Set<Long> vues = new HashSet<>();
        final Deque<BlockPos> file = new ArrayDeque<>();
        file.add(etendard);
        vues.add(cle(etendard));
        while (!file.isEmpty())
        {
            final BlockPos ici = file.poll();
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final BlockPos la = pas(level, ici, d);
                if (la != null && la.distSqr(etendard) <= PRES * PRES && vues.add(cle(la)))
                {
                    file.add(la);
                    libres.add(la);
                }
            }
        }
        if (libres.isEmpty())
        {
            libres.add(etendard);
        }

        final int colonnes = total <= 20 ? 5 : total <= 42 ? 7 : 9;
        final int devant = total <= 42 ? 4 : 6;
        final List<BlockPos> rangs = new ArrayList<>();
        final Set<BlockPos> pris = new HashSet<>();
        for (int place = 0; rangs.size() < total; place++)
        {
            final int rang = devant - place / colonnes * 2;
            final int k = place % colonnes;
            final int ecart = (k + 1) / 2 * 2 * (k % 2 == 0 ? -1 : 1);
            if (rang == 0 && ecart == 0)
            {
                continue;
            }
            final BlockPos ideal = etendard.relative(face, rang).relative(cote, ecart);
            if (pris.size() >= libres.size())
            {
                pris.clear();
            }
            // Same height first: the parapet of a bridge is a place too
            final BlockPos pose = libres.stream().filter(p -> !pris.contains(p)).min(Comparator.comparingDouble(p ->
              Math.pow(p.getX() - ideal.getX(), 2) + Math.pow(p.getZ() - ideal.getZ(), 2) + 4 * Math.pow(p.getY() - etendard.getY(), 2))).orElse(etendard);
            pris.add(pose);
            rangs.add(pose);
        }
        return new Depart(etendard, List.copyOf(rangs), face, route);
    }

    private static boolean charge(final ServerLevel level, final int x, final int z)
    {
        return level.hasChunk(x >> 4, z >> 4);
    }

    private static long cle(final BlockPos pos)
    {
        return ChunkPos.asLong(pos.getX(), pos.getZ());
    }

    /** One step on foot: up one block, down three, never into water or lava nor over a fence; null when it cannot be made. */
    @Nullable
    private static BlockPos pas(final ServerLevel level, final BlockPos de, final Direction cote)
    {
        final int x = de.getX() + cote.getStepX();
        final int z = de.getZ() + cote.getStepZ();
        if (!charge(level, x, z))
        {
            return null;
        }
        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y > de.getY() + 1 || y < de.getY() - 3)
        {
            return null;
        }
        final BlockPos la = new BlockPos(x, y, z);
        return sec(level, la) ? la : null;
    }

    private static boolean sec(final ServerLevel level, final BlockPos pieds)
    {
        final BlockState sol = level.getBlockState(pieds.below());
        return sol.getFluidState().isEmpty() && level.getFluidState(pieds).isEmpty()
                 && !sol.is(BlockTags.FENCES) && !sol.is(BlockTags.WALLS) && !sol.is(BlockTags.FENCE_GATES);
    }
}
