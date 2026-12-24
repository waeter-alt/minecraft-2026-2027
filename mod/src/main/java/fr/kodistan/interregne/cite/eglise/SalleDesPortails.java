package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The portal hall, under the nave: a long vaulted room reached by a wide stair from the porch, with five gates set into
 * its two long walls (the arena of the day in red and gold, four dungeons in violet and black), a dais at the far end
 * where the portal keeper stands before a giant gem, and floating books. Each gate is a stone frame around a
 * {@link PortalBlock} surface that carries its portal's index.
 *
 * <p>The hall is x 8…18 between the frames' planes (x 7 and x 19), z 6…38, floor at h {@value #FLOOR}, its ceiling the
 * nave's floor. Each wall has five bays between the jambs {@link #JAMBS}, counted from the dais. West wall: the arena
 * portal, a bay twice as wide over bays 2 and 3; east wall: dungeons 1 to 4 in bays 2 to 5. The other bays are niches
 * (banner, brazier, benches) that keep the rhythm of the jambs and their lanterns.
 */
final class SalleDesPortails
{
    static final int FLOOR = -9;
    static final int[] JAMBS = {8, 12, 16, 20, 24, 28};

    private final Ctx k;

    SalleDesPortails(final Ctx k)
    {
        this.k = k;
    }

    void build()
    {
        shell();
        gates();
        dais();
        stairs();
        decor();
    }

    private void shell()
    {
        // Stone around, then the hall's air
        k.box(5, FLOOR, 5, 21, -1, 39, Blocks.STONE_BRICKS.defaultBlockState());
        for (int x = 5; x <= 21; x++)
        {
            for (int h = FLOOR; h <= -1; h++)
            {
                for (final int z : new int[] {5, 39})
                {
                    k.set(x, h, z, k.stone(x, h, z));
                }
            }
        }
        k.air(7, FLOOR + 1, 6, 19, -1, 38);
        for (int x = 7; x <= 19; x++)
        {
            for (int z = 6; z <= 38; z++)
            {
                k.set(x, FLOOR, z, ((x + z) & 1) == 0 ? Palettes.PIERRE_CHAINE.get() : Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            }
        }
        // A red runner down the middle, edged with gold
        for (int z = 9; z <= 31; z++)
        {
            k.set(13, FLOOR + 1, z, Blocks.RED_CARPET.defaultBlockState());
            k.set(12, FLOOR + 1, z, Blocks.YELLOW_CARPET.defaultBlockState());
            k.set(14, FLOOR + 1, z, Blocks.YELLOW_CARPET.defaultBlockState());
        }
        // Ribs across the ceiling at each frame, and stone brackets along the walls
        for (final int z : JAMBS)
        {
            for (int x = 8; x <= 18; x++)
            {
                k.set(x, -1, z, x == 13 ? EgliseMats.RUNIQUE.get() : Palettes.PIERRE_CHAINE.get());
            }
        }
        for (int z = 6; z <= 38; z++)
        {
            k.set(8, -1, z, Ctx.STONE_STAIRS.stairs(Direction.WEST, true));
            k.set(18, -1, z, Ctx.STONE_STAIRS.stairs(Direction.EAST, true));
        }
    }

    private void gates()
    {
        for (final int n : new int[] {0, 3, 4})
        {
            niche(true, JAMBS[n]);
        }
        niche(false, JAMBS[0]);
        arenaGate();
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            if (def.dungeon())
            {
                dungeonGate(def);
            }
        }
    }

    /** Dungeon n's gate, alone: also drawn in the worlds made before the hall had it ({@link PortailsEnPlace}). */
    void dungeonGate(final PortalDefs.Def def)
    {
        gate(false, jamb(def), def.index());
    }

    /** The first jamb of a dungeon's bay on the east wall: dungeon 1 in bay 2, and so on toward the stair. */
    static int jamb(final PortalDefs.Def def)
    {
        return JAMBS[PortalDefs.all().indexOf(def)];
    }

