package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.palais.PalaisBuild.Tour;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

/**
 * What the palace holds: the rooms (carved out of the solid masses, then dressed), their doors, the stairs that join them.
 * {@link #rooms} makes the volumes and the circulation; {@link #furnish} fills them (throne hall, treasury, council room
 * and the smaller rooms, each in its own class).
 * <p>
 * Levels: the ground floor is {@code fl}, the gallery and the wings' first floor {@code f1} (ten above), the council room
 * {@code f2} (eight above that) under the keep's top {@code f3}.
 */
final class Salles
{
    /** How a room is dressed: its walls, the wainscot at their foot, its floor (a checker of two) and its ceiling. */
    record Style(Mat wall, Mat wain, Mat floor, Mat floorAlt, Mat ceil)
    {
    }

    static final Mat BLACK = Mat.of(Blocks.POLISHED_BLACKSTONE);
    static final Mat SLATE = Mat.of(Blocks.DEEPSLATE_TILES);

    static final Style HALL    = new Style(Pen.PLASTER, Pen.PLANKS, Pen.QUARTZ, BLACK, Pen.PLANKS);
    static final Style SALON   = new Style(Pen.PLASTER, Pen.PLANKS, Pen.SPRUCE, Pen.PLANKS, Pen.PLANKS);
    static final Style VAULT   = new Style(Pen.STONE, SLATE, BLACK, SLATE, SLATE);
    static final Style STONY   = new Style(Pen.STONE, Pen.STONE, Pen.STONE, Pen.OLD, Pen.PLANKS);
    static final Style COUNCIL = new Style(Pen.PLASTER, Pen.PLANKS, Pen.PLANKS, Pen.SPRUCE, Pen.PLANKS);

    private Salles()
    {
    }

    // ───────────────────────────────────────────────── volumes and circulation

    static void rooms(final PalaisBuild b)
    {
        final int a = b.fl + 1;
        final int top = b.f1 - 1;
        // Ground floor: treasury, banquet hall, two salons, the corner rooms
        room(b, 2, 25, 21, 44, a, top, VAULT);
        room(b, 78, 25, 97, 44, a, top, SALON);
        room(b, 24, 14, 33, 33, a, top, SALON);
        room(b, 66, 14, 75, 33, a, top, SALON);
        room(b, 12, 14, 21, 22, a, top, STONY);
        room(b, 78, 14, 87, 22, a, top, SALON);
        room(b, 12, 48, 21, 55, a, top, STONY);
        room(b, 78, 48, 87, 55, a, top, SALON);
        // First floor of the wings: library on the west, guest chambers on the east
        room(b, 2, 25, 21, 44, b.f1 + 1, b.f2 - 1, SALON);
        room(b, 78, 25, 97, 44, b.f1 + 1, b.f2 - 1, SALON);
        // The throne hall rises through two storeys; the council room sits above it
        room(b, 36, 4, 63, 37, a, b.f2 - 1, HALL);
        room(b, 36, 4, 63, 37, b.f2 + 1, b.f3 - 1, COUNCIL);
        for (final Tour t : b.towers)
        {
            if (t.r() == 5)
            {
                cornerTower(b, t);
            }
            else if (t.cz() == 53)
            {
                // Gate tower: a guard chamber at the level of the wall walk
                b.p.air(t.cx() - 1, b.f1 + 1, t.cz() - 1, t.cx() + 1, t.top() - 1, t.cz() + 1);
                for (int y = b.f1 + 1; y < t.top(); y++)
                {
                    wallsAround(b, t.cx() - 1, t.cz() - 1, t.cx() + 1, t.cz() + 1, y, STONY);
                }
                b.p.chandelier(t.cx(), t.top(), t.cz(), 2);
            }
            else
            {
                turret(b, t);
            }
        }
        doors(b);
        stairs(b);
    }

