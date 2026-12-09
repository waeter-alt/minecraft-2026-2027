package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;

/**
 * The great bell tower: a stone shaft 17 blocks square on the front of the nave, the church's landmark. From the ground
 * up: the porch and its portal, the loft with the rose window over the portal (the church's sign, concept 15), the clock
 * room with a great dial on three faces whose hands follow the game time, the belfry with its bells (its north face is
 * the fourth dial, lifted over the nave's ridge), then a crown with four pinnacles around a round lantern and the slate
 * spire (about 68 blocks above the floor).
 */
final class CathedraleTour
{
    static final int X0 = 5;
    static final int X1 = 21;
    static final int Z0 = 24;
    static final int Z1 = 40;
    /** Where the shaft's axis is, as block-edge coordinates. */
    static final double CX = 13.5;
    static final double CZ = 32.5;

    static final int LOFT       = 11;
    static final int CLOCK_ROOM = 25;
    static final int BELFRY     = 35;
    static final int CROWN      = 43;

    private final Ctx k;

    CathedraleTour(final Ctx k)
    {
        this.k = k;
    }

    void build()
    {
        shaft();
        floors();
        portal();
        openings();
        rosace();
        clocks();
        flights();
        loft();
        belfry();
        crown();
        drumAndSpire();
    }

    private boolean ring(final int x, final int z)
    {
        return x <= X0 + 1 || x >= X1 - 1 || z <= Z0 + 1 || z >= Z1 - 1;
    }

    // --- the shaft ------------------------------------------------------------------------------------------------

    private void shaft()
    {
        for (int h = 1; h <= CROWN - 1; h++)
        {
            for (int x = X0; x <= X1; x++)
            {
                for (int z = Z0; z <= Z1; z++)
                {
                    if (!ring(x, z))
                    {
                        k.set(x, h, z, Blocks.AIR.defaultBlockState());
                        continue;
                    }
                    final boolean cornerColumn = (x == X0 || x == X1) && (z == Z0 || z == Z1);
                    final boolean cornerNeighbour = ((x == X0 || x == X1) && (z == Z0 + 1 || z == Z1 - 1)) || ((z == Z0 || z == Z1) && (x == X0 + 1 || x == X1 - 1));
                    BlockState s = k.stone(x, h, z);
                    if (h <= 2)
                    {
                        s = Palettes.PIERRE_USEE.get();
                    }
                    else if (cornerColumn || (cornerNeighbour && h % 2 == 0))
                    {
                        s = Palettes.PIERRE_CHAINE.get();
                    }
                    else if (h == LOFT || h == CLOCK_ROOM || h == BELFRY + 1 || h == CROWN - 1)
                    {
                        // String courses
                        s = Palettes.PIERRE_CHAINE.get();
                    }
                    k.set(x, h, z, s);
                }
            }
        }
        // Ledges that stick out of the front and the sides at each string course
        for (final int h : new int[] {LOFT, CLOCK_ROOM, CROWN - 1})
        {
            for (int x = X0; x <= X1; x++)
            {
                k.setIfAir(x, h, Z1 + 1, Ctx.STONE_STAIRS.stairs(Direction.NORTH, true));
            }
            for (int z = Z0; z <= Z1; z++)
            {
                if (h >= 18)
                {
                    k.setIfAir(X0 - 1, h, z, Ctx.STONE_STAIRS.stairs(Direction.EAST, true));
                    k.setIfAir(X1 + 1, h, z, Ctx.STONE_STAIRS.stairs(Direction.WEST, true));
                }
            }
        }
        // Gargoyles at the corners of the loft's cornice
        for (final int x : new int[] {X0, X1})
        {
            k.setIfAir(x, CLOCK_ROOM - 1, Z1 + 1, Ctx.STONE_STAIRS.stairs(Direction.NORTH, true));
        }
    }

    private void floors()
    {
        for (int x = 7; x <= 19; x++)
        {
            for (int z = 26; z <= 38; z++)
            {
                k.set(x, 0, z, Cathedrale.floorTile(x, z));
                k.set(x, LOFT, z, Ctx.PLANKS.get());
                k.set(x, CLOCK_ROOM, z, k.stone(x, CLOCK_ROOM, z));
                k.set(x, BELFRY, z, Ctx.PLANKS.get());
            }
        }
        // Beams under the loft
        for (final int z : new int[] {28, 32, 36})
        {
            for (int x = 7; x <= 17; x++)
            {
                k.set(x, LOFT - 1, z, Ctx.DARK_BEAM.axis(Direction.Axis.X));
            }
        }
        for (int x = X0; x <= X1; x++)
        {
            for (int z = Z0; z <= Z1; z++)
            {
                k.set(x, CROWN, z, k.stone(x, CROWN, z));
            }
        }
        for (final int x : new int[] {9, 17})
        {
            k.chandelier(x, LOFT, 30, 3);
            k.chandelier(x, LOFT, 35, 3);
            k.chandelier(x, CLOCK_ROOM, 32, 4);
        }
        k.chandelier(13, LOFT, 32, 3);
        k.chandelier(13, LOFT, 29, 3);
    }