    /**
     * The stone frame of a bay from {@code jamb} to {@code end}: both jambs, the lintel at {@code lintelH} with its
     * keystone, and the lantern posts in front of the jambs.
     */
    private void frame(final boolean west, final int jamb, final int end, final int lintelH, final boolean dungeon)
    {
        final int frame = west ? 7 : 19;
        final Mat post = dungeon ? Mat.of(Blocks.POLISHED_BLACKSTONE_BRICKS) : Palettes.PIERRE_CHAINE;
        final Mat lintel = dungeon ? Mat.of(Blocks.CRYING_OBSIDIAN) : EgliseMats.RUNIQUE;
        for (int h = FLOOR + 1; h <= lintelH; h++)
        {
            for (final int z : new int[] {jamb, end})
            {
                k.set(frame, h, z, h == FLOOR + 3 ? EgliseMats.RUNIQUE.get() : h % 2 == 0 ? post.get() : Ctx.CHISELED.get());
            }
        }
        for (int z = jamb; z <= end; z++)
        {
            k.set(frame, lintelH, z, lintel.get());
            if (lintelH + 1 <= -2)
            {
                k.set(frame, lintelH + 1, z, k.stone(frame, lintelH + 1, z));
            }
        }
        k.set(frame, lintelH, (jamb + end) / 2, dungeon ? EgliseMats.RUNIQUE.get() : Blocks.GOLD_BLOCK.defaultBlockState());
        final int hallSide = west ? frame + 1 : frame - 1;
        for (final int z : new int[] {jamb, end})
        {
            k.set(hallSide, FLOOR + 1, z, Ctx.STONE_WALL.get());
            k.set(hallSide, FLOOR + 2, z, dungeon ? Blocks.SOUL_LANTERN.defaultBlockState() : Palettes.LANTERNE.get());
        }
    }

    /**
     * The surface of a portal in the wall behind the opening z {@code from}…{@code to}, {@code height} high, the wall
     * above it, and the banner over the gate.
     */
    private void surface(final boolean west, final int from, final int to, final int height, final int index, final boolean dungeon)
    {
        final int frame = west ? 7 : 19;
        final int surface = west ? 6 : 20;
        for (int z = from; z <= to; z++)
        {
            for (int h = FLOOR + 1; h <= FLOOR + height; h++)
            {
                k.set(frame, h, z, Blocks.AIR.defaultBlockState());
                k.set(surface, h, z, EgliseMats.portal(index, Direction.Axis.Z));
            }
            k.set(surface, FLOOR + height + 1, z, EgliseMats.RUNIQUE.get());
            k.set(frame, FLOOR, z, Palettes.PIERRE_CHAINE.get());
        }
        // The gate's wall continues up to the ceiling, the banner hangs on it; its colour tells what it leads to
        final int mid = (from + to) / 2;
        for (int h = FLOOR + height + 2; h <= -1; h++)
        {
            k.set(frame, h, mid, k.stone(frame, h, mid));
        }
        // A small banner: between the gate's lintel and the ceiling there is no room for a great one
        final Mat banner = dungeon ? Mat.kit("banniere_imperiale", Blocks.PURPLE_WALL_BANNER) : Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
        k.set(west ? frame + 1 : frame - 1, FLOOR + 8, mid, banner.facing(west ? Direction.EAST : Direction.WEST));
    }

    /**
     * One dungeon gate: a bay of the wall, 3 wide and 5 high.
     */
    private void gate(final boolean west, final int jamb, final int index)
    {
        final boolean dungeon = PortalDefs.byIndex(index).dungeon();
        frame(west, jamb, jamb + 4, FLOOR + 6, dungeon);
        surface(west, jamb + 1, jamb + 3, 5, index, dungeon);
    }

    /**
     * The arena of the day: bays 2 and 3 of the west wall made one, 7 wide and 6 high, with a gold-studded lintel and a
     * red runner before it, so the single arena portal reads as the hall's main gate.
     */
    private void arenaGate()
    {
        final PortalDefs.Def def = PortalDefs.byId(PortalDefs.ARENA);
        final int jamb = JAMBS[1];
        final int end = JAMBS[3];
        frame(true, jamb, end, FLOOR + 7, false);
        surface(true, jamb + 1, end - 1, 6, def.index(), false);
        for (final int z : new int[] {jamb + 1, end - 1})
        {
            k.set(7, FLOOR + 7, z, Blocks.GOLD_BLOCK.defaultBlockState());
        }
        // Inlaid in the floor, not a carpet on it: a carpet's collision lifts the walker off FLOOR + 1 in front of the gate
        for (int z = jamb + 1; z <= end - 1; z++)
        {
            k.set(8, FLOOR, z, z == jamb + 1 || z == end - 1 ? Blocks.YELLOW_WOOL.defaultBlockState() : Blocks.RED_WOOL.defaultBlockState());
        }
    }

