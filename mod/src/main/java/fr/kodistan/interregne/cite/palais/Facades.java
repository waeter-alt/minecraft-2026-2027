package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.palais.PalaisBuild.Box;
import fr.kodistan.interregne.cite.palais.PalaisBuild.Tour;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The outside of the palace: wall skin, roofs, round towers, windows and the decoration that crowns it all.
 */
final class Facades
{
    /** Pilasters stand every nine blocks, counted from the plot's origin so the façade stays symmetrical. */
    static final int BAY = 9;

    private Facades()
    {
    }

    @Nullable
    static Direction exposed(final PalaisBuild b, final int x, final int y, final int z)
    {
        for (final Direction d : PalaisBuild.FACES)
        {
            if (b.c.get(x + d.getStepX(), y, z + d.getStepZ()).isAir())
            {
                return d;
            }
        }
        return null;
    }

    // ───────────────────────────────────────────────── skin

    static void skin(final PalaisBuild b)
    {
        for (final Box m : b.boxes)
        {
            for (int x = m.x0(); x <= m.x1(); x++)
            {
                for (int z = m.z0(); z <= m.z1(); z++)
                {
                    if (x != m.x0() && x != m.x1() && z != m.z0() && z != m.z1())
                    {
                        continue;
                    }
                    for (int y = b.g; y <= m.top(); y++)
                    {
                        final Direction out = exposed(b, x, y, z);
                        if (out == null)
                        {
                            continue;
                        }
                        b.c.set(x, y, z, wall(b, m, x, y, z, out));
                        pilasterOut(b, m, x, y, z, out);
                    }
                }
            }
            if (m == b.annexW || m == b.annexE || m == b.gate)
            {
                deck(b, m);
            }
        }
    }

    private static boolean pilaster(final Box m, final int x, final int z, final Direction out)
    {
        final boolean alongX = out.getAxis() == Direction.Axis.Z;
        final int along = alongX ? x : z;
        final int a0 = alongX ? m.x0() : m.z0();
        final int a1 = alongX ? m.x1() : m.z1();
        return Math.floorMod(along, Facades.BAY) == 0 && along > a0 && along < a1;
    }

    static BlockState wall(final PalaisBuild b, final Box m, final int x, final int y, final int z, final Direction out)
    {
        if (y < m.plinth())
        {
            return Brush.noise(b.seed, x, y, z) < 0.3 ? Pen.OLD.get() : Pen.STONE.get();
        }
        if (y == m.plinth() || y == m.top() || y == b.f1 || y == b.f2 || (m == b.gate && y == b.g + 7))
        {
            return Pen.TRIM.get();
        }
        final boolean corner = (x == m.x0() || x == m.x1()) && (z == m.z0() || z == m.z1());
        if (corner)
        {
            return (y - m.plinth()) % 2 == 0 ? Pen.TRIM.get() : y < b.f1 ? Pen.STONE.get() : Pen.PLASTER.get();
        }
        if (pilaster(m, x, z, out))
        {
            return Pen.TRIM.get();
        }
        if (m == b.gate ? y < b.g + 7 : y < b.f1)
        {
            return Brush.noise(b.seed, x, y, z) < 0.12 ? Pen.OLD.get() : Pen.STONE.get();
        }
        return Pen.PLASTER.get();
    }

    /** The pilaster steps out of the wall by one block, with a capital, wherever there is room. */
    private static void pilasterOut(final PalaisBuild b, final Box m, final int x, final int y, final int z, final Direction out)
    {
        if (y <= m.plinth() || y >= m.top() || !pilaster(m, x, z, out) || m == b.gate)
        {
            return;
        }
        final int ox = x + out.getStepX();
        final int oz = z + out.getStepZ();
        if (!b.inPlot(ox, oz) || !b.c.get(ox, y, oz).isAir())
        {
            return;
        }
        // A pier only where the wall below it is the same wall: not across a roof of the next building
        b.c.set(ox, y, oz, y == m.top() - 1 ? Pen.BRICK_S.stairs(out.getOpposite(), true) : Pen.TRIM.get());
        if (out == Direction.NORTH && (m == b.wingW || m == b.wingE))
        {
            buttress(b, m, x, y, z);
        }
    }