    // --- the portal ------------------------------------------------------------------------------------------------

    private void portal()
    {
        final Gothique.Wall w = new Gothique.Wall(k.c, true, Z1, Direction.SOUTH);
        Gothique.cutOpening(w, 11, 5, k.y(1), k.y(7), 0, 1);
        // Deep mouldings, widest outside
        Gothique.archRing(w, 11, 5, k.y(1), k.y(7), 0, 3, Palettes.PIERRE);
        Gothique.archRing(w, 11, 5, k.y(1), k.y(7), 0, 2, Palettes.PIERRE_CHAINE);
        Gothique.archRing(w, 11, 5, k.y(1), k.y(7), 0, 1, Ctx.CHISELED);
        // Tympanum glass above the doors, one layer in
        for (int u = 11; u <= 15; u++)
        {
            for (int h = 3; h <= 7 + Gothique.og(5, u - 11); h++)
            {
                // Tall panes: one colour per lancet, gold over the pillar
                final Mat m = u == 13 ? EgliseMats.VITRAIL_OR : (u == 11 || u == 15) ? EgliseMats.VITRAIL_BLEU : EgliseMats.VITRAIL_ROUGE;
                w.set(u, k.y(h), 1, m.get());
            }
        }
        // The trumeau: a pillar between the two leaves, with the statue of the patron saint at its foot
        for (int h = 1; h <= 8; h++)
        {
            k.set(13, h, Z1 - 1, h % 3 == 0 ? Ctx.CHISELED.get() : Palettes.PIERRE_CHAINE.get());
        }
        k.set(13, 1, Z1, Mat.kit("mannequin_armure", Blocks.POLISHED_ANDESITE).facing(Direction.SOUTH));
        k.set(13, 2, Z1, Ctx.STONE_WALL.get());
        k.set(13, 3, Z1, Palettes.LANTERNE.get());
        for (final int[] leaf : new int[][] {{11, 0}, {12, 1}, {14, 0}, {15, 1}})
        {
            Brush.door(k.c, leaf[0], k.y(1), Z1 - 1, Direction.SOUTH, Palettes.PORTE_SOMBRE, leaf[1] == 1);
            // Under the glass: a sill the doors close against
            k.set(leaf[0], 0, Z1, Palettes.PIERRE_CHAINE.get());
        }
        // Buttresses on the corners of the front: they stand off the wall and climb to the belfry, capped by a lantern
        for (final int x : new int[] {X0, X1})
        {
            for (int h = 3; h <= BELFRY + 5; h++)
            {
                k.set(x, h, Z1 + 1, h % 6 == 0 ? Palettes.PIERRE_CHAINE.get() : k.stone(x, h, Z1 + 1));
            }
            k.set(x, BELFRY + 6, Z1 + 1, Ctx.STONE_SLAB.get());
            k.set(x, BELFRY + 7, Z1 + 1, Palettes.LANTERNE.get());
        }
        // Colonnettes beside the portal, and a lantern on each
        for (final int x : new int[] {8, 18})
        {
            for (int h = 1; h <= 9; h++)
            {
                k.set(x, h, Z1 + 1, h == 1 || h == 9 ? Ctx.CHISELED.get() : Palettes.PIERRE_CHAINE.get());
            }
            k.set(x, 10, Z1 + 1, Ctx.STONE_WALL.get());
            k.set(x, 11, Z1 + 1, Palettes.LANTERNE.get());
        }
    }

    // --- windows and openings ----------------------------------------------------------------------------------------