    /**
     * A bay without a portal: a shallow recess with a banner, a brazier between two benches of the kit, the frame and
     * lanterns of a gate so the rhythm of the wall holds.
     */
    private void niche(final boolean west, final int jamb)
    {
        final int frame = west ? 7 : 19;
        final Direction toHall = west ? Direction.EAST : Direction.WEST;
        frame(west, jamb, jamb + 4, FLOOR + 6, false);
        for (int z = jamb + 1; z <= jamb + 3; z++)
        {
            for (int h = FLOOR + 1; h <= FLOOR + 5; h++)
            {
                k.set(frame, h, z, Blocks.AIR.defaultBlockState());
            }
            k.set(frame, FLOOR, z, Palettes.PIERRE_CHAINE.get());
        }
        final Mat bench = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
        k.set(frame, FLOOR + 1, jamb + 1, bench.facing(toHall));
        k.set(frame, FLOOR + 1, jamb + 3, bench.facing(toHall));
        k.set(frame, FLOOR + 1, jamb + 2, (west ? Blocks.CAMPFIRE : Blocks.SOUL_CAMPFIRE).defaultBlockState()
          .setValue(net.minecraft.world.level.block.CampfireBlock.FACING, toHall));
        // A great banner, two wide and three high on its middle cell, fills the recess over the brazier
        final Mat banner = west ? EgliseMats.BANNIERE_GRANDE : EgliseMats.BANNIERE_GRANDE_VIOLET;
        k.set(frame, FLOOR + 4, jamb + 2, banner.facing(toHall));
    }

    private void dais()
    {
        // The dais at the far end: three steps, the keeper's platform, a giant gem and two floating books
        for (int x = 9; x <= 17; x++)
        {
            for (int z = 6; z <= 9; z++)
            {
                final int h = z <= 7 ? FLOOR + 2 : FLOOR + 1;
                for (int y = FLOOR + 1; y <= h; y++)
                {
                    k.set(x, y, z, x >= 11 && x <= 15 || z <= 7 ? k.stone(x, y, z) : Blocks.AIR.defaultBlockState());
                }
            }
        }
        for (int x = 11; x <= 15; x++)
        {
            k.set(x, FLOOR + 1, 8, Palettes.PIERRE_CHAINE.get());
            k.set(x, FLOOR + 2, 8, Palettes.PIERRE_CHAINE.get());
            k.set(x, FLOOR + 1, 9, Ctx.STONE_STAIRS.stairs(Direction.NORTH, false));
            k.set(x, FLOOR + 3, 7, Blocks.AIR.defaultBlockState());
        }
        for (int x = 11; x <= 15; x++)
        {
            k.set(x, FLOOR + 2, 8, Palettes.PIERRE_CHAINE.get());
        }
        k.set(13, FLOOR + 3, 6, EgliseMats.RUNIQUE.get());
        k.set(13, FLOOR + 4, 6, Mat.kit("gemme_geante", Blocks.AMETHYST_CLUSTER).get());
        for (final int x : new int[] {10, 16})
        {
            k.set(x, FLOOR + 3, 7, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.SOUTH));
            k.set(x, FLOOR + 4, 7, Mat.kit("livre_flottant", Blocks.ENCHANTING_TABLE).get());
        }
        for (final int x : new int[] {11, 15})
        {
            k.set(x, FLOOR + 3, 8, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4).setValue(CandleBlock.LIT, true));
        }
        // The portal keeper, facing the stair
        k.site.vendor(13, k.y(FLOOR + 3), 8, Direction.SOUTH, PortalService.KEEPER);
    }

    private void stairs()
    {
        // The grand stair, two wide, from the porch's floor to the hall; the west end of the hall is its landing
        for (final int x : new int[] {8, 9})
        {
            Brush.flight(k.c, x, 29, k.y(FLOOR), k.y(0), Direction.SOUTH, Ctx.STONE_STAIRS);
            k.set(x, FLOOR + 1, 28, Blocks.AIR.defaultBlockState());
        }
    }

    private void decor()
    {
        // A runic ring in the floor in front of the dais, and lanterns hanging from the ceiling ribs
        for (int dx = -3; dx <= 3; dx++)
        {
            for (int dz = -3; dz <= 3; dz++)
            {
                final double d = Math.hypot(dx, dz);
                if (d >= 2.6 && d <= 3.4)
                {
                    k.set(13 + dx, FLOOR, 14 + 8 + dz, EgliseMats.RUNIQUE.get());
                }
            }
        }
        for (final int z : new int[] {10, 14, 18, 22, 26})
        {
            for (final int x : new int[] {11, 15})
            {
                k.chandelier(x, 0, z, 2);
            }
        }
        k.chandelier(13, 0, 30, 2);
        // Barrels and crates of arriving fighters' gear near the stair
        k.set(18, FLOOR + 1, 36, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
        k.set(18, FLOOR + 1, 35, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
        k.set(18, FLOOR + 2, 36, Palettes.LANTERNE.get());
        final BlockState rack = Blocks.CHISELED_BOOKSHELF.defaultBlockState();
        for (int z = 31; z <= 33; z++)
        {
            k.set(18, FLOOR + 1, z, rack);
        }
    }
}
