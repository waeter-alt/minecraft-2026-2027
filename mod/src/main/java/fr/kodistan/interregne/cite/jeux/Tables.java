package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * The games of Kirri's Casino as the city places them. The building draws a stand-in over each game's footprint and asks the
 * "pnj" layer for the real block (a counter marker): the mod builds its other parts itself, exactly as when a player places
 * it ({@link fr.kodistan.interregne.cite.CiteSpawns}), so the footprints here only have to say what space a game needs.
 * <p>
 * {@code facing} is the way the game faces: toward its players (a table's seats, a machine's screen).
 */
public enum Tables
{
    MACHINE_OR("kirriscasino:slot_machine_gold", Shape.TALL),
    MACHINE_RUBIS("kirriscasino:slot_machine_ruby", Shape.TALL),
    MACHINE_EMERAUDE("kirriscasino:slot_machine_emerald", Shape.TALL),
    MACHINE_SAPHIR("kirriscasino:slot_machine_sapphire", Shape.TALL),
    ROULETTE("kirriscasino:roulette_table", Shape.CARRE),
    BLACKJACK("kirriscasino:blackjack_table", Shape.TABLE),
    POKER("kirriscasino:poker_table", Shape.TABLE),
    BACCARAT("kirriscasino:baccarat_table", Shape.TABLE),
    ROUE_GRANDE("kirriscasino:fortune_wheel_grand", Shape.ROUE),
    SIC_BO("kirriscasino:sicbo_table", Shape.TALL),
    COURSES("kirriscasino:race_track", Shape.TALL),
    BORNE("kirriscasino:arcade_machine", Shape.TALL),
    TICKETS("kirriscasino:ticket_machine", Shape.SIMPLE);

    /**
     * The four slot machines, to alternate along a row.
     */
    public static final Tables[] MACHINES = {MACHINE_OR, MACHINE_RUBIS, MACHINE_EMERAUDE, MACHINE_SAPHIR};

    enum Shape
    {
        /** One block, two high. */
        TALL,
        /** One block. */
        SIMPLE,
        /** 2 × 2, the core in one corner. */
        CARRE,
        /** 3 wide and 2 deep, the core in the middle of the front row (blackjack, poker, baccarat). */
        TABLE,
        /** 3 wide and 3 high, the core at the bottom middle, hung on a wall. */
        ROUE
    }

    private final String id;
    private final Shape  shape;

    Tables(final String id, final Shape shape)
    {
        this.id = id;
        this.shape = shape;
    }

    public String id()
    {
        return id;
    }

    /**
     * The blocks the game takes, as offsets from its core.
     */
    public List<int[]> footprint(final Direction facing)
    {
        final List<int[]> cells = new ArrayList<>();
        switch (shape)
        {
            case SIMPLE -> cells.add(new int[] {0, 0, 0});
            case TALL ->
            {
                cells.add(new int[] {0, 0, 0});
                cells.add(new int[] {0, 1, 0});
            }
            case CARRE ->
            {
                for (int dx = 0; dx <= 1; dx++)
                {
                    for (int dz = 0; dz <= 1; dz++)
                    {
                        cells.add(turn(facing, dx, dz));
                    }
                }
            }
            case TABLE ->
            {
                for (int dx = -1; dx <= 1; dx++)
                {
                    for (int dz = 0; dz <= 1; dz++)
                    {
                        cells.add(turn(facing, dx, dz));
                    }
                }
            }
            case ROUE ->
            {
                final Direction side = facing.getCounterClockWise();
                for (int col = -1; col <= 1; col++)
                {
                    for (int row = 0; row <= 2; row++)
                    {
                        cells.add(new int[] {side.getStepX() * col, row, side.getStepZ() * col});
                    }
                }
            }
        }
        return cells;
    }

    /**
     * The mod's own mapping of a table's local (across, deep) offset to the world, for a table facing {@code facing}.
     */
    private static int[] turn(final Direction facing, final int dx, final int dz)
    {
        return switch (facing)
        {
            case EAST -> new int[] {-dz, 0, dx};
            case SOUTH -> new int[] {-dx, 0, -dz};
            case WEST -> new int[] {dz, 0, -dx};
            default -> new int[] {dx, 0, dz};
        };
    }

    /**
     * Puts the game at this local block: a stand-in over its footprint, and the marker the real block comes from.
     */
    public void pose(final Site site, final int x, final int y, final int z, final Direction facing)
    {
        final Canvas c = site.canvas();
        final BlockState low = Blocks.DARK_OAK_SLAB.defaultBlockState();
        final BlockState full = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        final boolean tall = shape == Shape.TALL || shape == Shape.ROUE;
        for (final int[] cell : footprint(facing))
        {
            c.set(x + cell[0], y + cell[1], z + cell[2], tall ? full : low);
        }
        site.counter(x, y, z, facing, id);
    }
}
