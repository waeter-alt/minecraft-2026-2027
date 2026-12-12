package fr.kodistan.interregne.client.arena.parts;

import java.util.List;

/**
 * Which debris a grenade throws up (retours 2, conception 1.2), apart from the game so that a test can check it: the
 * client describes the blocks it finds from the impact down, this picks. In water: bubbles and splashes, no debris. Else
 * the first block of the column, at most {@link #MAX_DEPTH} under the impact, solid and drawn as a model (no air, no
 * barrier, no liquid); none of those: stone.
 */
public final class GrenadeFx
{
    /** How many blocks under the impact's own the debris are looked for. */
    public static final int MAX_DEPTH = 3;

    public enum Debris
    {
        /** The block of the column at {@link Pick#depth}. */
        BLOCK,
        /** Nothing fit: stone. */
        STONE,
        /** The impact is in water. */
        WATER
    }

    /**
     * One block of the column, as the client sees it.
     *
     * @param air     no block at all
     * @param model   drawn as a model, so it has terrain particles
     * @param barrier an invisible barrier
     * @param liquid  a liquid block
     */
    public record Probe(boolean air, boolean model, boolean barrier, boolean liquid)
    {
        public boolean usable()
        {
            return !air && model && !barrier && !liquid;
        }
    }

    /**
     * @param depth where the block is in the column (0: the impact's block), -1 for stone or water
     */
    public record Pick(Debris debris, int depth)
    {
    }

    private GrenadeFx()
    {
    }

    /**
     * @param wet    whether the impact's block holds a fluid
     * @param column the impact's block then the ones under it, any length (only the first {@link #MAX_DEPTH} + 1 count)
     */
    public static Pick debrisKind(final boolean wet, final List<Probe> column)
    {
        if (wet)
        {
            return new Pick(Debris.WATER, -1);
        }
        for (int depth = 0; depth < Math.min(column.size(), MAX_DEPTH + 1); depth++)
        {
            if (column.get(depth).usable())
            {
                return new Pick(Debris.BLOCK, depth);
            }
        }
        return new Pick(Debris.STONE, -1);
    }
}