    private void openings()
    {
        // North: the narthex opens on the nave, the loft on its vault
        final Gothique.Wall n = new Gothique.Wall(k.c, true, Z0, Direction.NORTH);
        Gothique.cutOpening(n, 9, 9, k.y(1), k.y(3), 0, 1);
        Gothique.archRing(n, 9, 9, k.y(1), k.y(3), 0, 1, Palettes.PIERRE_CHAINE);
        Gothique.cutOpening(n, 9, 9, k.y(LOFT + 1), k.y(LOFT + 2), 0, 1);
        Gothique.archRing(n, 9, 9, k.y(LOFT + 1), k.y(LOFT + 2), 0, 1, Palettes.PIERRE_CHAINE);
        // The loft's rail
        for (int x = 9; x <= 17; x++)
        {
            k.set(x, LOFT + 1, Z0 + 2, Palettes.RAMBARDE.get());
        }
        // Tall windows on the side faces of the loft level
        for (final int side : new int[] {0, 1})
        {
            final Gothique.Wall w = new Gothique.Wall(k.c, false, side == 0 ? X0 : X1, side == 0 ? Direction.WEST : Direction.EAST);
            for (final int u0 : new int[] {28, 34})
            {
                // Above the roofs of the aisles, which reach h 16 against the shaft
                Gothique.cutOpening(w, u0, 3, k.y(18), k.y(21), 0, 1);
                Gothique.fillOpening(w, u0, 3, k.y(18), k.y(21), 1, u0 == 28 ? EgliseMats.VITRAIL_ROUGE : EgliseMats.VITRAIL_BLEU);
                Gothique.archRing(w, u0, 3, k.y(18), k.y(21), 0, 1, Palettes.PIERRE_CHAINE);
            }
        }
    }

    private void rosace()
    {
        // The rose window over the portal, facing the forecourt: the giant stained-glass piece in the outer face of the
        // wall, the inner face cut behind it so it lights the loft
        final int hc = 18;
        for (int u = 9; u <= 17; u++)
        {
            for (int h = hc - 4; h <= hc + 4; h++)
            {
                if (Math.hypot(u - 13, h - hc) <= 3.2)
                {
                    k.set(u, h, Z1 - 1, Blocks.AIR.defaultBlockState());
                }
            }
        }
        Geant.put(k.c, "rosace", 13, k.y(hc), Z1, Direction.SOUTH);
        // The rose's own sill and canopy
        for (int u = 9; u <= 17; u++)
        {
            k.setIfAir(u, 11, Z1 + 1, Ctx.STONE_STAIRS.stairs(Direction.NORTH, true));
        }
    }

    /**
     * Centre of the north dial: the nave's roof climbs against that face up to its ridge (h 33, a slab on top), which
     * hid the dial and stood in the cell of its hands at h 30. Lifted into the belfry storey, the dial (h 33 to 43) takes
     * the place of the north bay, and the minute hand, 5 blocks from its pivot, stops on the ridge's slab at six.
     */
    static final int NORTH_DIAL = 38;

    private void clocks()
    {
        final int hc = 30;
        dial(new Gothique.Wall(k.c, true, Z1, Direction.SOUTH), 13, hc, Direction.SOUTH);
        dial(new Gothique.Wall(k.c, true, Z0, Direction.NORTH), 13, NORTH_DIAL, Direction.NORTH);
        dial(new Gothique.Wall(k.c, false, X0, Direction.WEST), 32, hc, Direction.WEST);
        dial(new Gothique.Wall(k.c, false, X1, Direction.EAST), 32, hc, Direction.EAST);
    }

    /**
     * A clock: the giant dial of 11 blocks in the outer face of the wall, centred on (uc, hc), and at its heart the block
     * of the hands, turned by the game time, one cell out. A stone hood over the dial.
     */
    private void dial(final Gothique.Wall w, final int uc, final int hc, final Direction out)
    {
        Geant.put(k.c, "cadran_clocher", w.x(uc, 0), k.y(hc), w.z(uc, 0), out);
        final int hx = w.x(uc, -1);
        final int hz = w.z(uc, -1);
        k.c.set(hx, k.y(hc), hz, EgliseMats.HORLOGE.facing(out));
        for (int du = -2; du <= 2; du++)
        {
            w.setIfAir(uc + du, k.y(hc + 6), -1, Ctx.STONE_STAIRS.stairs(out.getOpposite(), true));
        }
    }

    // --- stairs --------------------------------------------------------------------------------------------------------

