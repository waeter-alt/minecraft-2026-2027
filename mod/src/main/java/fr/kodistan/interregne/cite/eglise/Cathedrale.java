package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * The cathedral (n° 11, concept 15): a nave with side aisles and flying buttresses, a half-round apse under a conical
 * roof, all in slate, and at the front the great bell tower that marks the city, with its rose window over the portal,
 * its clocks and its bells; portal swirls float over the steps. Under the nave, the
 * portal hall ({@link SalleDesPortails}); in the garden, flowers, two cherry trees and a cat.
 *
 * <p>Drawn facing south on a 27 × 44 plot (the 28th column stays garden), symmetric about the column 13. In depth, from
 * the back: garden z 0, apse z 1…8, nave z 9…24 (piers every 5), tower z 24…40, steps z 41…43. In width: buttresses x 0
 * and 26, aisles x 2…4 and 22…24, nave x 6…20 between its walls at x 5 and 21.
 */
public final class Cathedrale implements CiteStructure
{
    // Heights above the floor
    static final int AISLE_TOP   = 11;
    static final int SPRING      = 17;
    static final int NAVE_EAVE   = 24;

    static final int[] PIERS_Z = {9, 14, 19, 24, 29, 34, 39};

    private static final double APSE_Z = 9.0;
    private static final double APSE_X = 13.5;

    @Override
    public void build(final Site site)
    {
        if (site.width() < Ctx.W || site.depth() < Ctx.D)
        {
            throw new IllegalStateException("La cathédrale demande une parcelle de 27 × 44 au moins, façade au sud : " + site.width() + " × " + site.depth());
        }
        final Ctx k = new Ctx(site);
        ground(k);
        apse(k);
        nave(k);
        aisles(k);
        buttresses(k);
        new CathedraleTour(k).build();
        new SalleDesPortails(k).build();
        interior(k);
        perron(k);
        garden(k);
    }

