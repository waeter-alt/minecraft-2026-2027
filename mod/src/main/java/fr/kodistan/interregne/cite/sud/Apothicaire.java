package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.inDisk;
import static fr.kodistan.interregne.cite.sud.Bati.onRing;
import static fr.kodistan.interregne.cite.sud.Bati.outward;
import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The apothecary (n° 21): a mushroom house. A round cream stem with two storeys under a great red cap spotted with white,
 * a giant jar over the door, little mushrooms and herb beds in the yard. Inside, the shop (brewing stands anyone may use,
 * cauldrons, bundles of dried herbs, the apothecary behind his counter, a cat) and, upstairs, the laboratory.
 * <p>
 * Plot frame: 18 × 18, the stem on the cell (9, 9), the door toward +z.
 */
public final class Apothicaire implements CiteStructure
{
    public static final String ID = "sud_apothicaire";

    private static final int    C  = 9;
    private static final double RS = 6.5;
    private static final double RC = 8.5;
    private static final int    H  = 5;

    @Override
    public int clearHeight()
    {
        return 32;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("champignon", 18, 18, 21));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(C, C);
        final int f1 = yg + 5;
        final int ceil = yg + 9;
        final Palette p = Palettes.COLOMBAGES;

        yard(c, site, yg, seed);

        // The stem: stone skirt, cream plaster, brown ribs, a beam at each floor
        for (int x = 0; x < 18; x++)
        {
            for (int z = 0; z < 18; z++)
            {
                if (!onRing(x, z, C, C, RS))
                {
                    continue;
                }
                final boolean rib = isRib(x, z);
                for (int y = yg + 1; y <= ceil - 1; y++)
                {
                    if (y <= yg + 1)
                    {
                        c.set(x, y, z, Brush.noise(seed, x, y, z) < 0.3 ? p.baseAlt().get() : p.base().get());
                    }
                    else if (y == f1 || y == ceil - 1)
                    {
                        c.set(x, y, z, st(Blocks.STRIPPED_DARK_OAK_WOOD));
                    }
                    else if (rib)
                    {
                        c.set(x, y, z, st(Blocks.STRIPPED_SPRUCE_WOOD));
                    }
                    else
                    {
                        c.set(x, y, z, p.plaster().get());
                    }
                }
            }
        }
        // Floors and the gill-coloured underside of the cap, which is also the upper room's ceiling
        for (int x = 0; x < 18; x++)
        {
            for (int z = 0; z < 18; z++)
            {
                if (inDisk(x, z, C, C, RS - 1))
                {
                    c.set(x, yg, z, Bati.PAVE_PLACE.get());
                    c.set(x, f1, z, st(Blocks.SPRUCE_PLANKS));
                }
                if (inDisk(x, z, C, C, RC))
                {
                    final double d = Math.hypot(x - C, z - C);
                    c.set(x, ceil, z, Brush.noise(seed, x, ceil, z) < 0.12 && d > RS ? st(Blocks.SHROOMLIGHT) : st(Blocks.MUSHROOM_STEM));
                }
            }
        }
        cap(c, ceil, seed);
        // Lanterns hung under the brim, all the way round
        for (int deg = 0; deg < 360; deg += 30)
        {
            final int[] cell = Bati.polar(C, C, deg + 15, RC - 1.0);
            if (c.isAir(cell[0], ceil - 1, cell[1]) && inDisk(cell[0], cell[1], C, C, RC) && !inDisk(cell[0], cell[1], C, C, RS + 0.3))
            {
                c.set(cell[0], ceil - 1, cell[1], Bati.lantern(Blocks.LANTERN, true));
            }
        }

