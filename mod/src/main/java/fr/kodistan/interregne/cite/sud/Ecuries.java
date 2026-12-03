package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The stables (n° 13): a long timber hall with its door on the street. Inside, an entrance lobby where the stable-master
 * sells the horses, then a straw-floored aisle between ten boxes: five with a horse each (the ones on sale), the others a
 * tack room, a hay store, the farrier's corner, a foal's box and the feed store. Beside the hall, two fenced paddocks with
 * grazing horses, a tree, a trough and jumps; in front, a forecourt with hitching rails, a trough, a hay cart and a
 * horseshoe sign.
 * <p>
 * Plot frame: 24 × 36, the hall in the middle (x 6…18, z 1…27), the street at z = 35.
 */
public final class Ecuries implements CiteStructure
{
    public static final String ID = "sud_ecuries";

    private static final int X0 = 6;
    private static final int X1 = 18;
    private static final int ZB = 1;
    private static final int ZF = 27;

    @Override
    public int clearHeight()
    {
        return 24;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("ecuries", 24, 36, 13));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(12, 35);
        final int f1 = yg + 6;
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.TUILE_ROUGE).withPlaster(Palettes.CREPI_OCRE).withTimber(Palettes.COLOMBAGE_BRUN)
                            .withShutter(Palettes.VOLET_ROUGE);

        Bati.yard(c, 0, 0, 23, 35, yg, seed);
        grounds(c, yg, seed);

        // Hall: stone foot, timber walls, loft floor, long gable roof
        c.fill(X0, yg, ZB, X1, yg, ZF, p.base().get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.stoneWall(c, w[0], w[1], w[2], w[3], yg + 1, yg + 2, p, seed);
            Brush.timberWall(c, w[0], w[1], w[2], w[3], yg + 3, f1, w[1] == w[3] ? Timber.CHEVRONS : Timber.POTEAUX, p);
        }
        c.fill(X0 + 1, f1, ZB + 1, X1 - 1, f1, ZF - 1, p.floor().get());
        for (int x = X0 + 1; x < X1; x++)
        {
            for (int z = ZB + 1; z < ZF; z++)
            {
                final boolean aisle = x >= 11 && x <= 13;
                c.set(x, yg, z, aisle ? (Brush.noise(seed, x, yg, z) < 0.5 ? Bati.PAVE_A.get() : Bati.PAVE_B.get()) : st(z >= 22 ? Blocks.SPRUCE_PLANKS : Blocks.COARSE_DIRT));
            }
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);

        // Roof, the gable on the street with a hay-loft door and a hoist
        Brush.roof(c, X0, ZB, X1, ZF, f1, RoofKind.PIGNON_Z, 1, 1, p.roof(), p.plaster());
        loftDoor(c, f1, p);

        // Door on the street, flanked by lanterns; the horseshoe sign over it
        Brush.door(c, 12, yg + 1, ZF, Direction.SOUTH, p.door(), true);
        Brush.door(c, 13, yg + 1, ZF, Direction.SOUTH, p.door(), false);
        c.set(12, yg + 3, ZF, st(Blocks.SPRUCE_PLANKS));
        c.set(13, yg + 3, ZF, st(Blocks.SPRUCE_PLANKS));
        Brush.wallLantern(c, 10, yg + 3, ZF, Direction.SOUTH, p);
        Brush.wallLantern(c, 15, yg + 3, ZF, Direction.SOUTH, p);
        Devanture.put(c, 12, yg + 4, ZF + 1, Direction.SOUTH, "ecuries");
        // Windows high on the flanks, for the boxes
        for (final int z : new int[] {4, 8, 12, 16, 20, 25})
        {
            Brush.window(c, X0, yg + 3, z, 1, 2, Direction.WEST, p, true, false);
            Brush.window(c, X1, yg + 3, z, 1, 2, Direction.EAST, p, true, false);
        }
        // Cupola on the ridge: a small louvred box with its own roof and a weathervane
        cupola(c, f1, p);

        boxes(c, site, yg, f1, p, seed);
        lobby(c, site, yg, f1, p, seed);
        paddocks(c, site, yg, seed);
        forecourt(c, yg, seed);
        Bati.retain(c, site, yg, seed);
        Bati.ramp(c, site, 11, 14, yg, seed);
        // The plot's gate on its edge, where the logical plan declares the door (the building stands back behind its yard)
        if (Portail.declared(site))
        {
            Portail.gate(site, c, Bati.near(12, Portail.declaredX(site)), 2, yg, p.door(), p.timber().axis(Direction.Axis.Y), Bati.PAVE_A.get(), st(Blocks.SPRUCE_FENCE));
        }
    }

    private static void grounds(final Canvas c, final int yg, final long seed)
    {
        // Grass in the paddocks beside the hall, the back, and along the street edge
        for (int x = 0; x < 24; x++)
        {
            for (int z = 0; z < 36; z++)
            {
                final boolean paddock = z <= ZF && (x < X0 || x > X1);
                final boolean back = z < ZB + 1 && (x < X0 || x > X1);
                if (paddock || back)
                {
                    c.set(x, yg, z, st(Blocks.GRASS_BLOCK));
                    final double n = Brush.noise(seed, x, yg, z);
                    if (n < 0.12)
                    {
                        c.set(x, yg + 1, z, Brush.flower(seed, x, yg, z));
                    }
                    else if (n < 0.35)
                    {
                        c.set(x, yg + 1, z, st(Blocks.SHORT_GRASS));
                    }
                }
            }
        }
    }

    private static void loftDoor(final Canvas c, final int f1, final Palette p)
    {
        // A square opening in the gable plaster, shutters either side, a beam and a pulley, hay inside
        for (int dx = 0; dx < 2; dx++)
        {
            for (int dy = 0; dy < 2; dy++)
            {
                c.set(12 + dx, f1 + 2 + dy, ZF, st(Blocks.AIR));
            }
        }
        for (final int x : new int[] {11, 14})
        {
            c.set(x, f1 + 2, ZF + 1, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, true, false));
            c.set(x, f1 + 3, ZF + 1, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, true, false));
        }
        for (int z = ZF; z <= ZF + 2; z++)
        {
            c.set(12, f1 + 5, z, st(Blocks.DARK_OAK_FENCE));
        }
        c.set(12, f1 + 4, ZF + 2, Bati.chain());
        c.set(12, f1 + 3, ZF + 2, st(Blocks.HAY_BLOCK));
        c.set(12, f1 + 1, ZF - 1, st(Blocks.HAY_BLOCK));
        c.set(13, f1 + 1, ZF - 1, st(Blocks.HAY_BLOCK));
        c.set(12, f1 + 1, ZF - 2, st(Blocks.HAY_BLOCK));
        c.set(12, f1 + 2, ZF - 1, st(Blocks.HAY_BLOCK));
        // The roof stairs next to the loft door must not be eaten: nothing else is cleared here
    }

    private static void cupola(final Canvas c, final int f1, final Palette p)
    {
        final int y = f1 + 8;
        int ridge = y;
        while (ridge > f1 && c.isAir(12, ridge, 14))
        {
            ridge--;
        }
        // The ridge course is a slab or a stair pair at x = 12/13 : build the cupola from the block above it
        final int base = ridge + 1;
        for (int x = 11; x <= 14; x++)
        {
            for (int z = 13; z <= 16; z++)
            {
                if (x == 11 || x == 14 || z == 13 || z == 16)
                {
                    for (int yy = base; yy <= base + 2; yy++)
                    {
                        c.set(x, yy, z, yy == base + 1 && x != 11 && x != 14 && (z == 13 || z == 16) ? st(Blocks.OAK_TRAPDOOR) : p.plaster().get());
                    }
                }
            }
        }
        for (int x = 11; x <= 14; x++)
        {
            c.set(x, base + 1, 13, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.NORTH, true, false));
            c.set(x, base + 1, 16, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, true, false));
        }
        final int top = Brush.roof(c, 11, 13, 14, 16, base + 3, RoofKind.CROUPE, 0, 1, p.roof(), null);
        c.set(12, top + 1, 14, st(Blocks.DARK_OAK_FENCE));
        c.set(12, top + 2, 14, Bati.GIROUETTE.get());
        c.set(12, base + 2, 14, st(Blocks.BELL).setValue(net.minecraft.world.level.block.BellBlock.ATTACHMENT, net.minecraft.world.level.block.state.properties.BellAttachType.CEILING));
        c.set(12, base + 3, 14, st(Blocks.SPRUCE_PLANKS));
    }

    // ---------------------------------------------------------------- Boxes

    private static void boxes(final Canvas c, final Site site, final int yg, final int f1, final Palette p, final long seed)
    {
        final int y = yg + 1;
        final int[] centres = {4, 8, 12, 16, 20};
        // Partitions across each side, with a post at each, planks to waist height and a fence above
        for (final int z : new int[] {2, 6, 10, 14, 18, 22})
        {
            for (int x = X0 + 1; x <= 9; x++)
            {
                partition(c, x, z, y);
            }
            for (int x = 15; x <= X1 - 1; x++)
            {
                partition(c, x, z, y);
            }
            for (final int x : new int[] {10, 14})
            {
                for (int yy = y; yy <= y + 3; yy++)
                {
                    c.set(x, yy, z, p.timber().axis(Direction.Axis.Y));
                }
            }
        }
        // Front of each box on the aisle: a low planked wall with a gate
        for (final int zc : centres)
        {
            for (final int x : new int[] {10, 14})
            {
                for (int z = zc - 1; z <= zc + 1; z++)
                {
                    c.set(x, y, z, st(Blocks.SPRUCE_PLANKS));
                    c.set(x, y + 1, z, z == zc ? st(Blocks.AIR) : st(Blocks.SPRUCE_FENCE));
                }
                c.set(x, y, zc, st(Blocks.AIR));
                c.set(x, y, zc, st(Blocks.SPRUCE_FENCE_GATE).setValue(FenceGateBlock.FACING, Direction.EAST).setValue(FenceGateBlock.OPEN, false));
                // A lantern on the post, name plate (a sign on the wall) over the gate
                c.set(x, y + 2, zc, st(Blocks.AIR));
            }
            Bati.hangLamp(c, 12, f1 - 3, zc, 2, Blocks.LANTERN);
            // West box: a horse on sale, hay, a manger and water
            c.set(X0 + 1, y, zc - 1, st(Blocks.HAY_BLOCK));
            c.set(X0 + 1, y + 1, zc - 1, st(Blocks.HAY_BLOCK));
            c.set(X0 + 1, y, zc + 1, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            c.set(X0 + 1, y, zc, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.EAST, false, false));
            site.animal(8, y, zc, "minecraft:horse", "cheval-" + zc);
            // The box's own back door onto the paddock
            Brush.door(c, X0, y, zc, Direction.WEST, p.door(), false);
        }
        // East side: tack room, hay store, farrier, foal, feed store
        // Tack room
        c.set(X1 - 1, y, 3, st(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.WEST));
        c.set(X1 - 1, y, 5, st(Blocks.CARTOGRAPHY_TABLE));
        c.set(16, y, 3, st(Blocks.CHEST).setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        for (int z = 3; z <= 5; z++)
        {
            c.set(X1 - 1, y + 3, z, st(Blocks.CHAIN).setValue(net.minecraft.world.level.block.ChainBlock.AXIS, Direction.Axis.Y));
        }
        c.set(X1 - 1, y + 1, 4, Bati.stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST, false));
        c.set(X1 - 1, y, 4, st(Blocks.SPRUCE_FENCE));
        // Hay store
        for (int x = 15; x <= X1 - 1; x++)
        {
            for (int z = 7; z <= 9; z++)
            {
                for (int h = 0; h < (x + z) % 3 + 1; h++)
                {
                    c.set(x, y + h, z, st(Blocks.HAY_BLOCK));
                }
            }
        }
        // Farrier's corner
        c.set(X1 - 1, y, 11, st(Blocks.ANVIL).setValue(net.minecraft.world.level.block.AnvilBlock.FACING, Direction.SOUTH));
        c.set(X1 - 1, y, 12, st(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,
          net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        c.set(X1 - 1, y, 13, st(Blocks.FURNACE).setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.WEST));
        c.set(16, y, 11, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        // Foal's box
        site.animal(16, y, 16, "minecraft:donkey", "ane");
        c.set(X1 - 1, y, 15, st(Blocks.HAY_BLOCK));
        c.set(X1 - 1, y, 17, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        // Feed store: barrels, sacks, a composter
        for (final int z : new int[] {19, 20, 21})
        {
            c.set(X1 - 1, y, z, st(Blocks.BARREL));
            c.set(16, y, z, z == 20 ? st(Blocks.COMPOSTER) : st(Blocks.BROWN_WOOL));
        }
        c.set(X1 - 1, y + 1, 20, st(Blocks.BROWN_WOOL));
        // A cat on the hay
        site.animal(15, y + 1, 8, "minecraft:cat", "chat");
        // Lighting the loft's underside
        for (final int z : new int[] {4, 12, 20})
        {
            c.set(8, f1 - 1, z, Bati.lantern(Blocks.LANTERN, true));
            c.set(16, f1 - 1, z, Bati.lantern(Blocks.LANTERN, true));
        }
    }

    private static void partition(final Canvas c, final int x, final int z, final int y)
    {
        c.set(x, y, z, st(Blocks.SPRUCE_PLANKS));
        c.set(x, y + 1, z, st(Blocks.SPRUCE_PLANKS));
        c.set(x, y + 2, z, st(Blocks.SPRUCE_FENCE));
    }

    // ---------------------------------------------------------------- Lobby

    private static void lobby(final Canvas c, final Site site, final int yg, final int f1, final Palette p, final long seed)
    {
        final int y = yg + 1;
        // Counter across the lobby, the stable-master behind it, a ladder to the loft
        for (int x = 10; x <= 14; x++)
        {
            c.set(x, y, 24, st(Blocks.DARK_OAK_PLANKS));
            c.set(x, y + 1, 24, Bati.slab(Blocks.DARK_OAK_SLAB, false));
        }
        c.set(10, y + 1, 24, Bati.candle(Blocks.CANDLE, 2));
        c.set(14, y + 1, 24, st(Blocks.POTTED_RED_TULIP));
        site.vendor(12, y, 23, Direction.SOUTH, "palefrenier");
        Spots.figurant(site, 12, y, 26, Direction.NORTH, "ouvrier", "client-1");
        Spots.figurant(site, 12 + 2, y, 27, Direction.NORTH, "passant", "client-2");
        site.animal(11, y + 2, 24, "minecraft:cat", "chat-comptoir");
        // Tack on the lobby walls: saddles (stairs), bridles (chains), rosettes (banners)
        for (int z = 22; z <= 26; z += 2)
        {
            c.set(X0 + 1, y + 1, z, Bati.stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST, false));
            c.set(X0 + 1, y, z, st(Blocks.SPRUCE_FENCE));
            c.set(X1 - 1, y + 1, z, Bati.stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST, false));
            c.set(X1 - 1, y, z, st(Blocks.SPRUCE_FENCE));
            c.set(X1 - 1, y + 2, z, Bati.face(Blocks.RED_WALL_BANNER, Direction.WEST));
        }
        for (int yy = y; yy <= f1; yy++)
        {
            c.set(X0 + 1, yy, 25 + 0, yy == f1 ? p.floor().get() : st(Blocks.AIR));
        }
        // Ladder to the loft, in the north-west corner of the lobby
        for (int yy = y; yy <= f1; yy++)
        {
            c.set(X0 + 1, yy, 26, Bati.face(Blocks.LADDER, Direction.EAST));
        }
        // Hay and a barrel by the door, a bench
        c.set(X1 - 1, y, 26, st(Blocks.BARREL));
        c.set(X0 + 2, y, 26, Bati.BANC.stairs(Direction.WEST, false));
        Bati.hangLamp(c, 12, f1 - 3, 25, 2, Blocks.LANTERN);
        Bati.hangLamp(c, 9, f1 - 3, 23, 2, Blocks.LANTERN);
        Bati.hangLamp(c, 15, f1 - 3, 23, 2, Blocks.LANTERN);
        // The loft: bales and a pile of hay for the horses, a hatch to the lobby
        for (int x = X0 + 1; x <= X1 - 1; x++)
        {
            for (int z = ZB + 1; z <= ZF - 1; z++)
            {
                if (Brush.noise(seed + 8, x, f1, z) < 0.2 && !(x == X0 + 1 && z == 26))
                {
                    c.set(x, f1 + 1, z, st(Blocks.HAY_BLOCK));
                    if (Brush.noise(seed + 9, x, f1, z) < 0.4)
                    {
                        c.set(x, f1 + 2, z, st(Blocks.HAY_BLOCK));
                    }
                }
            }
        }
        c.set(X0 + 1, f1, 26, st(Blocks.AIR));
    }

    // ---------------------------------------------------------------- Paddocks

    private static void paddocks(final Canvas c, final Site site, final int yg, final long seed)
    {
        for (final boolean west : new boolean[] {true, false})
        {
            final int xa = west ? 0 : X1 + 1;
            final int xb = west ? X0 - 1 : 23;
            // Fence round the outside of the paddock, with a gate at the south end toward the forecourt
            for (int x = xa; x <= xb; x++)
            {
                c.set(x, yg + 1, 0, st(Blocks.SPRUCE_FENCE));
                c.set(x, yg + 1, ZF + 1, x == (xa + xb) / 2 ? st(Blocks.SPRUCE_FENCE_GATE).setValue(FenceGateBlock.FACING, Direction.NORTH) : st(Blocks.SPRUCE_FENCE));
            }
            for (int z = 0; z <= ZF + 1; z++)
            {
                final int edge = west ? 0 : 23;
                c.set(edge, yg + 1, z, st(Blocks.SPRUCE_FENCE));
            }
            // A tree in the middle of it, a trough, hay, a jump
            final int tx = west ? 2 : 21;
            tree(c, tx, 6, yg);
            final int cx = west ? 3 : 20;
            c.set(cx, yg + 1, 13, st(Blocks.SPRUCE_PLANKS));
            c.set(cx, yg + 1, 14, st(Blocks.SPRUCE_PLANKS));
            c.set(cx, yg + 2, 13, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            c.set(cx, yg + 2, 14, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            c.set(west ? 4 : 19, yg + 1, 20, st(Blocks.HAY_BLOCK));
            c.set(west ? 4 : 19, yg + 1, 21, st(Blocks.HAY_BLOCK));
            // A jump: two posts and a pole
            final int jx = west ? 2 : 22;
            for (int h = 1; h <= 2; h++)
            {
                c.set(jx, yg + h, 22, st(Blocks.SPRUCE_FENCE));
                c.set(jx + (west ? 2 : -2), yg + h, 22, st(Blocks.SPRUCE_FENCE));
            }
            c.set(jx + (west ? 1 : -1), yg + 2, 22, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, true, false));
            site.animal(west ? 3 : 21, yg + 1, 10, "minecraft:horse", west ? "pre-ouest-1" : "pre-est-1");
            site.animal(west ? 4 : 20, yg + 1, 18, "minecraft:horse", west ? "pre-ouest-2" : "pre-est-2");
        }
        // Chickens scratching in the back
        site.animal(11, yg + 1, 0, "minecraft:chicken", "poule-0");
    }

    private static void tree(final Canvas c, final int x, final int z, final int yg)
    {
        final BlockState leaves = st(Blocks.OAK_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
        for (int y = 1; y <= 5; y++)
        {
            c.set(x, yg + y, z, st(Blocks.OAK_LOG));
        }
        for (int dy = 3; dy <= 7; dy++)
        {
            final int r = dy == 7 ? 1 : dy == 6 ? 2 : dy == 3 ? 1 : 2;
            for (int dx = -r; dx <= r; dx++)
            {
                for (int dz = -r; dz <= r; dz++)
                {
                    if (Math.abs(dx) + Math.abs(dz) <= r + 1 && (dx != 0 || dz != 0 || dy > 5))
                    {
                        c.setIfAir(x + dx, yg + dy, z + dz, leaves);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- Forecourt

    private static void forecourt(final Canvas c, final int yg, final long seed)
    {
        // Hitching rails either side of the path, with a horse trough and a hay cart
        for (int x = 3; x <= 8; x++)
        {
            c.set(x, yg + 1, 31, st(x % 2 == 0 ? Blocks.SPRUCE_FENCE : Blocks.SPRUCE_FENCE));
            c.set(x, yg + 2, 31, x % 2 == 1 ? st(Blocks.SPRUCE_FENCE) : st(Blocks.AIR));
        }
        for (int x = 3; x <= 8; x++)
        {
            c.set(x, yg + 2, 31, st(Blocks.AIR));
        }
        for (final int x : new int[] {3, 8})
        {
            c.set(x, yg + 2, 31, st(Blocks.SPRUCE_FENCE));
        }
        for (int x = 4; x <= 7; x++)
        {
            c.set(x, yg + 2, 31, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, true, false).setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, false)
                                  .setValue(net.minecraft.world.level.block.TrapDoorBlock.HALF, net.minecraft.world.level.block.state.properties.Half.BOTTOM));
        }
        for (int x = 16; x <= 21; x++)
        {
            c.set(x, yg + 1, 31, st(Blocks.SPRUCE_FENCE));
        }
        for (final int x : new int[] {16, 21})
        {
            c.set(x, yg + 2, 31, st(Blocks.SPRUCE_FENCE));
        }
        for (int x = 17; x <= 20; x++)
        {
            c.set(x, yg + 2, 31, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, false, false));
        }
        // Trough
        for (int x = 4; x <= 6; x++)
        {
            c.set(x, yg + 1, 33, st(Blocks.SPRUCE_PLANKS));
            c.set(x, yg + 2, 33, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        }
        // Hay cart: a bed of stairs and planks, wheels of fences/trapdoors, a load of bales
        c.set(18, yg + 1, 33, st(Blocks.SPRUCE_FENCE));
        c.set(19, yg + 1, 33, st(Blocks.SPRUCE_FENCE));
        c.set(18, yg + 2, 33, st(Blocks.SPRUCE_PLANKS));
        c.set(19, yg + 2, 33, st(Blocks.SPRUCE_PLANKS));
        c.set(18, yg + 2, 34, st(Blocks.SPRUCE_PLANKS));
        c.set(19, yg + 2, 34, st(Blocks.SPRUCE_PLANKS));
        c.set(18, yg + 1, 34, st(Blocks.SPRUCE_FENCE));
        c.set(19, yg + 1, 34, st(Blocks.SPRUCE_FENCE));
        c.set(18, yg + 3, 33, st(Blocks.HAY_BLOCK));
        c.set(19, yg + 3, 33, st(Blocks.HAY_BLOCK));
        c.set(18, yg + 3, 34, st(Blocks.HAY_BLOCK));
        c.set(19, yg + 4, 33, st(Blocks.HAY_BLOCK));
        // Lamps, a bench, flowers
        Bati.streetLamp(c, 10, yg + 1, 30);
        Bati.streetLamp(c, 15, yg + 1, 30);
        c.set(9, yg + 1, 29, Bati.BANC.stairs(Direction.WEST, false));
        c.set(15, yg + 1, 29, Bati.BANC.stairs(Direction.EAST, false));
        for (final int[] f : new int[][] {{1, 29}, {22, 29}, {1, 34}, {22, 34}, {11, 29}, {14, 29}})
        {
            Bati.pot(c, f[0], yg + 1, f[1], seed);
        }
    }
}