    /** Behind the palace nothing walks along the wings: the piers step out three deep, stepped like buttresses, so the back has relief from afar. */
    private static void buttress(final PalaisBuild b, final Box m, final int x, final int y, final int z)
    {
        for (int k = 2; k <= 3; k++)
        {
            final int limit = k == 2 ? m.top() - 7 : m.plinth() + 6;
            final int oz = z - k;
            if (y > limit || !b.inPlot(x, oz) || !b.c.get(x, y, oz).isAir())
            {
                continue;
            }
            b.c.set(x, y, oz, y == limit ? Pen.BRICK_S.stairs(Direction.NORTH, false) : Pen.TRIM.get());
        }
    }

    /** The flat top of an annex or of the gate wall: paved inside, the stone edge outside. */
    private static void deck(final PalaisBuild b, final Box m)
    {
        for (int x = m.x0() + 1; x < m.x1(); x++)
        {
            for (int z = m.z0() + 1; z < m.z1(); z++)
            {
                b.c.set(x, m.top(), z, Pen.PAVE_PLACE.get());
            }
        }
    }

    // ───────────────────────────────────────────────── roofs

    static void roofs(final PalaisBuild b)
    {
        Brush.roof(b.c, b.wingW.x0(), b.wingW.z0(), b.wingW.x1(), b.wingW.z1(), b.f2 + 1, RoofKind.PIGNON_Z, 0, 1, Palettes.TUILE_ROUGE, Pen.PLASTER);
        Brush.roof(b.c, b.wingE.x0(), b.wingE.z0(), b.wingE.x1(), b.wingE.z1(), b.f2 + 1, RoofKind.PIGNON_Z, 0, 1, Palettes.TUILE_ROUGE, Pen.PLASTER);
        final int top = Brush.roof(b.c, b.keep.x0(), b.keep.z0(), b.keep.x1(), b.keep.z1(), b.f3 + 1, RoofKind.CROUPE, 0, 1, Palettes.TUILE_ROUGE, null);
        bands(b, b.wingW, b.f2 + 1);
        bands(b, b.wingE, b.f2 + 1);
        bands(b, b.keep, b.f3 + 1);
        // The keep's ridge ends in gold finials and carries a weathervane
        final int mid = b.keep.x0() + (b.keep.x1() - b.keep.x0()) / 2;
        for (final int x : new int[] {mid, mid + 1})
        {
            b.c.set(x, top + 1, b.keep.z0() + 16, Pen.GOLD.get());
            b.c.set(x, top + 2, b.keep.z0() + 16, Pen.GIROUETTE.get());
        }
    }

    /** One course in five of slate among the red tiles, the way old château roofs are laid in bands. */
    private static void bands(final PalaisBuild b, final Box m, final int base)
    {
        final Block red = Palettes.TUILE_ROUGE.stairs().get().getBlock();
        for (int x = m.x0(); x <= m.x1(); x++)
        {
            for (int z = m.z0(); z <= m.z1(); z++)
            {
                for (int y = base + 4; y <= base + 20; y += 5)
                {
                    final BlockState s = b.c.get(x, y, z);
                    if (s.getBlock() == red)
                    {
                        b.c.set(x, y, z, Palettes.ARDOISE.stairs().get().getBlock().withPropertiesOf(s));
                    }
                }
            }
        }
    }