        // Door, with its arch; the giant jar over it
        Brush.door(c, C, yg + 1, C + 6, Direction.SOUTH, p.door(), false);
        for (int x = C - 1; x <= C + 1; x++)
        {
            c.set(x, yg + 3, C + 6, Bati.stairs(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, true));
        }
        c.set(C - 1, yg + 1, C + 6, st(Blocks.STONE_BRICKS));
        c.set(C + 1, yg + 1, C + 6, st(Blocks.STONE_BRICKS));
        c.set(C - 1, yg + 2, C + 6, st(Blocks.STONE_BRICKS));
        c.set(C + 1, yg + 2, C + 6, st(Blocks.STONE_BRICKS));
        Devanture.put(c, C, yg + 4, C + 7, Direction.SOUTH, "apothicaire");
        Bati.kit(c, C - 4, yg + 1, C + 7, Direction.SOUTH, "pot_geant", Blocks.DECORATED_POT);
        Bati.kit(c, C + 4, yg + 1, C + 7, Direction.SOUTH, "pot_geant", Blocks.DECORATED_POT);
        Bati.ramp(c, site, C - 2, C + 2, yg, seed);

        windows(c, yg, f1, ceil, p);
        interiorShop(c, site, yg, f1, seed);
        interiorLab(c, f1, ceil, seed);
        Brush.flight(c, C - 3, C - 4, yg, f1, Direction.EAST, Mat.of(Blocks.SPRUCE_STAIRS));