    private void flights()
    {
        // Porch to loft, two wide along the east wall; porch down to the portal hall, two wide along the west wall
        for (final int x : new int[] {18, 19})
        {
            Brush.flight(k.c, x, 38, k.y(0), k.y(LOFT), Direction.NORTH, Ctx.STONE_STAIRS);
        }
        // Loft to clock room: a first flight south along the west wall, a landing, a second flight back north
        Brush.flight(k.c, 7, 26, k.y(LOFT), k.y(18), Direction.SOUTH, Ctx.STONE_STAIRS);
        for (int x = 7; x <= 9; x++)
        {
            for (int z = 33; z <= 34; z++)
            {
                k.set(x, 18, z, Ctx.PLANKS.get());
                k.set(x, 17, z, Ctx.DARK_BEAM.axis(Direction.Axis.Z));
            }
        }
        Brush.flight(k.c, 9, 33, k.y(18), k.y(CLOCK_ROOM), Direction.NORTH, Ctx.STONE_STAIRS);
        // Clock room to belfry along the east wall, belfry to crown along the west wall
        Brush.flight(k.c, 19, 26, k.y(CLOCK_ROOM), k.y(BELFRY), Direction.SOUTH, Ctx.STONE_STAIRS);
        Brush.flight(k.c, 7, 38, k.y(BELFRY), k.y(CROWN), Direction.NORTH, Ctx.STONE_STAIRS);
    }

    // --- the loft --------------------------------------------------------------------------------------------------------