    /**
     * Dormers, chimneys and gable windows: the roofs' relief. A dormer is a small box on the slope, three wide and three
     * climbing, with a window in its front and a flat-topped gable roof; (fx, fz) is its front column, {@code up} the way the
     * slope climbs, {@code hf} the height of the roof there.
     */
    static void roofDetails(final PalaisBuild b)
    {
        final int base = b.f2 + 1;
        for (final int z : new int[] {27, 34, 41})
        {
            dormer(b, 3, z, Direction.EAST, base + 3);
            dormer(b, 20, z, Direction.WEST, base + 3);
            dormer(b, 79, z, Direction.EAST, base + 3);
            dormer(b, 96, z, Direction.WEST, base + 3);
        }
        final int kb = b.f3 + 1;
        for (final int x : new int[] {42, 57})
        {
            dormer(b, x, 36, Direction.NORTH, kb + 3);
            dormer(b, x, 5, Direction.SOUTH, kb + 3);
        }
        for (final int z : new int[] {14, 27})
        {
            dormer(b, 37, z, Direction.EAST, kb + 3);
            dormer(b, 62, z, Direction.WEST, kb + 3);
        }
        // Chimneys on the wings' ridges and on the keep's, smoking
        for (final int z : new int[] {25, 38, 50})
        {
            chimney(b, 11, z, base + 10);
            chimney(b, 88, z, base + 10);
        }
        chimney(b, 49, 21, b.f3 + 15);
        chimney(b, 50, 18, b.f3 + 15);
        // Gable windows: a small frame of glass in each wing's gable end, above the tower's shoulder
        for (final int x : new int[] {17, 80})
        {
            for (final int z : new int[] {12, 57})
            {
                for (int dx = 0; dx <= 1; dx++)
                {
                    for (int dy = 0; dy <= 2; dy++)
                    {
                        if (!b.c.get(x + dx, base + 2 + dy, z).isAir())
                        {
                            b.c.set(x + dx, base + 2 + dy, z, Palettes.VITRE.get());
                        }
                    }
                    b.c.setIfAir(x + dx, base + 5, z, Pen.TRIM.get());
                }
            }
        }
    }