    @Override
    public int clearHeight()
    {
        return 80;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("plat", 28, 44, 7));
    }

    // --- ground ------------------------------------------------------------------------------------------------

    static boolean inApse(final int x, final int z)
    {
        return z <= 8 && Math.hypot(x + 0.5 - APSE_X, z + 0.5 - APSE_Z) < 8.0;
    }

    static boolean inBuilding(final int x, final int z)
    {
        return (x >= 1 && x <= 25 && z >= 9 && z <= 40) || inApse(x, z);
    }

    private static void ground(final Ctx k)
    {
        for (int x = 0; x < k.site.width(); x++)
        {
            for (int z = 0; z < k.site.depth(); z++)
            {
                for (int h = -4; h <= -1; h++)
                {
                    k.set(x, h, z, k.stone(x, h, z));
                }
                final double n = Brush.noise(k.seed + 3, x, 0, z);
                if (inBuilding(x, z))
                {
                    k.set(x, 0, z, floorTile(x, z));
                }
                else if (z >= 41)
                {
                    k.set(x, 0, z, n < 0.5 ? Palettes.PAVE.get() : Blocks.STONE_BRICKS.defaultBlockState());
                }
                else
                {
                    k.set(x, 0, z, n < 0.82 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState());
                }
            }
        }
    }

    static BlockState floorTile(final int x, final int z)
    {
        return ((x + z) & 1) == 0 ? Palettes.PIERRE_CHAINE.get() : Blocks.STONE_BRICKS.defaultBlockState();
    }

    // --- apse --------------------------------------------------------------------------------------------------

    private static void apse(final Ctx k)
    {
        final double[] windowAngles = {-60, -30, 0, 30, 60};
        for (int x = 5; x <= 21; x++)
        {
            for (int z = 0; z <= 8; z++)
            {
                final double dx = x + 0.5 - APSE_X;
                final double dz = z + 0.5 - APSE_Z;
                final double d = Math.hypot(dx, dz);
                if (d >= 8.0)
                {
                    continue;
                }
                if (d < 7.0)
                {
                    // Choir: a platform one block up behind a step
                    if (z <= 5)
                    {
                        k.set(x, 0, z, Blocks.STONE_BRICKS.defaultBlockState());
                        k.set(x, 1, z, floorTile(x, z));
                    }
                    else if (z == 6)
                    {
                        k.set(x, 1, z, Ctx.STONE_STAIRS.stairs(Direction.NORTH, false));
                    }
                    // Half dome over it
                    final int top = 14 + (int) Math.floor(Math.sqrt(49 - d * d) * 0.7);
                    k.set(x, top, z, k.stone(x, top, z));
                    k.set(x, top + 1, z, k.stone(x, top + 1, z));
                    continue;
                }
                final double angle = Math.toDegrees(Math.atan2(dx, -dz));
                boolean window = false;
                int which = 0;
                for (int i = 0; i < windowAngles.length; i++)
                {
                    if (Math.abs(Math.toRadians(angle - windowAngles[i])) < 0.075)
                    {
                        window = true;
                        which = i;
                    }
                }
                for (int h = 1; h <= 19; h++)
                {
                    BlockState s = k.stone(x, h, z);
                    if (window && h >= 5 && h <= 14)
                    {
                        s = (which % 2 == 0 ? EgliseMats.VITRAIL_BLEU : EgliseMats.VITRAIL_ROUGE).get();
                        if (h >= 13)
                        {
                            s = EgliseMats.VITRAIL_OR.get();
                        }
                    }
                    else if (h == 4 || h == 15)
                    {
                        s = Palettes.PIERRE_CHAINE.get();
                    }
                    k.set(x, h, z, s);
                }
            }
        }
        // Conical roof over the half-round, only its back half: the nave's own roof closes the front
        final MemoryCanvas cone = new MemoryCanvas();
        Gothique.spire(cone, APSE_X, APSE_Z, 7.0, k.y(20), 1.25, EgliseMats.TOIT);
        cone.forEach((x, y, z, s) -> {
            if (z <= 8)
            {
                k.c.set(x, y, z, s);
                if (cone.isRoof(x, y, z))
                {
                    k.c.roof(x, y, z);
                }
            }
        });
        // The altar, its candles, and the banner of the Empire behind it
        for (int x = 12; x <= 14; x++)
        {
            k.set(x, 2, 3, Blocks.QUARTZ_BLOCK.defaultBlockState());
            k.set(x, 3, 3, Blocks.QUARTZ_SLAB.defaultBlockState());
        }
        k.set(12, 4, 3, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        k.set(14, 4, 3, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        k.set(13, 4, 3, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.SOUTH));
        // Great banners, each two wide and three high on its middle cell, a block apart
        for (final int x : new int[] {10, 13, 16})
        {
            // Only on plain wall: not in front of the apse's stained glass, which holds nothing up
            if (k.c.get(x, k.y(7), 1).canOcclude() && k.c.get(x, k.y(8), 1).canOcclude() && k.c.get(x, k.y(9), 1).canOcclude())
            {
                k.set(x, 8, 2, EgliseMats.BANNIERE_GRANDE.facing(Direction.SOUTH));
            }
        }
        // Two braziers flanking the platform
        for (final int x : new int[] {9, 17})
        {
            k.set(x, 2, 5, Blocks.POLISHED_ANDESITE.defaultBlockState());
            k.set(x, 3, 5, Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true));
        }
    }

    // --- nave --------------------------------------------------------------------------------------------------

    private static Mat glass(final int bay, final int side)
    {
        return switch ((bay + side) % 3)
        {
            case 0 -> EgliseMats.VITRAIL_BLEU;
            case 1 -> EgliseMats.VITRAIL_ROUGE;
            default -> EgliseMats.VITRAIL_VERT;
        };
    }

    private static void nave(final Ctx k)
    {
        // The triumphal arch at the choir and the walls of the nave with their arcade and windows
        for (final int wall : new int[] {5, 21})
        {
            final boolean west = wall == 5;
            for (int z = 9; z <= 24; z++)
            {
                final boolean pier = (z - 9) % 5 == 0;
                final int bay = (z - 9) / 5;
                final int i = (z - 9) % 5 - 1;
                for (int h = 1; h <= NAVE_EAVE; h++)
                {
                    BlockState s;
                    if (pier)
                    {
                        s = k.stone(wall, h, z);
                    }
                    else if (h <= 7 + Gothique.og(4, i))
                    {
                        s = Blocks.AIR.defaultBlockState();
                    }
                    else if (h >= 19 && h <= 23 && (i == 1 || i == 2))
                    {
                        s = glass(bay, west ? 0 : 1).get();
                    }
                    else if (h == 11 || h == 17)
                    {
                        s = Palettes.PIERRE_CHAINE.get();
                    }
                    else
                    {
                        s = k.stone(wall, h, z);
                    }
                    k.set(wall, h, z, s);
                }
            }
            // Moulding around each arcade opening and window, on the nave face; a colonnette up each pier
            final Gothique.Wall face = new Gothique.Wall(k.c, false, west ? 6 : 20, west ? Direction.EAST : Direction.WEST);
            for (int b = 0; b < 3; b++)
            {
                final int u0 = 9 + b * 5 + 1;
                Gothique.archRing(face, u0, 4, k.y(1), k.y(7), 0, 1, Palettes.PIERRE_CHAINE);
                Gothique.archRing(face, u0 + 1, 2, k.y(19), k.y(22), 0, 1, Palettes.PIERRE_CHAINE);
            }
            for (int z = 9; z <= 24; z += 5)
            {
                for (int h = 1; h <= 20; h++)
                {
                    k.set(west ? 6 : 20, h, z, h >= 17 ? Ctx.CHISELED.get() : Palettes.PIERRE_CHAINE.get());
                }
            }
        }
        // The triumphal arch and the closing wall of the apse side
        final Gothique.Wall arch = new Gothique.Wall(k.c, true, 9, Direction.SOUTH);
        for (int x = 5; x <= 21; x++)
        {
            for (int h = 1; h <= NAVE_EAVE; h++)
            {
                if (x == 5 || x == 21 || h > 1)
                {
                    k.set(x, h, 9, k.stone(x, h, 9));
                }
            }
        }
        Gothique.cutOpening(arch, 8, 11, k.y(1), k.y(12), 0, 0);
        Gothique.archRing(new Gothique.Wall(k.c, true, 10, Direction.SOUTH), 8, 11, k.y(1), k.y(12), 0, 1, Palettes.PIERRE_CHAINE);

        // Vault: a pointed shell two blocks thick, with a rib under it at each pier
        for (int x = 6; x <= 20; x++)
        {
            final int top = SPRING + Gothique.og(15, x - 6);
            for (int z = 10; z <= 23; z++)
            {
                k.set(x, top, z, k.stone(x, top, z));
                k.set(x, top + 1, z, k.stone(x, top + 1, z));
            }
            for (final int z : new int[] {14, 19})
            {
                k.set(x, top - 1, z, Palettes.PIERRE_CHAINE.get());
            }
        }
        k.set(13, SPRING + Gothique.og(15, 7) - 2, 14, EgliseMats.RUNIQUE.get());
        k.set(13, SPRING + Gothique.og(15, 7) - 2, 19, EgliseMats.RUNIQUE.get());
        final int apex = SPRING + Gothique.og(15, 7);
        for (final int z : new int[] {12, 17, 22})
        {
            k.chandelier(13, apex, z, 4);
        }
        // A roof over it all in slate (Q13), a crest on the ridge
        Brush.roof(k.c, 5, 9, 21, 24, k.y(NAVE_EAVE), Brush.RoofKind.PIGNON_Z, 1, 1, EgliseMats.TOIT, Palettes.PIERRE);
        final Mat vane = Mat.kit("girouette", Blocks.LIGHTNING_ROD);
        k.setIfAir(13, NAVE_EAVE + 10, 12, vane.get());
        k.setIfAir(13, NAVE_EAVE + 10, 20, Blocks.LIGHTNING_ROD.defaultBlockState());
    }

    // --- aisles ------------------------------------------------------------------------------------------------

    private static void aisles(final Ctx k)
    {
        for (final int side : new int[] {0, 1})
        {
            final int outer = side == 0 ? 1 : 25;
            final int inner0 = side == 0 ? 2 : 22;
            final int inner1 = side == 0 ? 4 : 24;
            final Direction climb = side == 0 ? Direction.EAST : Direction.WEST;
            final int edge = side == 0 ? 0 : 26;
            for (int z = 9; z <= 40; z++)
            {
                // The outer wall, with its windows
                final boolean pier = (z - 9) % 5 == 0;
                final int bay = (z - 9) / 5;
                final int i = (z - 9) % 5 - 1;
                for (int h = 1; h <= AISLE_TOP; h++)
                {
                    BlockState s = k.stone(outer, h, z);
                    if (!pier && z <= 38 && i >= 1 && i <= 2 && h >= 3 && h <= 8)
                    {
                        s = glass(bay, side + 1).get();
                    }
                    else if (h == 1)
                    {
                        s = Palettes.PIERRE_USEE.get();
                    }
                    k.set(outer, h, z, s);
                }
                // End walls
                if (z == 9 || z == 40)
                {
                    for (int x = Math.min(inner0, inner1); x <= Math.max(inner0, inner1); x++)
                    {
                        for (int h = 1; h <= AISLE_TOP - 1; h++)
                        {
                            k.set(x, h, z, k.stone(x, h, z));
                        }
                    }
                }
                else
                {
                    k.air(Math.min(inner0, inner1), 1, z, Math.max(inner0, inner1), AISLE_TOP - 1, z);
                }
                // The lean-to roof climbs toward the nave; solid under it
                for (int step = 0; step <= 4; step++)
                {
                    final int x = side == 0 ? step : 26 - step;
                    final int h = AISLE_TOP + 1 + step;
                    k.set(x, h, z, EgliseMats.TOIT.stairs().stairs(climb, false));
                    k.c.roof(x, k.y(h), z);
                    if (step >= 1)
                    {
                        for (int fill = AISLE_TOP; fill < h; fill++)
                        {
                            k.set(x, fill, z, k.stone(x, fill, z));
                        }
                    }
                    else
                    {
                        k.set(x, h - 1, z, EgliseMats.TOIT.stairs().stairs(climb.getOpposite(), true));
                    }
                }
                // Aisle floor
                for (int x = Math.min(inner0, inner1); x <= Math.max(inner0, inner1); x++)
                {
                    k.set(x, 0, z, floorTile(x, z));
                }
            }
            // The wall of the aisle's end gets its own little window and a lantern at the corner
            final Gothique.Wall front = new Gothique.Wall(k.c, true, 40, Direction.SOUTH);
            final int wu = side == 0 ? 3 : 23;
            Gothique.cutOpening(front, wu - 1, 3, k.y(3), k.y(7), 0, 0);
            Gothique.fillOpening(front, wu - 1, 3, k.y(3), k.y(7), 0, glass(2, side));
            Gothique.archRing(front, wu - 1, 3, k.y(3), k.y(7), 0, 1, Palettes.PIERRE_CHAINE);
            // Banners on the tower's wall, candles on the floor
            for (final int z : new int[] {27, 32, 37})
            {
                final int x = side == 0 ? 4 : 22;
                k.set(x, 6, z, EgliseMats.BANNIERE_GRANDE.facing(side == 0 ? Direction.WEST : Direction.EAST));
                k.set(x, 1, z, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
            }
            // Chapel altars at the far end of each aisle
            final int ax = side == 0 ? 3 : 23;
            k.set(ax, 1, 38, Blocks.QUARTZ_BLOCK.defaultBlockState());
            k.set(ax, 2, 38, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4).setValue(CandleBlock.LIT, true));
            k.chandelier(ax, AISLE_TOP, 31, 2);
            k.chandelier(ax, AISLE_TOP, 22, 2);
            k.chandelier(ax, AISLE_TOP, 13, 2);
            // Outside, against the wall: a flower bed per bay
            for (int b = 0; b < 6; b++)
            {
                final int z = 11 + b * 5;
                k.set(edge, 0, z, Blocks.MOSS_BLOCK.defaultBlockState());
                k.set(edge, 0, z + 1, Blocks.MOSS_BLOCK.defaultBlockState());
                k.set(edge, 1, z, Brush.flower(k.seed, edge, 1, z));
                k.set(edge, 1, z + 1, Brush.flower(k.seed + 1, edge, 1, z + 1));
                k.set(edge, 1, z + 2, Palettes.HAIE.get());
                k.set(edge, 0, z + 2, Blocks.DIRT.defaultBlockState());
            }
        }
    }

    // --- buttresses ----------------------------------------------------------------------------------------------

    private static void buttresses(final Ctx k)
    {
        for (final int side : new int[] {0, 1})
        {
            for (final int z : PIERS_Z)
            {
                final boolean flying = z <= 24;
                final int top = flying ? 16 : 13;
                for (int step = 0; step <= 1; step++)
                {
                    final int x = side == 0 ? step : 26 - step;
                    for (int h = 1; h <= top; h++)
                    {
                        k.set(x, h, z, k.stone(x, h, z));
                    }
                }
                final int ex = side == 0 ? 0 : 26;
                // Stepped, weathered shoulder
                k.set(ex, top + 1, z, Ctx.STONE_SLAB.get());
                if (flying)
                {
                    k.set(ex, top + 1, z, k.stone(ex, top + 1, z));
                    k.set(ex, top + 2, z, Ctx.STONE_WALL.get());
                    k.set(ex, top + 3, z, Ctx.STONE_WALL.get());
                    k.set(ex, top + 4, z, Palettes.LANTERNE.get());
                    // The arch leaning on the nave wall: a ramp of stone with a stair on top
                    final Direction climb = side == 0 ? Direction.EAST : Direction.WEST;
                    for (int step = 1; step <= 4; step++)
                    {
                        final int x = side == 0 ? step : 26 - step;
                        k.set(x, 15 + step, z, k.stone(x, 15 + step, z));
                        k.set(x, 16 + step, z, Ctx.STONE_STAIRS.stairs(climb, false));
                    }
                }
                else
                {
                    k.set(ex, top + 1, z, Ctx.STONE_WALL.get());
                    k.set(ex, top + 2, z, Palettes.LANTERNE.get());
                }
            }
        }
    }

    // --- interior ------------------------------------------------------------------------------------------------

    private static void interior(final Ctx k)
    {
        // A red carpet from the door to the choir, edged with gold
        for (int z = 10; z <= 38; z++)
        {
            k.set(13, 1, z, Blocks.RED_CARPET.defaultBlockState());
            k.set(12, 1, z, Blocks.YELLOW_CARPET.defaultBlockState());
            k.set(14, 1, z, Blocks.YELLOW_CARPET.defaultBlockState());
        }
        for (int z = 6; z <= 9; z++)
        {
            k.set(13, z <= 5 ? 2 : 1, z, Blocks.RED_CARPET.defaultBlockState());
        }
        // Pews, four seats wide on each side, facing the altar
        final Mat pew = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
        for (int z = 11; z <= 22; z += 2)
        {
            if (z == 13 || z == 19)
            {
                continue;
            }
            for (int x = 7; x <= 10; x++)
            {
                k.set(x, 1, z, pew.facing(Direction.NORTH));
                k.set(26 - x, 1, z, pew.facing(Direction.NORTH));
            }
        }
        // The saints: an armoured statue at the foot of each inner pier, a candle at its feet
        final Mat statue = Mat.kit("mannequin_armure", Blocks.POLISHED_ANDESITE);
        for (final int z : new int[] {14, 19})
        {
            k.set(7, 1, z, statue.facing(Direction.EAST));
            k.set(19, 1, z, statue.facing(Direction.WEST));
            k.set(7, 1, z + 1, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
            k.set(19, 1, z + 1, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        }
        // Candle stands along the nave
        for (final int z : new int[] {12, 17, 22})
        {
            for (final int x : new int[] {7, 19})
            {
                k.set(x, 1, z - 1, Blocks.IRON_BARS.defaultBlockState());
                k.set(x, 2, z - 1, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
            }
        }
    }

    // --- the steps and the front ------------------------------------------------------------------------------------

    private static void perron(final Ctx k)
    {
        final int low = Math.min(k.site.ground(13, 44), k.g);
        // Three rows of steps down from the doorstep, one block each, as low as the ground in front goes; the paving
        // above them is taken away so the way really goes down
        for (int z = 41; z <= 43; z++)
        {
            final int level = Math.max(low, k.g - (z - 40));
            final int hl = level - k.g;
            for (int x = 8; x <= 18; x++)
            {
                for (int h = low - k.g - 2; h < hl; h++)
                {
                    k.set(x, h, z, k.stone(x, h, z));
                }
                for (int h = hl + 1; h <= 0; h++)
                {
                    k.set(x, h, z, Blocks.AIR.defaultBlockState());
                }
                k.set(x, hl, z, Ctx.STONE_STAIRS.stairs(Direction.NORTH, false));
            }
        }
        // A low wall along the edge of the forecourt on either side of the steps
        for (final int x : new int[] {4, 5, 6, 20, 21, 22})
        {
            k.set(x, 1, 43, Ctx.STONE_WALL.get());
        }
        for (final int x : new int[] {7, 19})
        {
            k.set(x, 0, 41, k.stone(x, 0, 41));
            k.set(x, 1, 41, Ctx.STONE_WALL.get());
            k.set(x, 2, 41, Ctx.STONE_WALL.get());
            k.set(x, 3, 41, Palettes.LANTERNE.get());
        }
        // Flowers and benches on the forecourt either side of the steps, banners beside the door
        final Mat bench = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
        for (final int x : new int[] {5, 6, 20, 21})
        {
            k.set(x, 1, 41, Palettes.JARDINIERE.facing(Direction.SOUTH));
        }
        k.set(5, 1, 43, bench.facing(Direction.NORTH));
        k.set(5, 1, 42, Palettes.JARDINIERE.facing(Direction.SOUTH));
        k.set(6, 1, 42, bench.facing(Direction.EAST));
        // Small banners: between the colonnettes and the portal's mouldings a great one would not fit
        final Mat banner = Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
        for (final int x : new int[] {9, 17})
        {
            k.set(x, 7, 41, banner.facing(Direction.SOUTH));
        }
        k.site.animal(10, k.g + 1, 41, "minecraft:cat", "chat-parvis");
        // A pedlar sets up on the east side of the steps, his counter in front of him, a barrel and a crate beside it
        k.set(21, 1, 43, Mat.kit("etal_marche", Blocks.OAK_SLAB).facing(Direction.SOUTH));
        k.set(20, 1, 43, Mat.kit("etal_marche", Blocks.OAK_SLAB).facing(Direction.SOUTH));
        k.set(22, 1, 42, Mat.kit("caisse_marchandises_pommes", Blocks.BARREL).get());
        k.set(22, 1, 41, Mat.kit("tonneau_couche", Blocks.BARREL).facing(Direction.SOUTH));
        k.site.vendor(21, k.g + 1, 42, Direction.SOUTH, "colporteur");
        // Portal swirls floating over the steps: the way to the portal hall (concept 15). The portal at the top of the
        // steps is the building's only door, nothing stands before it
        for (final int[] f : new int[][] {{9, 42}, {13, 41}, {17, 42}})
        {
            k.set(f[0], 1, f[1], EgliseMats.foyerPortail());
        }
        // Worshippers on the forecourt, a priest at the door
        Spots.figurant(k.site, 13, k.g + 1, 44, Direction.NORTH, "pretre", "parvis");
        Spots.figurant(k.site, 9, k.g + 1, 45, Direction.NORTH, "passante", "parvis-1");
        Spots.figurant(k.site, 17, k.g + 1, 45, Direction.NORTH, "bourgeois", "parvis-2");
    }

    // --- garden --------------------------------------------------------------------------------------------------------

    private static void garden(final Ctx k)
    {
        // Behind the apse and in the corners: grass, a hedge along the back, flower beds
        for (int x = 0; x < k.site.width(); x++)
        {
            for (int z = 0; z <= 40; z++)
            {
                if (inBuilding(x, z) || (x == 0 || x == 26) && z >= 9)
                {
                    continue;
                }
                final double n = Brush.noise(k.seed + 11, x, 3, z);
                if (z == 0)
                {
                    k.set(x, 1, z, Palettes.HAIE.get());
                }
                else if (n < 0.28)
                {
                    k.set(x, 1, z, Brush.flower(k.seed, x, 1, z));
                }
                else if (n < 0.34)
                {
                    k.set(x, 1, z, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3));
                }
            }
        }
        tree(k, 3, 7, 5);
        tree(k, 23, 7, 6);
        final Mat bench = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
        k.set(4, 1, 7, bench.facing(Direction.WEST));
        k.set(22, 1, 7, bench.facing(Direction.EAST));
        k.set(2, 1, 8, Palettes.LANTERNE.get());
        k.set(24, 1, 8, Palettes.LANTERNE.get());
        k.set(2, 0, 8, Palettes.PIERRE.get());
        k.set(24, 0, 8, Palettes.PIERRE.get());
        k.site.animal(5, k.g + 1, 7, "minecraft:cat", "chat-jardin");
        // A stone basin in each back corner, with a spout: birds' bath and a lily
        for (final int cx : new int[] {2, 24})
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    final boolean rim = dx != 0 || dz != 0;
                    k.set(cx + dx, 0, 3 + dz, rim ? Palettes.PIERRE.get() : Blocks.WATER.defaultBlockState());
                    if (rim)
                    {
                        k.set(cx + dx, 1, 3 + dz, Ctx.STONE_SLAB.get());
                    }
                }
            }
            k.set(cx, 1, 3, Blocks.LILY_PAD.defaultBlockState());
        }
    }

    /**
     * A cherry tree: a bent trunk and a round crown of pink leaves that stay.
     */
    private static void tree(final Ctx k, final int x, final int z, final int height)
    {
        for (int h = 1; h <= height; h++)
        {
            k.set(x, h, z, Blocks.CHERRY_LOG.defaultBlockState());
        }
        final BlockState leaves = Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int dx = -3; dx <= 3; dx++)
        {
            for (int dz = -3; dz <= 3; dz++)
            {
                for (int dh = -1; dh <= 3; dh++)
                {
                    final double d = Math.hypot(Math.hypot(dx, dz), dh * 1.3);
                    if (d <= 3.0 && k.c.isAir(x + dx, k.y(height + dh), z + dz))
                    {
                        k.set(x + dx, height + dh, z + dz, leaves);
                    }
                }
            }
        }
    }
}