    private void loft()
    {
        // The organ against the east wall: a case of dark planks and copper pipes of every height
        // (its pipes start past the head of the stair that comes up from the porch)
        for (int z = 31; z <= 37; z++)
        {
            k.set(19, LOFT + 1, z, Ctx.PLANKS.get());
            k.set(19, LOFT + 2, z, Ctx.PLANKS.get());
            final int pipes = 3 + (4 - Math.abs(z - 34)) + (z % 2);
            for (int h = 0; h < pipes; h++)
            {
                k.set(19, LOFT + 3 + h, z, Blocks.LIGHTNING_ROD.defaultBlockState().setValue(net.minecraft.world.level.block.LightningRodBlock.FACING, Direction.UP));
            }
            if (z % 2 == 0)
            {
                k.set(18, LOFT + 1, z, Ctx.STONE_SLAB.get());
            }
        }
        // The organist's bench and a candle
        k.set(17, LOFT + 1, 34, Mat.kit("banc", Blocks.SPRUCE_STAIRS).facing(Direction.EAST));
        k.set(18, LOFT + 3, 34, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
        k.set(18, LOFT + 2, 34, Ctx.PLANKS.get());
        // A carpet under the rose
        for (int x = 11; x <= 15; x++)
        {
            for (int z = 36; z <= 38; z++)
            {
                k.set(x, LOFT + 1, z, Blocks.RED_CARPET.defaultBlockState());
            }
        }
        // Gears and a pendulum in the clock room
        for (int h = 1; h <= 7; h++)
        {
            k.set(13, CLOCK_ROOM + 1 + h, 32, h == 7 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.CHAIN.defaultBlockState());
        }
        k.set(13, CLOCK_ROOM + 1, 32, Blocks.GOLD_BLOCK.defaultBlockState());
        for (final int[] p : new int[][] {{10, 30}, {16, 30}, {10, 34}, {16, 34}})
        {
            k.set(p[0], CLOCK_ROOM + 1, p[1], Blocks.GRINDSTONE.defaultBlockState());
            k.set(p[0], CLOCK_ROOM + 2, p[1], Blocks.DARK_OAK_FENCE.defaultBlockState());
        }
        k.set(13, CLOCK_ROOM + 1, 28, Blocks.LEVER.defaultBlockState().setValue(net.minecraft.world.level.block.LeverBlock.FACE,
          net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
    }

    // --- the belfry --------------------------------------------------------------------------------------------------------

    private void belfry()
    {
        final int yb = BELFRY + 1;
        final Gothique.Wall[] faces = {
          new Gothique.Wall(k.c, true, Z1, Direction.SOUTH), new Gothique.Wall(k.c, true, Z0, Direction.NORTH),
          new Gothique.Wall(k.c, false, X0, Direction.WEST), new Gothique.Wall(k.c, false, X1, Direction.EAST)};
        for (final Gothique.Wall w : faces)
        {
            if (w.out() == Direction.NORTH)
            {
                // The north dial fills that bay
                continue;
            }
            final int u0 = w.alongX() ? 10 : 29;
            Gothique.cutOpening(w, u0, 7, k.y(yb), k.y(yb), 0, 1);
            Gothique.archRing(w, u0, 7, k.y(yb), k.y(yb), 0, 1, Palettes.PIERRE_CHAINE);
            for (int u = u0; u < u0 + 7; u++)
            {
                w.set(u, k.y(yb), 0, Ctx.STONE_WALL.get());
            }
        }
        // The beams and the bells that hang from them
        for (int x = 7; x <= 19; x++)
        {
            k.set(x, CROWN - 2, 32, Ctx.DARK_BEAM.axis(Direction.Axis.X));
        }
        for (int z = 26; z <= 38; z++)
        {
            k.set(13, CROWN - 2, z, Ctx.DARK_BEAM.axis(Direction.Axis.Z));
        }
        final BlockState bell = Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING).setValue(BellBlock.FACING, Direction.NORTH);
        for (final int[] b : new int[][] {{13, 32}, {10, 32}, {16, 32}, {13, 29}, {13, 35}})
        {
            k.set(b[0], CROWN - 3, b[1], bell);
        }
        k.chandelier(9, CROWN, 28, 3);
        k.chandelier(17, CROWN, 36, 3);
    }

    // --- the crown, the lantern and the spire ----------------------------------------------------------------------------------

    private void crown()
    {
        final Mat merlon = Mat.kit("merlon_cite", Blocks.STONE_BRICK_WALL);
        for (int x = X0; x <= X1; x++)
        {
            for (int z = Z0; z <= Z1; z++)
            {
                final boolean edge = x == X0 || x == X1 || z == Z0 || z == Z1;
                if (!edge)
                {
                    continue;
                }
                final Direction out = x == X0 ? Direction.WEST : x == X1 ? Direction.EAST : z == Z0 ? Direction.NORTH : Direction.SOUTH;
                if ((x + z) % 2 == 0)
                {
                    k.set(x, CROWN + 1, z, merlon.facing(out));
                }
                else
                {
                    k.set(x, CROWN + 1, z, Ctx.STONE_WALL.get());
                    if (out == Direction.SOUTH && x % 4 == 1)
                    {
                        k.set(x, CROWN + 2, z, Palettes.LANTERNE.get());
                    }
                }
            }
        }
        // Four pinnacles at the corners, each with its small slate spire
        for (final int[] c : new int[][] {{X0 + 1, Z0 + 1}, {X1 - 1, Z0 + 1}, {X0 + 1, Z1 - 1}, {X1 - 1, Z1 - 1}})
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    for (int h = CROWN + 1; h <= CROWN + 8; h++)
                    {
                        final boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                        k.set(c[0] + dx, h, c[1] + dz, corner && h % 2 == 0 ? Palettes.PIERRE_CHAINE.get() : k.stone(c[0] + dx, h, c[1] + dz));
                    }
                }
            }
            final int pinnacleTop = Gothique.spire(k.c, c[0] + 0.5, c[1] + 0.5, 1.5, k.y(CROWN + 9), 2.8, Palettes.ARDOISE);
            k.c.set(c[0], pinnacleTop + 1, c[1], Blocks.LIGHTNING_ROD.defaultBlockState());
        }
    }

    private void drumAndSpire()
    {
        // The lantern: a round drum with four glazed arches
        for (int x = 7; x <= 20; x++)
        {
            for (int z = 26; z <= 39; z++)
            {
                final double d = Math.hypot(x + 0.5 - CX, z + 0.5 - CZ);
                if (d < 3.4 || d >= 4.6)
                {
                    continue;
                }
                final boolean axis = Math.abs(x + 0.5 - CX) < 0.6 || Math.abs(z + 0.5 - CZ) < 0.6;
                for (int h = CROWN + 1; h <= CROWN + 10; h++)
                {
                    BlockState s = k.stone(x, h, z);
                    if (axis && h >= CROWN + 3 && h <= CROWN + 8)
                    {
                        s = (h >= CROWN + 8 ? EgliseMats.VITRAIL_OR : EgliseMats.VITRAIL_BLEU).get();
                    }
                    else if (h == CROWN + 1 || h == CROWN + 10 || h == CROWN + 5)
                    {
                        s = Palettes.PIERRE_CHAINE.get();
                    }
                    k.set(x, h, z, s);
                }
            }
        }
        // The lantern's hollow is empty and lit, its floor the platform
        k.set(13, CROWN + 1, 32, Blocks.LANTERN.defaultBlockState());
        final int top = Gothique.spire(k.c, CX, CZ, 4.6, k.y(CROWN + 11), 2.7, Palettes.ARDOISE);
        final Mat vane = Mat.kit("girouette", Blocks.LIGHTNING_ROD);
        k.c.set(13, top + 1, 32, vane.get());
    }
}