    private static void chimney(final PalaisBuild b, final int x, final int z, final int y0)
    {
        for (int y = y0; y <= y0 + 5; y++)
        {
            b.c.set(x, y, z, Palettes.PIERRE_NOBLE.chimney().get());
        }
        b.c.set(x, y0 + 6, z, Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));
    }

    private static void dormer(final PalaisBuild b, final int fx, final int fz, final Direction up, final int hf)
    {
        final Direction lat = up.getClockWise();
        // The slope must be roof here: a stair at the front column and the three behind it
        for (int k = 0; k < 3; k++)
        {
            for (int l = -1; l <= 1; l++)
            {
                if (!(b.c.get(fx + up.getStepX() * k + lat.getStepX() * l, hf + k, fz + up.getStepZ() * k + lat.getStepZ() * l).getBlock()
                        instanceof net.minecraft.world.level.block.StairBlock))
                {
                    return;
                }
            }
        }
        for (int k = 0; k < 3; k++)
        {
            for (int l = -1; l <= 1; l++)
            {
                final int x = fx + up.getStepX() * k + lat.getStepX() * l;
                final int z = fz + up.getStepZ() * k + lat.getStepZ() * l;
                for (int y = hf + k + 1; y <= hf + 3; y++)
                {
                    final boolean front = k == 0;
                    final boolean glass = front && l == 0 && y >= hf + 1 + k && y <= hf + 2;
                    b.c.set(x, y, z, glass ? Palettes.VITRE.get() : front || Math.abs(l) == 1 ? (y == hf + 3 || (front && Math.abs(l) == 1) ? Pen.TRIM.get() : Pen.PLASTER.get())
                                       : Pen.PLASTER.get());
                }
                // The dormer's roof: stairs on the flanks, a full block on the ridge, one course higher than the walls
                if (l == 0)
                {
                    b.c.set(x, hf + 4, z, Palettes.TUILE_ROUGE.full().get());
                }
                else
                {
                    b.c.set(x, hf + 4, z, Palettes.TUILE_ROUGE.stairs().stairs(l < 0 ? lat : lat.getOpposite(), false));
                }
            }
        }
        // A sill and a small cap in front
        final int sx = fx - up.getStepX();
        final int sz = fz - up.getStepZ();
        b.c.setIfAir(sx, hf + 3, sz, Pen.TRIM.get());
    }

    // ───────────────────────────────────────────────── towers

    static void towers(final PalaisBuild b)
    {
        for (final Tour t : b.towers)
        {
            for (int x = t.cx() - t.r(); x <= t.cx() + t.r(); x++)
            {
                for (int z = t.cz() - t.r(); z <= t.cz() + t.r(); z++)
                {
                    if (Pen.disc(t.cx(), t.cz(), t.r(), x, z))
                    {
                        b.p.box(x, b.g, z, x, t.top(), z, Pen.STONE);
                    }
                }
            }
        }
        for (final Tour t : b.towers)
        {
            for (int x = t.cx() - t.r(); x <= t.cx() + t.r(); x++)
            {
                for (int z = t.cz() - t.r(); z <= t.cz() + t.r(); z++)
                {
                    if (!Pen.outline(t.cx(), t.cz(), t.r(), x, z))
                    {
                        continue;
                    }
                    for (int y = b.g; y <= t.top(); y++)
                    {
                        if (exposed(b, x, y, z) == null)
                        {
                            continue;
                        }
                        final BlockState s;
                        if (y < b.fl)
                        {
                            s = Brush.noise(b.seed, x, y, z) < 0.3 ? Pen.OLD.get() : Pen.STONE.get();
                        }
                        else if (y == b.fl || y == b.f1 || y == b.f2 || y == t.top() || (t.r() == 3 && y == t.top() - 4))
                        {
                            s = Pen.TRIM.get();
                        }
                        else if (y < b.f1 || (t.slate() && y < t.top()))
                        {
                            s = Brush.noise(b.seed, x, y, z) < 0.12 ? Pen.OLD.get() : Pen.STONE.get();
                        }
                        else
                        {
                            s = Pen.PLASTER.get();
                        }
                        b.c.set(x, y, z, s);
                    }
                }
            }
            final int apex = Pen.cone(b.c, t.cx(), t.cz(), t.r(), t.top() + 1, t.pitch(), t.slate() ? Palettes.ARDOISE : Palettes.TUILE_ROUGE);
            b.c.set(t.cx(), apex, t.cz(), Pen.GOLD.get());
            b.c.set(t.cx(), apex + 1, t.cz(), Pen.GIROUETTE.get());
            // A cornice under the cone's eaves
            for (int x = t.cx() - t.r() - 1; x <= t.cx() + t.r() + 1; x++)
            {
                for (int z = t.cz() - t.r() - 1; z <= t.cz() + t.r() + 1; z++)
                {
                    if (b.inPlot(x, z) && !Pen.disc(t.cx(), t.cz(), t.r(), x, z) && Pen.disc(t.cx(), t.cz(), t.r() + 1, x, z) && b.c.get(x, t.top(), z).isAir())
                    {
                        final Direction toward = Math.abs(t.cx() - x) >= Math.abs(t.cz() - z) ? (x < t.cx() ? Direction.EAST : Direction.WEST)
                                                   : (z < t.cz() ? Direction.SOUTH : Direction.NORTH);
                        b.c.set(x, t.top(), z, Pen.BRICK_S.stairs(toward, true));
                    }
                }
            }
        }
    }

    // ───────────────────────────────────────────────── windows

    /** What to cut in a wall at one position along it: the window's lowest row, its height and its glass. */
    private record Spec(int y0, int h, Glass glass)
    {
    }

    enum Glass
    {
        CLEAR, STAINED, BARS
    }

    /** Finds every window, while the walls are still solid: a face looking at a room is not a façade. */
    static void planWindows(final PalaisBuild b)
    {
        for (final Box m : b.boxes)
        {
            if (m == b.gate)
            {
                continue;
            }
            for (final Direction out : PalaisBuild.FACES)
            {
                final boolean alongX = out.getAxis() == Direction.Axis.Z;
                final int a0 = alongX ? m.x0() : m.z0();
                final int a1 = alongX ? m.x1() : m.z1();
                final int fixed = switch (out)
                {
                    case SOUTH -> m.z1();
                    case NORTH -> m.z0();
                    case EAST -> m.x1();
                    default -> m.x0();
                };
                for (int a = a0 + 1; a < a1; a++)
                {
                    final int mod = Math.floorMod(a, BAY);
                    if (mod != 2 && mod != 6)
                    {
                        continue;
                    }
                    for (final Spec s : specs(b, m, out, a))
                    {
                        window(b, alongX ? a : fixed, alongX ? fixed : a, out, s);
                    }
                }
            }
        }
    }

    static void openings(final PalaisBuild b)
    {
        b.later.forEach(Runnable::run);
        slits(b);
    }

    /** Arrow slits round the towers: a niche two blocks deep, three high, at the four points of the compass. */
    private static void slits(final PalaisBuild b)
    {
        for (final Tour t : b.towers)
        {
            final int[] levels = t.r() == 5 ? new int[] {b.fl + 4, b.f1 + 3, b.f2 + 4, b.f2 + 9} : t.cz() == 53 ? new int[] {b.f1 + 3} : new int[] {b.fl + 5, b.f1 + 3, b.f2 + 4};
            for (final Direction d : PalaisBuild.FACES)
            {
                final int x = t.cx() + d.getStepX() * t.r();
                final int z = t.cz() + d.getStepZ() * t.r();
                for (final int y0 : levels)
                {
                    if (y0 + 2 >= t.top() || b.c.get(x, y0, z).isAir() || !b.c.get(x + d.getStepX(), y0, z + d.getStepZ()).isAir()
                          || b.c.get(x, y0 + 3, z).isAir())
                    {
                        continue;
                    }
                    for (int y = y0; y < y0 + 3; y++)
                    {
                        b.c.set(x, y, z, AIR());
                        b.c.set(x - d.getStepX(), y, z - d.getStepZ(), b.c.get(x - d.getStepX(), y, z - d.getStepZ()).isAir() ? AIR() : Blocks.IRON_BARS.defaultBlockState());
                    }
                }
            }
        }
    }

    private static Spec[] specs(final PalaisBuild b, final Box m, final Direction out, final int a)
    {
        final boolean wing = m == b.wingW || m == b.wingE;
        if (wing)
        {
            // The treasury's walls are barred, not glazed: nothing in there may be seen into or out of
            final boolean vault = out.getAxis() == Direction.Axis.X && a >= 23 && a <= 46 && m == b.wingW;
            return new Spec[] {new Spec(b.fl + 3, 5, vault ? Glass.BARS : Glass.CLEAR), new Spec(b.f1 + 2, 4, Glass.CLEAR)};
        }
        if (m == b.annexW || m == b.annexE)
        {
            return new Spec[] {new Spec(b.fl + 3, 5, Glass.CLEAR)};
        }
        // The keep: tall stained glass for the throne hall, clear glass for the council room above
        final boolean sides = out.getAxis() == Direction.Axis.X;
        final boolean balcony = out == Direction.SOUTH && a >= 46 && a <= 53;
        final Spec council = new Spec(b.f2 + 2, 5, Glass.CLEAR);
        if (out == Direction.NORTH)
        {
            return new Spec[] {new Spec(b.fl + 4, 11, Glass.STAINED), council};
        }
        if (sides)
        {
            if (a <= 11)
            {
                return new Spec[] {new Spec(b.fl + 4, 11, Glass.STAINED), council};
            }
            return new Spec[] {new Spec(b.f1 + 3, 5, Glass.STAINED), council};
        }
        if (out == Direction.SOUTH)
        {
            return balcony ? new Spec[0] : new Spec[] {new Spec(b.f1 + 2, 6, Glass.STAINED), council};
        }
        return new Spec[0];
    }

    private static final Block[] STAINS = {Blocks.BLUE_STAINED_GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.PURPLE_STAINED_GLASS_PANE,
      Blocks.MAGENTA_STAINED_GLASS_PANE, Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.WHITE_STAINED_GLASS_PANE};

    /**
     * A pair of panes side by side at (x, z) and the next cell along the wall, recessed one block behind a stone frame. It is
     * cut only where every cell is wall, with open air outside and wall behind.
     */
    private static void window(final PalaisBuild b, final int x, final int z, final Direction out, final Spec s)
    {
        final int[] along = Brush.alongOf(out);
        for (int i = 0; i < 2; i++)
        {
            final int cx = x + along[0] * i;
            final int cz = z + along[1] * i;
            for (int y = s.y0() - 1; y <= s.y0() + s.h(); y++)
            {
                if (b.c.get(cx, y, cz).isAir() || !b.c.get(cx + out.getStepX(), y, cz + out.getStepZ()).isAir()
                      || b.c.get(cx - out.getStepX(), y, cz - out.getStepZ()).isAir())
                {
                    return;
                }
            }
        }
        b.later.add(() -> cut(b, x, z, out, s));
    }

    /** The cut itself, once the rooms are carved: the panes sit in the inner layer of the wall, a frame round them outside. */
    private static void cut(final PalaisBuild b, final int x, final int z, final Direction out, final Spec s)
    {
        final int[] along = Brush.alongOf(out);
        final BlockState stain = STAINS[(int) (Brush.noise(b.seed, x, 0, z) * STAINS.length)].defaultBlockState();
        for (int i = 0; i < 2; i++)
        {
            final int cx = x + along[0] * i;
            final int cz = z + along[1] * i;
            for (int y = s.y0(); y < s.y0() + s.h(); y++)
            {
                b.c.set(cx, y, cz, AIR());
                final BlockState glass = switch (s.glass())
                {
                    case CLEAR -> Palettes.VITRE.get();
                    case BARS -> Blocks.IRON_BARS.defaultBlockState();
                    case STAINED -> y >= s.y0() + s.h() - 2 ? Blocks.YELLOW_STAINED_GLASS_PANE.defaultBlockState() : stain;
                };
                b.c.set(cx - out.getStepX(), y, cz - out.getStepZ(), glass);
            }
            // Sill, lintel
            b.c.set(cx, s.y0() - 1, cz, Pen.TRIM.get());
            b.c.set(cx, s.y0() + s.h(), cz, Pen.TRIM.get());
            final int ox = cx + out.getStepX();
            final int oz = cz + out.getStepZ();
            if (s.h() <= 6 && b.inPlot(ox, oz))
            {
                if (s.glass() == Glass.CLEAR && s.y0() < b.f1 && Brush.noise(b.seed, x, 1, z) < 0.55)
                {
                    b.c.setIfAir(ox, s.y0() - 1, oz, Palettes.JARDINIERE.facing(out));
                }
                else
                {
                    b.c.setIfAir(ox, s.y0() - 1, oz, Pen.BRICK_B.slab(false));
                }
                b.c.setIfAir(ox, s.y0() + s.h(), oz, Pen.BRICK_S.stairs(out.getOpposite(), true));
            }
        }
    }

    private static BlockState AIR()
    {
        return Pen.AIR;
    }

    // ───────────────────────────────────────────────── crown

    static void ornaments(final PalaisBuild b)
    {
        // Imperial banners hung against the gable ends and the court walls: the red of the empire between the white
        for (final int x : new int[] {5, 18, 81, 94})
        {
            banner(b, x, b.fl + 4, 57, Direction.SOUTH, 5);
        }
        for (final int x : new int[] {45, 54})
        {
            banner(b, x, b.fl + 3, 40, Direction.SOUTH, 6);
        }
    }

    /**
     * An imperial banner against the wall over {@code len} rows from {@code y}: the big banner in the middle of those rows
     * (Duncan's point 21), or, where it has no room, the old column of small kit banners.
     */
    static void banner(final PalaisBuild b, final int x, final int y, final int z, final Direction out, final int len)
    {
        if (b.p.grandeBanniere(x, y + len / 2, z, out))
        {
            return;
        }
        for (int i = 0; i < len; i++)
        {
            b.c.setIfAir(x, y + i, z, Pen.BANNIERE.facing(out));
        }
    }
}
