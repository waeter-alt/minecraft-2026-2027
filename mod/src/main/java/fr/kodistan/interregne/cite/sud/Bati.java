package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Palette.Roof;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.kit.FoyerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntBinaryOperator;

/**
 * Small drawing helpers shared by the south and class-quarter buildings: furniture, lamps, signs, paving, round
 * walls. Everything draws in the building's own frame (front toward +z), except {@link #eclairer}, which lights a whole
 * building once drawn.
 */
public final class Bati
{
    /** The building's own door column when it is within a block of the declared one (the gate lines up with it), else the declared one. */
    static int near(final int own, final int declared)
    {
        return Math.abs(own - declared) <= 1 ? own : declared;
    }


    // Kit blocks the buildings share, each with the vanilla block it stands in for until the kit is registered
    static final Mat PAVE_A     = Palettes.PAVE;
    static final Mat PAVE_B     = Mat.kit("pave_cite_b", Blocks.STONE_BRICKS);
    static final Mat PAVE_PLACE = Mat.kit("pave_place", Blocks.POLISHED_ANDESITE);
    static final Mat BANC       = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
    static final Mat LAMPADAIRE = Mat.kit("lanterne_rue", Blocks.LANTERN);
    static final Mat TONNEAU    = Mat.kit("tonneau_couche", Blocks.BARREL);
    static final Mat ETAL       = Mat.kit("etal_marche", Blocks.SPRUCE_SLAB);
    static final Mat GIROUETTE  = Mat.kit("girouette", Blocks.LIGHTNING_ROD);

    // Materials of the south axis concepts (cite-imperiale-concepts.md: forge, stables, apothecary, bazaar, jeweller's)
    static final Mat  PIERRE_NOIRE    = Mat.kit("pierre_noire", Blocks.POLISHED_BLACKSTONE_BRICKS);
    static final Mat  BRIQUE_SOMBRE   = Mat.kit("brique_sombre", Blocks.NETHER_BRICKS);
    static final Mat  BARDAGE_CLAIR   = Mat.kit("bardage_clair", Blocks.BIRCH_PLANKS);
    static final Mat  CREPI_SAUGE     = Mat.kit("crepi_sauge", Blocks.GREEN_TERRACOTTA);
    static final Mat  HERBES_SECHEES  = Mat.kit("herbes_sechees", Blocks.HANGING_ROOTS);
    static final Mat  BALLOT          = Mat.kit("ballot", Blocks.BROWN_WOOL);
    static final Mat  CADRE_DORE      = Mat.kit("cadre_dore", Blocks.GOLD_BLOCK);
    static final Roof CHAUME          = new Roof(Mat.kit("chaume_escalier", Blocks.BAMBOO_STAIRS), Mat.kit("chaume_dalle", Blocks.BAMBOO_SLAB),
      Mat.kit("chaume", Blocks.BAMBOO_PLANKS));
    static final Roof TUILE_TURQUOISE = new Roof(Mat.kit("tuile_turquoise_escalier", Blocks.WARPED_STAIRS), Mat.kit("tuile_turquoise_dalle", Blocks.WARPED_SLAB),
      Mat.kit("tuile_turquoise", Blocks.WARPED_PLANKS));

    /** The striped cloth of a bazaar tent (orange, turquoise or jaune): its full block. */
    static Mat toile(final String couleur)
    {
        return Mat.kit("toile_tente_" + couleur, switch (couleur)
        {
            case "orange" -> Blocks.ORANGE_WOOL;
            case "turquoise" -> Blocks.CYAN_WOOL;
            default -> Blocks.YELLOW_WOOL;
        });
    }

    /** The same cloth as a slope. */
    static Mat toilePente(final String couleur)
    {
        return Mat.kit("toile_tente_" + couleur + "_escalier", switch (couleur)
        {
            case "orange" -> Blocks.ACACIA_STAIRS;
            case "turquoise" -> Blocks.WARPED_STAIRS;
            default -> Blocks.BAMBOO_STAIRS;
        });
    }