        // Smoking chimney of the still, through the cap at the back
        for (int y = ceil; y <= ceil + H + 2; y++)
        {
            c.set(C - 3, y, C - 4, y <= ceil ? st(Blocks.STONE_BRICKS) : Palettes.CHEMINEE.get());
        }
        c.set(C - 3, ceil + H + 3, C - 4, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                         .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));

        // The plot's gate on its edge, where the logical plan declares the door (the building stands back behind its yard)
        if (Portail.declared(site))
        {
            Portail.gate(site, c, Bati.near(C, Portail.declaredX(site)), 1, yg, p.door(), st(Blocks.STONE_BRICKS), Bati.PAVE_A.get(), st(Blocks.SPRUCE_FENCE));
        }
    }

    private static boolean isRib(final int x, final int z)
    {
        for (int deg = 0; deg < 360; deg += 30)
        {
            if (Bati.atAngle(x, z, C, C, deg, RS))
            {
                return true;
            }
        }
        return false;
    }

    /** The great red cap: a dome of mushroom blocks over the brim, thick enough that every layer rests on the one below. */
    private static void cap(final Canvas c, final int ceil, final long seed)
    {
        for (int k = 0; k < H; k++)
        {
            final double outer = RC * Math.sqrt(1 - Math.pow(k / (double) H, 2));
            final double next = RC * Math.sqrt(1 - Math.pow((k + 1) / (double) H, 2));
            for (int x = 0; x < 18; x++)
            {
                for (int z = 0; z < 18; z++)
                {
                    final boolean last = k == H - 1;
                    if (inDisk(x, z, C, C, outer) && (last || !inDisk(x, z, C, C, next - 1.0)))
                    {
                        // A few big pale spots on the outside of the dome, on top of the pores the block already has
                        final boolean spot = Brush.noise(seed + 5, x / 3, k / 2, z / 3) < 0.16 && Brush.noise(seed, x, k, z) < 0.7 && !inDisk(x, z, C, C, outer - 1.3);
                        c.set(x, ceil + 1 + k, z, spot ? st(Blocks.WHITE_TERRACOTTA) : st(Blocks.RED_MUSHROOM_BLOCK));
                    }
                }
            }
        }
    }

    private static void yard(final Canvas c, final Site site, final int yg, final long seed)
    {
        for (int x = 0; x < 18; x++)
        {
            for (int z = 0; z < 18; z++)
            {
                if (inDisk(x, z, C, C, RC + 0.7))
                {
                    final double n = Brush.noise(seed, x, yg, z);
                    c.set(x, yg, z, n < 0.45 ? Bati.PAVE_A.get() : n < 0.85 ? Bati.PAVE_B.get() : st(Blocks.MOSSY_COBBLESTONE));
                    c.clear(x, yg + 1, z, x, yg + 4, z);
                }
                else
                {
                    // The corners: herb beds under little mushrooms, fenced with low hedges
                    final boolean path = z >= 15 && Math.abs(x - C) <= 2;
                    if (path)
                    {
                        c.set(x, yg, z, Bati.PAVE_A.get());
                        c.clear(x, yg + 1, z, x, yg + 4, z);
                    }
                    else
                    {
                        Bati.flowerPatch(c, x, yg, z, seed);
                        if (Brush.noise(seed + 2, x, yg, z) < 0.2)
                        {
                            c.set(x, yg + 1, z, st(Blocks.FERN));
                        }
                    }
                }
            }
        }
        for (final int[] m : new int[][] {{2, 2}, {15, 2}, {2, 14}, {15, 14}, {1, 8}, {16, 9}})
        {
            smallMushroom(c, m[0], m[1], yg, m[0] % 2 == 0 ? 3 : 2);
        }
    }

    /** A little mushroom: a stem and a cap. */
    private static void smallMushroom(final Canvas c, final int x, final int z, final int yg, final int h)
    {
        for (int y = 1; y <= h; y++)
        {
            c.set(x, yg + y, z, st(Blocks.MUSHROOM_STEM));
        }
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                if (Math.abs(dx) + Math.abs(dz) < 3)
                {
                    c.set(x + dx, yg + h + 1, z + dz, st(Blocks.RED_MUSHROOM_BLOCK));
                }
            }
        }
        c.set(x, yg + h + 2, z, st(Blocks.RED_MUSHROOM_BLOCK));
    }

    private static void windows(final Canvas c, final int yg, final int f1, final int ceil, final Palette p)
    {
        for (int deg = 15; deg < 360; deg += 30)
        {
            if (Math.abs(((deg - 90 + 540) % 360) - 180) < 40)
            {
                continue;
            }
            for (int x = 0; x < 18; x++)
            {
                for (int z = 0; z < 18; z++)
                {
                    if (!onRing(x, z, C, C, RS) || !Bati.atAngle(x, z, C, C, deg, RS))
                    {
                        continue;
                    }
                    final Direction out = outward(x, z, C, C);
                    for (final int base : new int[] {yg + 3, f1 + 2})
                    {
                        c.set(x, base, z, p.window().get());
                        c.set(x, base + 1, z, p.window().get());
                        // A flower box under it, shutters at the sides on the ground floor
                        c.setIfAir(x + out.getStepX(), base - 1, z + out.getStepZ(), Palettes.JARDINIERE.facing(out));
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- Shop (ground floor)

    private static void interiorShop(final Canvas c, final Site site, final int yg, final int f1, final long seed)
    {
        final int y = yg + 1;
        // The counter: planks and slabs, brewing stands and a cat on top, the apothecary behind
        for (int x = 6; x <= 12; x++)
        {
            c.set(x, y, 10, st(Blocks.SPRUCE_PLANKS));
            c.set(x, y + 1, 10, Bati.slab(Blocks.SPRUCE_SLAB, false));
        }
        c.set(6, y + 1, 10, st(Blocks.BREWING_STAND));
        c.set(12, y + 1, 10, Bati.candle(Blocks.GREEN_CANDLE, 3));
        c.set(8, y + 1, 10, st(Blocks.POTTED_FERN));
        site.vendor(C, y, 8, Direction.SOUTH, "apothicaire");
        Spots.figurant(site, C, y, 11, Direction.NORTH, "passante", "client-1");
        site.animal(11, y + 2, 10, "minecraft:cat", "chat");
        // The back wall: shelves of jars (decorated pots), bundles of herbs drying under the ceiling
        for (int x = 6; x <= 12; x++)
        {
            if (inDisk(x, 4, C, C, RS - 1.2))
            {
                c.set(x, y, 4, st(Blocks.BOOKSHELF));
                c.set(x, y + 1, 4, x % 2 == 0 ? st(Blocks.DECORATED_POT) : st(Blocks.FLOWER_POT));
                c.set(x, y + 2, 4, st(Blocks.BOOKSHELF));
            }
        }
        for (final int[] h : new int[][] {{7, 7}, {11, 7}, {5, 9}, {13, 9}, {9, 6}, {9, 12}, {6, 12}, {12, 12}, {8, 14}, {10, 14}})
        {
            c.set(h[0], f1 - 1, h[1], st(Blocks.HANGING_ROOTS));
        }
        for (final int[] l : new int[][] {{7, 11}, {11, 11}})
        {
            c.set(l[0], f1, l[1], st(Blocks.SHROOMLIGHT));
        }
        // The stills, free to use: three brewing stands on barrels along the east wall, a cauldron to fill from
        for (int z = 7; z <= 11; z += 2)
        {
            c.set(13, y, z, st(Blocks.BARREL).setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.WEST));
            c.set(13, y + 1, z, st(Blocks.BREWING_STAND));
        }
        c.set(13, y, 12, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        // The west side: composter, barrels of ingredients, a pot of water
        c.set(4, y, 7, st(Blocks.COMPOSTER));
        c.set(4, y, 9, st(Blocks.BARREL).setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.EAST));
        c.set(4, y + 1, 9, st(Blocks.POTTED_RED_MUSHROOM));
        c.set(4, y, 11, st(Blocks.BARREL).setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.EAST));
        c.set(4, y, 12, st(Blocks.CAULDRON));
        // Moss rug in front of the counter, a bench
        for (int x = 7; x <= 11; x++)
        {
            for (int z = 12; z <= 13; z++)
            {
                if (inDisk(x, z, C, C, RS - 1.5))
                {
                    c.set(x, y, z, st(Blocks.MOSS_CARPET));
                }
            }
        }
        c.set(C, y, 14, st(Blocks.AIR));
        Bati.hangLamp(c, C, yg + 3, 9, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 5, yg + 3, 9, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 13, yg + 3, 6, 1, Blocks.LANTERN);
    }

    // ---------------------------------------------------------------- Laboratory (upstairs)

    private static void interiorLab(final Canvas c, final int f1, final int ceil, final long seed)
    {
        final int y = f1 + 1;
        // Alchemist's table: stands, a cauldron, a lectern with the recipe book
        for (int x = 10; x <= 13; x++)
        {
            c.set(x, y, 8, st(Blocks.SPRUCE_PLANKS));
            c.set(x, y + 1, 8, x % 2 == 0 ? st(Blocks.BREWING_STAND) : Bati.candle(Blocks.PURPLE_CANDLE, 2));
        }
        c.set(13, y, 11, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        c.set(12, y, 11, st(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.WEST));
        c.set(4, y, 9, st(Blocks.FURNACE).setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.EAST));
        c.set(4, y, 11, st(Blocks.SMOKER).setValue(net.minecraft.world.level.block.SmokerBlock.FACING, Direction.EAST));
        for (int z = 6; z <= 12; z += 2)
        {
            c.setIfAir(3, y, z, st(Blocks.BOOKSHELF));
            c.setIfAir(3, y + 1, z, st(Blocks.BOOKSHELF));
        }
        // A cot under the window: wool and a pillow
        c.set(9, y, 13, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        c.set(9, y, 12, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        for (final int[] h : new int[][] {{6, 7}, {12, 10}, {8, 12}, {10, 13}, {7, 9}})
        {
            c.set(h[0], ceil - 1, h[1], st(Blocks.HANGING_ROOTS));
        }
        Bati.hangLamp(c, 8, f1 + 5, 8, 1, Blocks.LANTERN);
        c.set(6, f1 + 4, 14, st(Blocks.AIR));
    }
}
