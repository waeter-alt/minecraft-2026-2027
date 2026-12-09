package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette.Roof;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.kit.FoyerBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Small drawing helpers shared by the south and class-quarter buildings: furniture, lamps, signs, paving, round
 * walls. Everything draws in the building's own frame (front toward +z).
 */
final class Bati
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
}