    /** Carves a room and dresses its floor, ceiling and the walls around it. */
    static void room(final PalaisBuild b, final int x0, final int z0, final int x1, final int z1, final int y0, final int y1, final Style s)
    {
        b.p.air(x0, y0, z0, x1, y1, z1);
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                b.c.set(x, y0 - 1, z, ((x + z) & 1) == 0 ? s.floor().get() : s.floorAlt().get());
                if (!b.c.get(x, y1 + 1, z).isAir())
                {
                    b.c.set(x, y1 + 1, z, s.ceil().get());
                }
            }
        }
        for (int y = y0; y <= y1; y++)
        {
            wallsAround(b, x0, z0, x1, z1, y, s);
        }
    }

    private static void wallsAround(final PalaisBuild b, final int x0, final int z0, final int x1, final int z1, final int y, final Style s)
    {
        for (int x = x0 - 1; x <= x1 + 1; x++)
        {
            for (int z = z0 - 1; z <= z1 + 1; z++)
            {
                final boolean sideX = x == x0 - 1 || x == x1 + 1;
                final boolean sideZ = z == z0 - 1 || z == z1 + 1;
                if (sideX == sideZ || b.c.get(x, y, z).isAir())
                {
                    continue;
                }
                final int low = y - b.fl;
                b.c.set(x, y, z, low >= 1 && low <= 2 && s.wain() != s.wall() ? s.wain().get() : s.wall().get());
            }
        }
    }

    /** An opening through a wall: air, a stone lintel on top. */
    static void opening(final PalaisBuild b, final int x0, final int z0, final int x1, final int z1, final int y0, final int h)
    {
        b.p.air(x0, y0, z0, x1, y0 + h - 1, z1);
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                if (!b.c.get(x, y0 + h, z).isAir())
                {
                    b.c.set(x, y0 + h, z, Pen.TRIM.get());
                }
            }
        }
    }

    private static void doors(final PalaisBuild b)
    {
        final int a = b.fl + 1;
        for (final boolean east : new boolean[] {false, true})
        {
            final int wing0 = east ? 76 : 22;
            final int wing1 = east ? 77 : 23;
            final int keep0 = east ? 64 : 34;
            final int keep1 = east ? 65 : 35;
            // Salon ↔ the wing's big room, ↔ the corner room, ↔ the hall and ↔ the court
            opening(b, wing0, 29, wing1, 30, a, 4);
            opening(b, wing0, 17, wing1, 18, a, 4);
            opening(b, keep0, 20, keep1, 21, a, 4);
            opening(b, east ? 70 : 28, 34, east ? 71 : 29, 35, a, 4);
            // The armoury / chamber at the south opens on the court; the tower stairs open off the corner rooms
            opening(b, wing0, 51, wing1, 52, a, 4);
            opening(b, east ? 88 : 8, 17, east ? 91 : 11, 17, a, 4);
            opening(b, east ? 88 : 8, 53, east ? 91 : 11, 53, a, 4);
            // First floor: from the annex's terrace into the wing and the hall's gallery
            opening(b, wing0, 28, wing1, 29, b.f1 + 1, 4);
            opening(b, keep0, 20, keep1, 21, b.f1 + 1, 4);
        }
        // The treasury's door is iron, on the vault side of the wall
        for (final int z : new int[] {29, 30})
        {
            Brush.door(b.c, 22, a, z, Direction.EAST, Mat.of(Blocks.IRON_DOOR), z == 30);
        }
        // Turrets: the entry on the ground floor, the exits to the gallery (back ones) and to the council room
        for (final Tour t : b.towers)
        {
            if (t.r() == 3 && t.cz() != 53)
            {
                final int sx = t.cx() < 50 ? 1 : -1;
                final int sz = t.cz() < 20 ? 1 : -1;
                final int x0 = sx > 0 ? 34 : 64;
                final int x1 = sx > 0 ? 35 : 65;
                opening(b, x0, t.cz(), x1, t.cz(), a, 3);
                opening(b, x0, t.cz() + sz, x1, t.cz() + sz, b.f2 + 1, 3);
                if (sz > 0)
                {
                    opening(b, x0, t.cz() + sz, x1, t.cz() + sz, b.f1 + 1, 3);
                }
            }
        }
        // Gate towers: a door from the wall walk
        opening(b, 28, 55, 28, 56, b.f1 + 1, 3);
        opening(b, 71, 55, 71, 56, b.f1 + 1, 3);
    }

    private static void stairs(final PalaisBuild b)
    {
        // Salons: two-wide flights up to the terrace
        for (final int x : new int[] {25, 26, 73, 74})
        {
            Brush.flight(b.c, x, 32, b.fl, b.f1, Direction.NORTH, Pen.QUARTZ_S);
        }
        // Throne hall: a flight up to each gallery
        for (final int x : new int[] {36, 37, 62, 63})
        {
            Brush.flight(b.c, x, 37, b.fl, b.f1, Direction.NORTH, Pen.QUARTZ_S);
        }
        // The galleries: a floor along each side wall, a balustrade on the hall side
        for (final int x0 : new int[] {36, 60})
        {
            for (int x = x0; x <= x0 + 3; x++)
            {
                for (int z = 4; z <= 27; z++)
                {
                    b.c.set(x, b.f1, z, ((x + z) & 1) == 0 ? Pen.PLANKS.get() : Pen.SPRUCE.get());
                }
            }
        }
        b.p.rails(39, 4, 39, 27, b.f1 + 1);
        b.p.rails(60, 4, 60, 27, b.f1 + 1);
        b.p.rails(36, 28, 37, 28, b.f1 + 1);
        b.p.rails(62, 28, 63, 28, b.f1 + 1);
        b.p.rails(38, 28, 39, 28, b.f1 + 1);
        b.p.rails(60, 28, 61, 28, b.f1 + 1);
        for (final int x : new int[] {39, 60})
        {
            b.p.lamp(x, b.f1 + 2, 4);
            b.p.lamp(x, b.f1 + 2, 27);
        }
    }

    // ───────────────────────────────────────────────── towers

    /** A spiral shaft up to a round chamber under the cone, floored round the stair at the council level. */
    private static void cornerTower(final PalaisBuild b, final Tour t)
    {
        final int sx = t.cx() < 50 ? 1 : -1;
        b.p.air(t.cx() - 1, b.fl + 1, t.cz() - 1, t.cx() + 1, b.f2 + 1, t.cz() + 1);
        for (int x = t.cx() - t.r(); x <= t.cx() + t.r(); x++)
        {
            for (int z = t.cz() - t.r(); z <= t.cz() + t.r(); z++)
            {
                if (Pen.disc(t.cx(), t.cz(), t.r() - 1.9, x, z))
                {
                    b.p.air(x, b.f2 + 1, z, x, t.top() - 1, z);
                    b.c.set(x, b.f2, z, Pen.PLANKS.get());
                }
            }
        }
        spiral(b, t.cx(), t.cz(), sx, 1, b.fl + 1, b.f2);
        b.c.set(t.cx(), b.f2, t.cz(), Pen.PLANKS.get());
        b.p.chandelier(t.cx(), t.top(), t.cz(), 3);
        for (int x = t.cx() - 1; x <= t.cx() + 1; x++)
        {
            for (int z = t.cz() - 1; z <= t.cz() + 1; z++)
            {
                if (b.c.get(x, b.f2, z).isAir() && (x != t.cx() || z != t.cz()))
                {
                    b.c.set(x, b.f2, z, Pen.PLANKS.get());
                }
            }
        }
    }

    private static void turret(final PalaisBuild b, final Tour t)
    {
        b.p.air(t.cx() - 1, b.fl + 1, t.cz() - 1, t.cx() + 1, t.top() - 1, t.cz() + 1);
        final int sx = t.cx() < 50 ? 1 : -1;
        final int sz = t.cz() < 20 ? 1 : -1;
        spiral(b, t.cx(), t.cz(), sx, sz, b.fl + 1, b.f2);
        b.p.chandelier(t.cx(), t.top(), t.cz(), 2);
    }

    /**
     * Stairs winding one block per cell round the 3 × 3 of (cx, cz): the first on the cell towards the hall (sx), the second
     * one row on (sz), so the exits at the floors line up with the doors. Each step climbs towards the next cell and rests
     * against the shaft's wall.
     */
    static void spiral(final PalaisBuild b, final int cx, final int cz, final int sx, final int sz, final int yFrom, final int yTo)
    {
        final int[][] ring = {{sx, 0}, {sx, sz}, {0, sz}, {-sx, sz}, {-sx, 0}, {-sx, -sz}, {0, -sz}, {sx, -sz}};
        for (int y = yFrom; y <= yTo; y++)
        {
            b.c.set(cx, y, cz, Pen.STONE.get());
        }
        for (int i = 0; i + yFrom <= yTo; i++)
        {
            final int[] cell = ring[i % 8];
            final int[] next = ring[(i + 1) % 8];
            final Direction climb = Direction.fromDelta(next[0] - cell[0], 0, next[1] - cell[1]);
            final int x = cx + cell[0];
            final int z = cz + cell[1];
            b.c.set(x, yFrom + i, z, Pen.QUARTZ_S.stairs(climb, false));
        }
    }

    // ───────────────────────────────────────────────── furniture

    static void furnish(final PalaisBuild b)
    {
        Hall.build(b);
        Tresor.build(b);
        Conseil.build(b);
        Pieces.build(b);
    }
}
