package fr.kodistan.interregne.walls;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * « Entourer ma ville » : the rectangle a beginner means, worked out for him. It goes round the room of every building
 * (each box at its highest level), is brought back inside the town's limit, and leaves outside any building it cannot
 * go round (too close to the limit, or out of the reach of a rectangle: see {@link #colleALaLimite}). Then it is pushed out as far as the limit lets it, a small setback kept: tight
 * round the buildings of the day, it left no room inside for the next ones (naif-2, 183: the trade post built outside
 * the walls). Free of any Minecraft class, so it is tested alone.
 */
public final class WallEnclos
{
    /** A building's room on the ground, both ends included. */
    public record Boite(int minX, int minZ, int maxX, int maxZ)
    {
    }

    /**
     * The proposal: towers at (x0, z0), (x1, z0), (x1, z1), (x0, z1), and the buildings left outside, by their index.
     */
    public record Enclos(int x0, int z0, int x1, int z1, List<Integer> dehors)
    {
        public List<WallTrace.Point> coins()
        {
            return List.of(new WallTrace.Point(x0, z0), new WallTrace.Point(x1, z0), new WallTrace.Point(x1, z1), new WallTrace.Point(x0, z1));
        }
    }

    /** The least a side may measure: room for a gate between two towers. */
    static final int COTE_MIN = 24;

    private WallEnclos()
    {
    }

    /**
     * @param boites  the buildings' rooms
     * @param coeur   index of the town hall, which the rectangle always holds
     * @param tour    whether a tower fits centred on this cell (inside the town, with its room)
     * @param mur     whether the wall may run on this cell (inside the town, its width counted)
     * @param marge   blocks kept between a building's room and the wall's axis around it
     * @param ecart   a room this close to the wall's axis is crossed by the wall
     * @param retrait blocks kept between the wall's axis and the furthest it could stand; negative: the tight rectangle
     * @return null when no rectangle holds the town hall inside the limit
     */
    @Nullable
    public static Enclos proposer(final List<Boite> boites, final int coeur, final BiPredicate<Integer, Integer> tour,
      final BiPredicate<Integer, Integer> mur, final int marge, final int ecart, final int retrait)
    {
        final Enclos serre = meilleurSerre(boites, coeur, tour, mur, marge, ecart);
        if (serre == null || retrait < 0)
        {
            return serre;
        }
        // Each side in turn goes out one block while the rectangle, pushed out by the setback, still stands inside the
        // limit and crosses nobody's room: a building left outside stops the side that faces it
        final int[] r = {serre.x0(), serre.z0(), serre.x1(), serre.z1()};
        boolean moved = true;
        for (int pass = 0; pass < 4096 && moved; pass++)
        {
            moved = false;
            for (int side = 0; side < 4; side++)
            {
                final int step = side < 2 ? -1 : 1;
                r[side] += step;
                final int[] large = {r[0] - retrait, r[1] - retrait, r[2] + retrait, r[3] + retrait};
                boolean ok = debout(r, tour, mur) && debout(large, tour, mur);
                for (int i = 0; i < boites.size() && ok; i++)
                {
                    ok = dedans(boites.get(i), r, ecart) || dehors(boites.get(i), r, ecart);
                }
                if (ok)
                {
                    moved = true;
                }
                else
                {
                    r[side] -= step;
                }
            }
        }
        return new Enclos(r[0], r[1], r[2], r[3], serre.dehors());
    }

    /**
     * The widest rectangle that can be built: the wide one when {@code batissable} takes it; else its sides come back
     * towards the tight one, by quarters; else the tight one, as before. A wide rectangle meets more of the relief than a
     * tight one (a ravine under the wall greyed « Bâtir » on the first try), and the beginner must not be left with a
     * wall to mend.
     *
     * @param batissable whether the wall of this rectangle can stand (the planner's own checks)
     */
    @Nullable
    public static Enclos proposer(final List<Boite> boites, final int coeur, final BiPredicate<Integer, Integer> tour,
      final BiPredicate<Integer, Integer> mur, final int marge, final int ecart, final int retrait, final java.util.function.Predicate<Enclos> batissable)
    {
        final Enclos large = proposer(boites, coeur, tour, mur, marge, ecart, retrait);
        if (large == null || retrait < 0 || batissable.test(large))
        {
            return large;
        }
        final Enclos serre = proposer(boites, coeur, tour, mur, marge, ecart, -1);
        if (serre == null)
        {
            return large;
        }
        for (int quart = 3; quart >= 1; quart--)
        {
            final Enclos entre = new Enclos(serre.x0() + (large.x0() - serre.x0()) * quart / 4, serre.z0() + (large.z0() - serre.z0()) * quart / 4,
              serre.x1() + (large.x1() - serre.x1()) * quart / 4, serre.z1() + (large.z1() - serre.z1()) * quart / 4, serre.dehors());
            if (batissable.test(entre))
            {
                return entre;
            }
        }
        return serre;
    }

    /**
     * Why there is no rectangle at all: the town hall's index when it cannot be walled in even alone, else the index of the
     * building that leaves no way for the wall round the town hall; -1 when no single building does.
     */
    public static int coupable(final List<Boite> boites, final int coeur, final BiPredicate<Integer, Integer> tour,
      final BiPredicate<Integer, Integer> mur, final int marge, final int ecart)
    {
        if (coeur < 0 || coeur >= boites.size())
        {
            return -1;
        }
        final Boite hall = boites.get(coeur);
        if (meilleurSerre(List.of(hall), 0, tour, mur, marge, ecart) == null)
        {
            return coeur;
        }
        for (int i = 0; i < boites.size(); i++)
        {
            if (i != coeur && meilleurSerre(List.of(hall, boites.get(i)), 0, tour, mur, marge, ecart) == null)
            {
                return i;
            }
        }
        return -1;
    }

    /**
     * Whether the town's limit alone keeps this room out of any wall: none can run right round it. False for a room that only
     * a rectangle cannot hold together with the others.
     *
     * @param mur whether the wall may run on this cell, as for {@link #proposer}
     */
    public static boolean colleALaLimite(final Boite boite, final BiPredicate<Integer, Integer> mur, final int ecart)
    {
        final int[] r = {bord(boite, 0, ecart), bord(boite, 1, ecart), bord(boite, 2, ecart), bord(boite, 3, ecart)};
        return !(libre(r[0], true, r[1], r[3], mur) && libre(r[2], true, r[1], r[3], mur) && libre(r[1], false, r[0], r[2], mur) && libre(r[3], false, r[0], r[2], mur));
    }

    /**
     * The tight rectangle; when bringing the sides in left somebody out or found nothing (one building left out crosses the
     * next, down to the town hall), every rectangle drawn round some of the buildings is tried, the one holding the most wins.
     */
    @Nullable
    private static Enclos meilleurSerre(final List<Boite> boites, final int coeur, final BiPredicate<Integer, Integer> tour,
      final BiPredicate<Integer, Integer> mur, final int marge, final int ecart)
    {
        final Enclos premier = serre(boites, coeur, tour, mur, marge, ecart);
        if (premier != null && premier.dehors().isEmpty() || coeur < 0 || coeur >= boites.size())
        {
            return premier;
        }
        final Boite hall = boites.get(coeur);
        final int[][] places = new int[4][];
        for (int side = 0; side < 4; side++)
        {
            final int s = side;
            final int fond = bord(hall, side, ecart);
            final java.util.stream.IntStream bords = boites.stream().mapToInt(b -> bord(b, s, ecart)).filter(v -> s < 2 ? v <= fond : v >= fond).distinct().sorted();
            final int[] tries = bords.toArray();
            // The innermost ones, the town hall's own included: past the sixteenth, the town is large enough for the first way
            places[side] = tries.length <= PLACES_MAX ? tries
                             : side < 2 ? java.util.Arrays.copyOfRange(tries, tries.length - PLACES_MAX, tries.length) : java.util.Arrays.copyOf(tries, PLACES_MAX);
        }
        Enclos mieux = premier;
        int tenus = premier == null ? 0 : boites.size() - premier.dehors().size();
        final int[] r = new int[4];
        for (final int x0 : places[0])
        {
            for (final int z0 : places[1])
            {
                for (final int x1 : places[2])
                {
                    for (final int z1 : places[3])
                    {
                        r[0] = x0;
                        r[1] = z0;
                        r[2] = x1;
                        r[3] = z1;
                        final List<Integer> out = horsMurs(boites, r, ecart);
                        if (out != null && boites.size() - out.size() > tenus && x1 - x0 >= COTE_MIN && z1 - z0 >= COTE_MIN && debout(r, tour, mur))
                        {
                            mieux = new Enclos(x0, z0, x1, z1, out);
                            tenus = boites.size() - out.size();
                        }
                    }
                }
            }
        }
        return mieux;
    }

    /** Places tried for one side of the rectangle. */
    private static final int PLACES_MAX = 16;

    /** Where a side stands to pass just round this room. */
    private static int bord(final Boite b, final int side, final int ecart)
    {
        return switch (side)
        {
            case 0 -> b.minX() - ecart - 1;
            case 1 -> b.minZ() - ecart - 1;
            case 2 -> b.maxX() + ecart + 1;
            default -> b.maxZ() + ecart + 1;
        };
    }

    /** The rooms left outside, or null when the wall crosses one. */
    @Nullable
    private static List<Integer> horsMurs(final List<Boite> boites, final int[] r, final int ecart)
    {
        final List<Integer> out = new ArrayList<>();
        for (int i = 0; i < boites.size(); i++)
        {
            if (dedans(boites.get(i), r, ecart))
            {
                continue;
            }
            if (!dehors(boites.get(i), r, ecart))
            {
                return null;
            }
            out.add(i);
        }
        return out;
    }

    private static boolean debout(final int[] r, final BiPredicate<Integer, Integer> tour, final BiPredicate<Integer, Integer> mur)
    {
        for (int side = 0; side < 4; side++)
        {
            if (!tient(r, side, tour, mur))
            {
                return false;
            }
        }
        return true;
    }

    /** The tight rectangle: round the buildings' rooms, brought back inside the limit. */
    @Nullable
    private static Enclos serre(final List<Boite> boites, final int coeur, final BiPredicate<Integer, Integer> tour,
      final BiPredicate<Integer, Integer> mur, final int marge, final int ecart)
    {
        if (coeur < 0 || coeur >= boites.size())
        {
            return null;
        }
        final Boite hall = boites.get(coeur);
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (final Boite b : boites)
        {
            x0 = Math.min(x0, b.minX() - marge);
            z0 = Math.min(z0, b.minZ() - marge);
            x1 = Math.max(x1, b.maxX() + marge);
            z1 = Math.max(z1, b.maxZ() + marge);
        }
        final int[] r = {x0, z0, x1, z1};
        // The innermost each side may come: just round the town hall
        final int[] fond = {hall.minX() - ecart - 1, hall.minZ() - ecart - 1, hall.maxX() + ecart + 1, hall.maxZ() + ecart + 1};
        for (int tourDeBoucle = 0; tourDeBoucle < 64; tourDeBoucle++)
        {
            if (!rentrer(r, fond, tour, mur))
            {
                return null;
            }
            // A room the wall would now cross is left outside: the side comes in past it
            boolean moved = false;
            for (int i = 0; i < boites.size() && !moved; i++)
            {
                final Boite b = boites.get(i);
                if (dedans(b, r, ecart) || dehors(b, r, ecart))
                {
                    continue;
                }
                if (i == coeur)
                {
                    return null;
                }
                // The cheapest of the sides it sits on: the one that comes in the least
                int best = -1;
                int bestCost = Integer.MAX_VALUE;
                final int[] target = {b.maxX() + ecart + 1, b.maxZ() + ecart + 1, b.minX() - ecart - 1, b.minZ() - ecart - 1};
                for (int side = 0; side < 4; side++)
                {
                    final boolean low = side < 2;
                    final int cost = low ? target[side] - r[side] : r[side] - target[side];
                    final boolean keepsHall = low ? target[side] <= fond[side] : target[side] >= fond[side];
                    if (cost > 0 && keepsHall && cost < bestCost)
                    {
                        best = side;
                        bestCost = cost;
                    }
                }
                if (best < 0)
                {
                    return null;
                }
                r[best] = target[best];
                moved = true;
            }
            if (!moved)
            {
                if (r[2] - r[0] < COTE_MIN || r[3] - r[1] < COTE_MIN)
                {
                    return null;
                }
                final List<Integer> out = new ArrayList<>();
                for (int i = 0; i < boites.size(); i++)
                {
                    if (!dedans(boites.get(i), r, ecart))
                    {
                        out.add(i);
                    }
                }
                return new Enclos(r[0], r[1], r[2], r[3], out);
            }
        }
        return null;
    }

    /**
     * Brings the sides in, one block at a time, until the four of them stand inside the town. False when one would have
     * to cross the town hall.
     */
    private static boolean rentrer(final int[] r, final int[] fond, final BiPredicate<Integer, Integer> tour, final BiPredicate<Integer, Integer> mur)
    {
        // First each side on its own, judged on the stretch it must cover whatever the others do (in front of the town
        // hall): a side past the limit comes in alone, without dragging its two neighbours in with it
        for (int side = 0; side < 4; side++)
        {
            final boolean vertical = side == 0 || side == 2;
            final boolean low = side < 2;
            while (!libre(r[side], vertical, vertical ? fond[1] : fond[0], vertical ? fond[3] : fond[2], mur))
            {
                if (low ? r[side] >= fond[side] : r[side] <= fond[side])
                {
                    return false;
                }
                r[side] += low ? 1 : -1;
            }
        }
        // Then the corners: what still stands out (a round limit) brings its sides in together
        for (int pass = 0; pass < 2000; pass++)
        {
            boolean moved = false;
            for (int side = 0; side < 4; side++)
            {
                if (tient(r, side, tour, mur))
                {
                    continue;
                }
                final boolean low = side < 2;
                if (low ? r[side] >= fond[side] : r[side] <= fond[side])
                {
                    return false;
                }
                r[side] += low ? 1 : -1;
                moved = true;
            }
            if (!moved)
            {
                return true;
            }
        }
        return false;
    }

    /** Sides: 0 west (x0), 1 north (z0), 2 east (x1), 3 south (z1). */
    private static boolean tient(final int[] r, final int side, final BiPredicate<Integer, Integer> tour, final BiPredicate<Integer, Integer> mur)
    {
        final boolean vertical = side == 0 || side == 2;
        final int fixed = r[side];
        final int from = vertical ? r[1] : r[0];
        final int to = vertical ? r[3] : r[2];
        if (!(vertical ? tour.test(fixed, from) && tour.test(fixed, to) : tour.test(from, fixed) && tour.test(to, fixed)))
        {
            return false;
        }
        return libre(fixed, vertical, from, to, mur);
    }

    private static boolean libre(final int fixed, final boolean vertical, final int from, final int to, final BiPredicate<Integer, Integer> mur)
    {
        for (int k = from; k <= to; k++)
        {
            if (!(vertical ? mur.test(fixed, k) : mur.test(k, fixed)))
            {
                return false;
            }
        }
        return true;
    }

    private static boolean dedans(final Boite b, final int[] r, final int ecart)
    {
        return b.minX() - ecart > r[0] && b.maxX() + ecart < r[2] && b.minZ() - ecart > r[1] && b.maxZ() + ecart < r[3];
    }

    private static boolean dehors(final Boite b, final int[] r, final int ecart)
    {
        return b.maxX() + ecart < r[0] || b.minX() - ecart > r[2] || b.maxZ() + ecart < r[1] || b.minZ() - ecart > r[3];
    }
}
