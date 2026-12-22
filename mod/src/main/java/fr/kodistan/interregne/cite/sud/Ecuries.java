package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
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
 * The stables (n° 13, concept 6): a barn of light boarding under a thatched roof, its gable on the street. The only way
 * in is the great cart door of 8 × 7 in the middle of the gable, a two-leaf wicket at its foot; the giant golden horseshoe
 * over it, the giant horse's head on the gable's peak. In front, between the barn and the street, the paddocks with their
 * hay, either side of the paved lane to the door: the horses are seen from the street. Inside, the stable-master's lobby,
 * then a straw-floored aisle between ten boxes: five with a horse each (the ones on sale), the others a tack room, a hay
 * store, the farrier's corner, a foal's box and the feed store. Beside the barn, two more fenced meadows. In the east
 * paddock, behind its street fence, a wooden signboard on two posts reads « Écuries » (cite-retouches-2).
 * <p>
 * Plot frame: 24 × 36, the barn in the middle (x 6…18, z 1…25), the paddocks z 26…34, the signboard x 15…19, z 33, the
 * street at z = 35.
 */
public final class Ecuries implements CiteStructure
{
    public static final String ID = "sud_ecuries";

    private static final int X0 = 6;
    private static final int X1 = 18;
    private static final int ZB = 1;
    private static final int ZF = 25;
    /** The cart door: 8 × 7, x GX0…GX0 + 7, the wicket's two leaves at x 11 and 12. */
    private static final int GX0 = 8;
    private static final int GATE_H = 7;
    /** The paved lane through the paddocks, x LANE0…LANE0 + 3, in front of the wicket. */
    private static final int LANE0 = 10;

    @Override
    public int clearHeight()
    {
        return 28;
    }

    @Override
    public Baie baie()
    {
        return new Baie(8, GATE_H);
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
        final int f1 = yg + GATE_H + 1;
        final Palette p = Palettes.COLOMBAGES.withRoof(Bati.CHAUME).withPlaster(Bati.BARDAGE_CLAIR).withTimber(Palettes.COLOMBAGE_BRUN)
                            .withShutter(Palettes.VOLET).withDoor(Palettes.PORTE_SOMBRE);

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

        // Thatched roof, the gable on the street
        final int roofTop = Brush.roof(c, X0, ZB, X1, ZF, f1, RoofKind.PIGNON_Z, 1, 1, p.roof(), p.plaster());

        // The cart door, the only door: the great leaves in the wall's plane, the wicket opening at their foot
        c.clear(GX0, yg + 1, ZF, GX0 + 7, yg + GATE_H, ZF);
        Geant.put(c, "vantail_bois_8x7", 11, yg + 1, ZF, Direction.SOUTH);
        Brush.doubleDoor(c, 11, yg + 1, ZF, Direction.SOUTH, p.door());
        for (int x = GX0 - 1; x <= GX0 + 8; x++)
        {
            c.set(x, f1, ZF, p.timber().axis(Direction.Axis.X));
        }
        // The golden horseshoe over the door, the horse's head on the gable's peak, the stable-master's sign beside the door
        Geant.put(c, "fer_cheval_geant", 12, f1, ZF + 1, Direction.SOUTH);
        // The head's neck (its four left columns) is centred on the ridge, so it stands on the roof instead of hanging beside it
        Geant.put(c, "tete_cheval_geante", 10, roofTop + 1, ZF, Direction.SOUTH);
        Devanture.put(c, GX0 + 8, yg + GATE_H, ZF + 1, Direction.SOUTH, "ecuries");
        Brush.wallLantern(c, GX0 - 1, yg + 3, ZF, Direction.SOUTH, p);
        Brush.wallLantern(c, GX0 + 9, yg + 3, ZF, Direction.SOUTH, p);
        // Windows high on the flanks, for the boxes
        for (final int z : new int[] {4, 8, 12, 16, 20, 23})
        {
            Brush.window(c, X0, yg + 4, z, 1, 2, Direction.WEST, p, true, false);
            Brush.window(c, X1, yg + 4, z, 1, 2, Direction.EAST, p, true, false);
        }
        // Cupola on the ridge: a small louvred box with its own roof and a weathervane
        cupola(c, f1, p);

        boxes(c, site, yg, f1, p, seed);
        lobby(c, site, yg, f1, p, seed);
        paddocks(c, site, yg, seed);
        paddocksInFront(c, site, yg, seed);
        Bati.retain(c, site, yg, seed);
        Bati.ramp(c, site, LANE0, LANE0 + 3, yg, seed);
    }