    /**
     * An invisible source of particles (smoke, sparks, bubbles, glints...). Nothing is drawn when the kit block is not
     * registered: the checks count it as air anyway.
     */
    static void foyer(final Canvas c, final int x, final int y, final int z, final FoyerBlock.Effet effet)
    {
        final BlockState s = Mat.kit(FoyerBlock.ID, Blocks.AIR).get();
        if (s.hasProperty(FoyerBlock.EFFET))
        {
            c.set(x, y, z, s.setValue(FoyerBlock.EFFET, effet));
        }
    }

    private Bati()
    {
    }

    static BlockState st(final Block b)
    {
        return b.defaultBlockState();
    }

    /** A block turned toward {@code d} (stairs, furnaces, barrels, lecterns, banners…). */
    static BlockState face(final Block b, final Direction d)
    {
        final BlockState s = b.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
        {
            return s.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
        }
        return s.hasProperty(BlockStateProperties.FACING) ? s.setValue(BlockStateProperties.FACING, d) : s;
    }

    static BlockState stairs(final Block b, final Direction climb, final boolean top)
    {
        return face(b, climb).setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    static BlockState slab(final Block b, final boolean top)
    {
        return st(b).setValue(BlockStateProperties.SLAB_TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    static BlockState log(final Block b, final Direction.Axis axis)
    {
        return st(b).setValue(BlockStateProperties.AXIS, axis);
    }

    static BlockState trapdoor(final Block b, final Direction out, final boolean open, final boolean top)
    {
        return face(b, out).setValue(BlockStateProperties.OPEN, open).setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    /** A lit candle (or a cluster of them). */
    static BlockState candle(final Block b, final int count)
    {
        return st(b).setValue(CandleBlock.CANDLES, count).setValue(CandleBlock.LIT, true);
    }

    /** A lantern standing (or hanging) as given. */
    static BlockState lantern(final Block b, final boolean hanging)
    {
        return st(b).setValue(LanternBlock.HANGING, hanging);
    }

    /** A chain hanging along y. */
    static BlockState chain()
    {
        return st(Blocks.CHAIN).setValue(ChainBlock.AXIS, Direction.Axis.Y);
    }

    /** A lamp hanging by a chain from the block at y + len + 1 (a ceiling or a beam), its flame at y. */
    static void hangLamp(final Canvas c, final int x, final int y, final int z, final int len, final Block lantern)
    {
        for (int i = 1; i <= len; i++)
        {
            c.set(x, y + i, z, chain());
        }
        c.set(x, y, z, lantern(lantern, true));
    }

    /** A wall-mounted sign from the kit, its back against the wall and its face toward {@code out}. */
    static void sign(final Canvas c, final int x, final int y, final int z, final Direction out, final String kitId, final Block fallback)
    {
        c.set(x, y, z, Mat.kit(kitId, fallback).facing(out));
    }

    /** Any kit block, turned toward {@code out}, falling back to vanilla. */
    static void kit(final Canvas c, final int x, final int y, final int z, final Direction out, final String id, final Block fallback)
    {
        c.set(x, y, z, Mat.kit(id, fallback).facing(out));
    }

    /** A table: a fence post with a pressure plate on top. */
    static void table(final Canvas c, final int x, final int y, final int z)
    {
        c.set(x, y, z, st(Blocks.SPRUCE_FENCE));
        c.set(x, y + 1, z, st(Blocks.SPRUCE_PRESSURE_PLATE));
    }

    /** A chair whose back is toward {@code back}. */
    static void chair(final Canvas c, final int x, final int y, final int z, final Direction back)
    {
        c.set(x, y, z, stairs(Blocks.SPRUCE_STAIRS, back, false));
    }

    static void pot(final Canvas c, final int x, final int y, final int z, final long seed)
    {
        c.set(x, y, z, Brush.pottedFlower(seed, x, y, z));
    }

    /** A flower on its own patch of grass, so it stays (flowers need soil), at ground level y (the grass block). */
    static void flowerPatch(final Canvas c, final int x, final int y, final int z, final long seed)
    {
        c.set(x, y, z, st(Blocks.GRASS_BLOCK));
        c.set(x, y + 1, z, Brush.noise(seed, x, y, z) < 0.25 ? st(Blocks.SHORT_GRASS) : Brush.flower(seed, x, y, z));
    }

    /** A paved yard: the city's two cobbles mixed with a few worn stones, at level y. */
    static void yard(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y, final long seed)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final double n = Brush.noise(seed, x, y, z);
                c.set(x, y, z, n < 0.42 ? PAVE_A.get() : n < 0.8 ? PAVE_B.get() : n < 0.9 ? st(Blocks.MOSSY_COBBLESTONE) : st(Blocks.ANDESITE));
                c.clear(x, y + 1, z, x, y + 3, z);
            }
        }
    }

    /**
     * Steps down (or up) from the plot's level yg to the street outside its front edge, which can sit a few blocks lower or
     * higher: one paved row per level in between, along the front of the plot, on the columns x0…x1 that are on the plot.
     * Without them nobody could walk out of the door.
     */
    static void ramp(final Canvas c, final Site site, final int x0, final int x1, final int yg, final long seed)
    {
        for (int x = x0; x <= x1; x++)
        {
            if (!site.inside(x, site.depth() - 1))
            {
                continue;
            }
            final int og = site.ground(x, site.depth());
            final int step = Integer.signum(yg - og);
            final int rows = Math.abs(yg - og) - 1;
            for (int i = 0; i < rows; i++)
            {
                final int z = site.depth() - 1 - i;
                if (!site.inside(x, z))
                {
                    break;
                }
                final int surface = og + step * (i + 1);
                final int low = Math.min(surface, yg);
                final int high = Math.max(surface, yg);
                for (int y = low; y <= high; y++)
                {
                    c.set(x, y, z, y == surface ? (Brush.noise(seed, x, y, z) < 0.5 ? PAVE_A.get() : PAVE_B.get()) : y > surface ? st(Blocks.AIR) : PAVE_B.get());
                }
                c.clear(x, Math.max(surface, yg) + 1, z, x, Math.max(surface, yg) + 4, z);
            }
        }
    }

    /**
     * A retaining wall of stone round a levelled plot wherever the land outside lies lower: the edge columns are filled with
     * stone brick down to the natural ground, so the platform ends in a wall and not in a raw earth cliff. Draw the yard and
     * the building first, the ramp after.
     */
    static void retain(final Canvas c, final Site site, final int yg, final long seed)
    {
        for (int x = 0; x < site.width(); x++)
        {
            for (int z = 0; z < site.depth(); z++)
            {
                if (!site.inside(x, z))
                {
                    continue;
                }
                int low = yg;
                for (final int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                {
                    final int nx = x + d[0];
                    final int nz = z + d[1];
                    final boolean outside = nx < 0 || nz < 0 || nx >= site.width() || nz >= site.depth() || !site.inside(nx, nz);
                    if (outside)
                    {
                        low = Math.min(low, site.ground(nx, nz));
                    }
                }
                for (int y = low + 1; y < yg; y++)
                {
                    c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.3 ? st(Blocks.MOSSY_STONE_BRICKS) : st(Blocks.STONE_BRICKS));
                }
            }
        }
    }

    /**
     * Fills every column of the box solid from yBase up to its highest block with {@code filler}: a steep roof (two blocks
     * of rise per block of run) leaves its courses touching only at their corners, and a spire is better solid anyway.
     */
    static void solidify(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int yBase, final int yTop, final BlockState filler)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                int top = yBase - 1;
                for (int y = yTop; y >= yBase; y--)
                {
                    if (!c.isAir(x, y, z))
                    {
                        top = y;
                        break;
                    }
                }
                for (int y = yBase; y < top; y++)
                {
                    if (c.isAir(x, y, z))
                    {
                        c.set(x, y, z, filler);
                    }
                }
            }
        }
    }

    /** A street lamp standing on the block below (x, y, z): the kit's, or a fence post and lantern until it exists. */
    static void streetLamp(final Canvas c, final int x, final int y, final int z)
    {
        if (LAMPADAIRE.fromKit())
        {
            c.set(x, y, z, LAMPADAIRE.get());
            return;
        }
        c.set(x, y, z, st(Blocks.DARK_OAK_FENCE));
        c.set(x, y + 1, z, st(Blocks.DARK_OAK_FENCE));
        c.set(x, y + 2, z, st(Blocks.DARK_OAK_FENCE));
        c.set(x, y + 3, z, lantern(Blocks.LANTERN, false));
    }

    static boolean inDisk(final int x, final int z, final int cx, final int cz, final double r)
    {
        final int dx = x - cx;
        final int dz = z - cz;
        return dx * dx + dz * dz <= r * r;
    }

    /** Whether a cell is part of the one-block-thick wall of the round tower (radius r, centre cx cz). */
    static boolean onRing(final int x, final int z, final int cx, final int cz, final double r)
    {
        return inDisk(x, z, cx, cz, r) && !inDisk(x, z, cx, cz, r - 1);
    }

    /** The direction a ring cell faces outward. */
    static Direction outward(final int x, final int z, final int cx, final int cz)
    {
        final int dx = x - cx;
        final int dz = z - cz;
        return Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /** The cell nearest the point at this angle (degrees, 0 = east, 90 = south) and radius from (cx, cz). */
    static int[] polar(final int cx, final int cz, final double deg, final double r)
    {
        final double a = Math.toRadians(deg);
        return new int[] {cx + (int) Math.round(r * Math.cos(a)), cz + (int) Math.round(r * Math.sin(a))};
    }

    /** Angle in degrees [0, 360) of a cell seen from (cx, cz). */
    static double angleOf(final int x, final int z, final int cx, final int cz)
    {
        return (Math.toDegrees(Math.atan2(z - cz, x - cx)) + 360) % 360;
    }

    /** Whether a cell's angle is within half a block (at radius r) of the given one. */
    static boolean atAngle(final int x, final int z, final int cx, final int cz, final double deg, final double r)
    {
        final double diff = Math.abs(((angleOf(x, z, cx, cz) - deg) + 540) % 360 - 180);
        return Math.toRadians(diff) * r < 0.62;
    }

    /** An object on the inside face of a round wall (ring radius r), at an angle; it faces the room. */
    static void onInsideOfRing(final Canvas c, final int cx, final int cz, final double r, final double deg, final int y, final Block block)
    {
        final int[] cell = polar(cx, cz, deg, r - 1.0);
        final Direction out = outward(cell[0], cell[1], cx, cz);
        if (c.isAir(cell[0], y, cell[1]) && !c.isAir(cell[0] + out.getStepX(), y, cell[1] + out.getStepZ()))
        {
            c.set(cell[0], y, cell[1], face(block, out.getOpposite()));
        }
    }

    /**
     * Lights a building drawn in memory (plan coordinates) so that no monster can spawn under its roofs: as long as a covered
     * cell where a mob could stand (two free blocks over a full one, something drawn higher up) gets no block light, a lantern
     * is hung from the ceiling near the middle of that dark area, on a chain when the room is tall, or set on the floor in a
     * corner where the ceiling is too low to walk under. Returns the number of lanterns placed.
     * <p>
     * The light is worked out as the game does, from the canvas alone (light of each block, how much each lets through), but
     * on the safe side: a half block, a stair or anything shaped is taken as a wall, and lamps outside the plot do not count.
     */
    public static int eclairer(final MemoryCanvas c, final Site.Area plot, final IntBinaryOperator ground)
    {
        final int[] b = c.bounds();
        if (b == null)
        {
            return 0;
        }
        final Lumiere l = new Lumiere(c, plot, ground, b);
        final Set<Long> standing = new HashSet<>();
        for (final Marker m : c.markers())
        {
            standing.add(BlockPos.asLong(m.x(), m.y(), m.z()));
        }
        int placed = 0;
        // Each lantern lights at least the cell it was put for: the loop ends, the cap only guards against a canvas gone wrong
        for (int guard = 0; guard < 400; guard++)
        {
            final int first = l.firstDark();
            if (first < 0)
            {
                break;
            }
            final List<Integer> zone = l.darkZone(first);
            double sx = 0;
            double sy = 0;
            double sz = 0;
            for (final int i : zone)
            {
                sx += l.x(i);
                sy += l.y(i);
                sz += l.z(i);
            }
            final double cx = sx / zone.size();
            final double cy = sy / zone.size();
            final double cz = sz / zone.size();
            zone.sort((i, j) -> Double.compare(dist2(l, i, cx, cy, cz), dist2(l, j, cx, cy, cz)));
            // Away from any decoration first, then only out of what a wall decoration covers, then anywhere: a hanging lantern
            // next to a decoration is still better than one standing in the way on the floor
            int lamp = -1;
            for (int pass = 0; pass < 3 && lamp < 0; pass++)
            {
                for (final int i : zone)
                {
                    lamp = l.hang(i, pass);
                    if (lamp >= 0)
                    {
                        break;
                    }
                }
            }
            if (lamp < 0)
            {
                int pick = first;
                for (final int i : zone)
                {
                    if (!standing.contains(BlockPos.asLong(l.x(i), l.y(i), l.z(i))) && l.corner(i) && l.clearOfDecor(i))
                    {
                        pick = i;
                        break;
                    }
                }
                lamp = l.stand(pick);
            }
            l.spread(lamp);
            placed++;
        }
        return placed;
    }

    /**
     * The survey behind {@link #eclairer}, without changing anything: {covered cells where a mob could stand with no block
     * light, covered free cells with no block light}. The second is the coarse count of the city's survey (attics included).
     */
    public static int[] releverObscurite(final MemoryCanvas c, final Site.Area plot, final IntBinaryOperator ground)
    {
        final int[] b = c.bounds();
        if (b == null)
        {
            return new int[] {0, 0};
        }
        return new Lumiere(c, plot, ground, b).count();
    }

    private static double dist2(final Lumiere l, final int i, final double cx, final double cy, final double cz)
    {
        final double dx = l.x(i) - cx;
        final double dy = l.y(i) - cy;
        final double dz = l.z(i) - cz;
        return dx * dx + dy * dy * 4 + dz * dz;
    }

    /** Block light over the box of a drawn building, and the lanterns that go with it. */
    private static final class Lumiere
    {
        private final MemoryCanvas      c;
        private final Site.Area         plot;
        private final IntBinaryOperator ground;
        private final int               x0, y0, z0, nx, ny, nz;
        private final byte[]            light;
        /** Highest drawn non-air block of each column, or {@code Integer.MIN_VALUE}. */
        private final int[]             top;

        Lumiere(final MemoryCanvas c, final Site.Area plot, final IntBinaryOperator ground, final int[] b)
        {
            this.c = c;
            this.plot = plot;
            this.ground = ground;
            x0 = b[0];
            y0 = b[1] - 1;
            z0 = b[2];
            nx = b[3] - b[0] + 1;
            ny = b[4] - b[1] + 3;
            nz = b[5] - b[2] + 1;
            light = new byte[nx * ny * nz];
            top = new int[nx * nz];
            java.util.Arrays.fill(top, Integer.MIN_VALUE);
            final ArrayDeque<Integer> queue = new ArrayDeque<>();
            for (int i = 0; i < light.length; i++)
            {
                final BlockState s = state(x(i), y(i), z(i));
                if (!s.isAir())
                {
                    final int col = (x(i) - x0) * nz + (z(i) - z0);
                    top[col] = Math.max(top[col], y(i));
                }
                final int e = s.getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                if (e > 0)
                {
                    light[i] = (byte) e;
                    queue.add(i);
                }
            }
            flood(queue);
        }

        int x(final int i)
        {
            return x0 + i / (ny * nz);
        }

        int y(final int i)
        {
            return y0 + (i / nz) % ny;
        }

        int z(final int i)
        {
            return z0 + i % nz;
        }

        private int index(final int x, final int y, final int z)
        {
            if (x < x0 || y < y0 || z < z0 || x >= x0 + nx || y >= y0 + ny || z >= z0 + nz)
            {
                return -1;
            }
            return ((x - x0) * ny + (y - y0)) * nz + (z - z0);
        }

        /** What stands at a cell in the world: what was drawn, or the natural ground below the terrain line. */
        private BlockState state(final int x, final int y, final int z)
        {
            if (!c.drawn(x, y, z) && y <= ground.applyAsInt(x, z))
            {
                return Blocks.STONE.defaultBlockState();
            }
            return c.get(x, y, z);
        }

        /** How much light a cell takes on its way through (15: none passes). Shaped blocks count as walls, to be safe. */
        private int dampening(final BlockState s)
        {
            if (s.isAir())
            {
                return 1;
            }
            if (s.useShapeForLightOcclusion())
            {
                return 15;
            }
            return Math.max(1, s.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        }

        private void flood(final ArrayDeque<Integer> queue)
        {
            while (!queue.isEmpty())
            {
                final int i = queue.poll();
                final int x = x(i);
                final int y = y(i);
                final int z = z(i);
                for (final Direction d : Direction.values())
                {
                    final int j = index(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
                    if (j < 0)
                    {
                        continue;
                    }
                    final int v = light[i] - dampening(state(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()));
                    if (v > light[j])
                    {
                        light[j] = (byte) v;
                        queue.add(j);
                    }
                }
            }
        }

        private boolean sturdy(final BlockState s)
        {
            return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        }

        /** A free cell under a roof: something drawn above head height. */
        private boolean covered(final int x, final int y, final int z)
        {
            return state(x, y, z).isAir() && top[(x - x0) * nz + (z - z0)] > y + 1;
        }

        /** Where a mob could appear: on the plot, two free cells over a full block, under a roof. */
        private boolean spawnable(final int i)
        {
            final int x = x(i);
            final int y = y(i);
            final int z = z(i);
            return plot.contains(x, z) && covered(x, y, z) && state(x, y + 1, z).isAir() && sturdy(state(x, y - 1, z));
        }

        int firstDark()
        {
            for (int i = 0; i < light.length; i++)
            {
                if (light[i] == 0 && spawnable(i))
                {
                    return i;
                }
            }
            return -1;
        }

        /** The spawnable cells of the dark pocket around {@code from} (reached through free, unlit cells), {@code from} first. */
        List<Integer> darkZone(final int from)
        {
            final List<Integer> out = new ArrayList<>();
            final Set<Integer> seen = new HashSet<>();
            final ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(from);
            seen.add(from);
            while (!queue.isEmpty() && seen.size() < 6000)
            {
                final int i = queue.poll();
                if (spawnable(i))
                {
                    out.add(i);
                }
                for (final Direction d : Direction.values())
                {
                    final int x = x(i) + d.getStepX();
                    final int y = y(i) + d.getStepY();
                    final int z = z(i) + d.getStepZ();
                    final int j = index(x, y, z);
                    if (j >= 0 && light[j] == 0 && plot.contains(x, z) && state(x, y, z).isAir() && seen.add(j))
                    {
                        queue.add(j);
                    }
                }
            }
            return out;
        }

        /**
         * Hangs a lantern over the cell when its ceiling is a full block at least three blocks up (the lantern then sits above
         * a player's head), at most two chain links below it. Returns the lantern's cell, or -1.
         */
        int hang(final int i, final int care)
        {
            final int x = x(i);
            final int y = y(i);
            final int z = z(i);
            int yc = y + 2;
            while (yc < y0 + ny && state(x, yc, z).isAir())
            {
                yc++;
            }
            if (yc - y < 3 || yc >= y0 + ny || !sturdy(state(x, yc, z)))
            {
                return -1;
            }
            final int yl = Math.max(y + 2, yc - 3);
            for (int k = yl; k < yc; k++)
            {
                if (care == 0 && !clearOfDecor(x, k, z) || care == 1 && !clearOfWallDecor(x, k, z))
                {
                    return -1;
                }
            }
            for (int k = yl + 1; k < yc; k++)
            {
                c.set(x, k, z, chain());
            }
            Brush.hangingLantern(c, x, yl, z);
            return index(x, yl, z);
        }

        /**
         * Whether no decoration touches the cell, diagonals included: a big banner or a giant tile is drawn over the cells
         * around its own, and a lantern there would cut through it. Stairs and slabs are only the building's own shape.
         */
        boolean clearOfDecor(final int x, final int y, final int z)
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dy = -1; dy <= 1; dy++)
                {
                    for (int dz = -1; dz <= 1; dz++)
                    {
                        final BlockState s = state(x + dx, y + dy, z + dz);
                        if (!s.isAir() && !sturdy(s) && !(s.getBlock() instanceof StairBlock) && !(s.getBlock() instanceof SlabBlock))
                        {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        /**
         * Whether the cell is out of what a decoration hung on a wall covers beside it (a big banner spreads a block to each
         * side, above and below its anchor, flat against the wall).
         */
        boolean clearOfWallDecor(final int x, final int y, final int z)
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dy = -1; dy <= 1; dy++)
                {
                    for (int dz = -1; dz <= 1; dz++)
                    {
                        final BlockState s = state(x + dx, y + dy, z + dz);
                        if (s.isAir() || sturdy(s) || s.getBlock() instanceof StairBlock || !s.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
                        {
                            continue;
                        }
                        final Direction f = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
                        if ((f.getAxis() == Direction.Axis.X ? dx : dz) == 0)
                        {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        boolean clearOfDecor(final int i)
        {
            return clearOfDecor(x(i), y(i), z(i));
        }

        /** Whether two walls meet at the cell (a corner, where a lantern on the floor is out of the way). */
        boolean corner(final int i)
        {
            final int x = x(i);
            final int y = y(i);
            final int z = z(i);
            final boolean n = !state(x, y, z - 1).isAir();
            final boolean s = !state(x, y, z + 1).isAir();
            final boolean e = !state(x + 1, y, z).isAir();
            final boolean w = !state(x - 1, y, z).isAir();
            return (n || s) && (e || w);
        }

        /** A lantern standing on the floor of the cell. */
        int stand(final int i)
        {
            final BlockState l = Palettes.LANTERNE.get();
            c.set(x(i), y(i), z(i), l.hasProperty(LanternBlock.HANGING) ? l.setValue(LanternBlock.HANGING, false) : l);
            return i;
        }

        /** Spreads the light of the lantern just placed at cell {@code i}. */
        void spread(final int i)
        {
            light[i] = (byte) Math.max(light[i], Math.max(1, state(x(i), y(i), z(i)).getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)));
            final ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(i);
            flood(queue);
        }

        int[] count()
        {
            int mobs = 0;
            int all = 0;
            for (int i = 0; i < light.length; i++)
            {
                if (light[i] != 0 || !plot.contains(x(i), z(i)) || !covered(x(i), y(i), z(i)))
                {
                    continue;
                }
                all++;
                if (spawnable(i))
                {
                    mobs++;
                }
            }
            return new int[] {mobs, all};
        }
    }
}