    private static void grounds(final Canvas c, final int yg, final long seed)
    {
        // Grass in the paddocks beside the hall, the back, and along the street edge
        for (int x = 0; x < 24; x++)
        {
            for (int z = 0; z < 36; z++)
            {
                final boolean paddock = z <= ZF && (x < X0 || x > X1) || z > ZF && z < 34 && (x < LANE0 - 1 || x > LANE0 + 4) && x > 0 && x < 23;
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
        final int[] centres = {3, 7, 11, 15, 19};
        // Partitions across each side, with a post at each, planks to waist height and a fence above
        for (final int z : new int[] {5, 9, 13, 17, 21})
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
        }
        // East side: tack room, hay store, farrier, foal, feed store
        // Tack room
        c.set(X1 - 1, y, 2, st(Blocks.LECTERN).setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.WEST));
        c.set(X1 - 1, y, 4, st(Blocks.CARTOGRAPHY_TABLE));
        c.set(16, y, 2, st(Blocks.CHEST).setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        for (int z = 2; z <= 4; z++)
        {
            c.set(X1 - 1, y + 3, z, st(Blocks.CHAIN).setValue(net.minecraft.world.level.block.ChainBlock.AXIS, Direction.Axis.Y));
        }
        c.set(X1 - 1, y + 1, 3, Bati.stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST, false));
        c.set(X1 - 1, y, 3, st(Blocks.SPRUCE_FENCE));
        // Hay store
        for (int x = 15; x <= X1 - 1; x++)
        {
            for (int z = 6; z <= 8; z++)
            {
                for (int h = 0; h < (x + z) % 3 + 1; h++)
                {
                    c.set(x, y + h, z, st(Blocks.HAY_BLOCK));
                }
            }
        }
        // Farrier's corner
        c.set(X1 - 1, y, 10, st(Blocks.ANVIL).setValue(net.minecraft.world.level.block.AnvilBlock.FACING, Direction.SOUTH));
        c.set(X1 - 1, y, 11, st(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,
          net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        c.set(X1 - 1, y, 12, st(Blocks.FURNACE).setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.WEST));
        c.set(16, y, 10, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        // Foal's box
        site.animal(16, y, 15, "minecraft:donkey", "ane");
        c.set(X1 - 1, y, 14, st(Blocks.HAY_BLOCK));
        c.set(X1 - 1, y, 16, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        // Feed store: barrels, sacks, a composter
        for (final int z : new int[] {18, 19, 20})
        {
            c.set(X1 - 1, y, z, st(Blocks.BARREL));
            c.set(16, y, z, z == 19 ? st(Blocks.COMPOSTER) : st(Blocks.BROWN_WOOL));
        }
        c.set(X1 - 1, y + 1, 19, st(Blocks.BROWN_WOOL));
        // A cat on the hay
        site.animal(15, y + 1, 7, "minecraft:cat", "chat");
        // Lighting the loft's underside
        for (final int z : new int[] {3, 11, 19})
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
        // The lobby behind the cart door (z 22…24): the saddler behind a counter on the west side, clear of the
        // wicket and of the aisle
        for (int z = 22; z <= ZF - 1; z++)
        {
            c.set(9, y, z, st(Blocks.DARK_OAK_PLANKS));
            c.set(9, y + 1, z, Bati.slab(Blocks.DARK_OAK_SLAB, false));
        }
        c.set(9, y + 1, 22, Bati.candle(Blocks.CANDLE, 2));
        c.set(9, y + 1, 24, st(Blocks.POTTED_RED_TULIP));
        site.vendor(8, y, 23, Direction.EAST, "palefrenier");
        // The horse dealer faces him, and the stable-master stands outside, beside the wicket and off its lane; EcurieService
        // puts both on the same cells in a city built before them
        site.vendor(16, y, 23, Direction.WEST, "marchand_chevaux");
        site.vendor(13, y, 27, Direction.SOUTH, "garde_ecuries");
        Spots.figurant(site, 11, y, 23, Direction.WEST, "ouvrier", "client-1");
        Spots.figurant(site, 13, y, 22, Direction.WEST, "passant", "client-2");
        site.animal(9, y + 2, 23, "minecraft:cat", "chat-comptoir");
        // Tack on the east wall: saddles (stairs), bridles (chains), rosettes (banners)
        for (int z = 22; z <= 24; z += 2)
        {
            c.set(X1 - 1, y + 1, z, Bati.stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST, false));
            c.set(X1 - 1, y, z, st(Blocks.SPRUCE_FENCE));
            c.set(X1 - 1, y + 2, z, Bati.face(Blocks.RED_WALL_BANNER, Direction.WEST));
        }
        // Ladder to the loft, in the north-west corner of the lobby, behind the counter
        for (int yy = y; yy < f1; yy++)
        {
            c.set(X0 + 1, yy, 22, Bati.face(Blocks.LADDER, Direction.SOUTH));
        }
        c.set(X0 + 1, f1, 22, st(Blocks.AIR));
        c.set(X1 - 1, y, 23, st(Blocks.BARREL));
        Bati.hangLamp(c, 12, f1 - 3, 23, 2, Blocks.LANTERN);
        Bati.hangLamp(c, 15, f1 - 3, 23, 2, Blocks.LANTERN);
        // The loft: bales and a pile of hay for the horses
        for (int x = X0 + 1; x <= X1 - 1; x++)
        {
            for (int z = ZB + 1; z <= ZF - 1; z++)
            {
                if (Brush.noise(seed + 8, x, f1, z) < 0.2 && !(x == X0 + 1 && z >= 21))
                {
                    c.set(x, f1 + 1, z, st(Blocks.HAY_BLOCK));
                    if (Brush.noise(seed + 9, x, f1, z) < 0.4)
                    {
                        c.set(x, f1 + 2, z, st(Blocks.HAY_BLOCK));
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- Paddocks

    private static void paddocks(final Canvas c, final Site site, final int yg, final long seed)
    {
        for (final boolean west : new boolean[] {true, false})
        {
            final int xa = west ? 0 : X1 + 1;
            final int xb = west ? X0 - 1 : 23;
            // Fence round the outside of the meadow, with a gate at the south end into the paddock in front
            for (int x = xa; x <= xb; x++)
            {
                c.set(x, yg + 1, 0, Palettes.RAMBARDE.get());
                c.set(x, yg + 1, ZF + 1, x == (xa + xb) / 2 ? st(Blocks.SPRUCE_FENCE_GATE).setValue(FenceGateBlock.FACING, Direction.NORTH) : Palettes.RAMBARDE.get());
            }
            for (int z = 0; z <= ZF + 1; z++)
            {
                final int edge = west ? 0 : 23;
                c.set(edge, yg + 1, z, Palettes.RAMBARDE.get());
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
                c.set(jx, yg + h, 22, Palettes.RAMBARDE.get());
                c.set(jx + (west ? 2 : -2), yg + h, 22, Palettes.RAMBARDE.get());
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

    // ---------------------------------------------------------------- Paddocks in front

    /**
     * Between the barn and the street: the paved lane to the cart door (x LANE0…LANE0 + 3), and either side of it a
     * paddock with hay, a trough and two horses, fenced on its street side, so that the horses are seen from the street.
     * The lane has no gate: the cart door is the only door. The east paddock carries the stables' signboard against its
     * street fence, from the lane fence on; its second horse appears one row further back, so that its body (1.4 blocks
     * wide) does not start inside the signboard's post.
     */
    private static void paddocksInFront(final Canvas c, final Site site, final int yg, final long seed)
    {
        final int zFront = 34;
        for (final boolean west : new boolean[] {true, false})
        {
            final int xa = west ? 0 : LANE0 + 4;
            final int xb = west ? LANE0 - 1 : 23;
            final int inner = west ? xb : xa;
            for (int x = xa; x <= xb; x++)
            {
                c.set(x, yg + 1, zFront, Palettes.RAMBARDE.get());
            }
            for (int z = ZF + 1; z <= zFront; z++)
            {
                c.set(inner, yg + 1, z, Palettes.RAMBARDE.get());
                c.set(west ? 0 : 23, yg + 1, z, Palettes.RAMBARDE.get());
            }
            final int mid = (xa + xb) / 2;
            c.set(mid - 2, yg + 1, 30, st(Blocks.HAY_BLOCK));
            c.set(mid - 2, yg + 1, 31, st(Blocks.HAY_BLOCK));
            c.set(mid - 2, yg + 2, 30, st(Blocks.HAY_BLOCK));
            c.set(mid + 2, yg + 1, 28, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            site.animal(mid, yg + 1, 29, "minecraft:horse", west ? "enclos-ouest-1" : "enclos-est-1");
            site.animal(mid + 1, yg + 1, west ? 32 : 31, "minecraft:horse", west ? "enclos-ouest-2" : "enclos-est-2");
        }
        // The signboard in the east paddock, facing the street just behind its fence: posts at x LANE0 + 5 and LANE0 + 9
        Geant.put(c, "ecriteau_ecuries", LANE0 + 9, yg + 1, zFront - 1, Direction.SOUTH);
        // The lane: paved to the door, two lamps where it meets the street
        Bati.yard(c, LANE0, ZF + 1, LANE0 + 3, site.depth() - 1, yg, seed);
        Bati.streetLamp(c, LANE0 - 1, yg + 1, site.depth() - 1);
        Bati.streetLamp(c, LANE0 + 4, yg + 1, site.depth() - 1);
    }
}
