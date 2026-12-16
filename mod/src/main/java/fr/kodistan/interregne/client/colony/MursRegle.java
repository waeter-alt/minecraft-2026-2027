package fr.kodistan.interregne.client.colony;

import java.util.List;

/**
 * When a right click on a building's walls opens its window (conception 8.15), without Minecraft: {@code MursRegleTest}.
 * The client side is {@link ClicMurs}.
 */
public final class MursRegle
{
    /** What the player holds in his main hand. */
    public enum Main
    {
        VIDE, BAGUETTE, AUTRE
    }

    private MursRegle()
    {
    }

    /**
     * @param actif       the config allows it ({@code buildings.clicSurLesMurs})
     * @param accroupi    sneaking: never (the vanilla gesture to place against a block)
     * @param blocAUsage  the block has a use of its own (door, chest, trapdoor, crafting table, the hut block…): it keeps it
     * @param main        what he holds
     * @param termine     the building stands (level 1 or more, not being taken down)
     * @param cibleDuTuto the tutorial asks him to open this very building: whatever he holds
     * @param sol         the block is the ground he aims at (its top face, at his feet or lower): the wand's catalogue then
     */
    public static boolean ouvre(final boolean actif, final boolean accroupi, final boolean blocAUsage, final Main main, final boolean termine,
      final boolean cibleDuTuto, final boolean sol)
    {
        if (!actif || accroupi || blocAUsage || !termine)
        {
            return false;
        }
        // The wand opens any building of the town within close reach, as the bare hand (naif-3, 102-104: the bank stayed shut
        // while the warehouse, the mine and the academy opened); the ground, the sky and farther stay its catalogue
        return main == Main.VIDE || cibleDuTuto || main == Main.BAGUETTE && !sol;
    }

    /**
     * The building whose box holds the block, the smallest when boxes overlap (a building set inside another's yard), or -1.
     *
     * @param boites each {minX, minY, minZ, maxX, maxY, maxZ}, inclusive, in any corner order
     */
    public static int batiment(final List<int[]> boites, final int x, final int y, final int z)
    {
        int best = -1;
        long bestVolume = Long.MAX_VALUE;
        for (int i = 0; i < boites.size(); i++)
        {
            final int[] b = boites.get(i);
            final int x0 = Math.min(b[0], b[3]);
            final int x1 = Math.max(b[0], b[3]);
            final int y0 = Math.min(b[1], b[4]);
            final int y1 = Math.max(b[1], b[4]);
            final int z0 = Math.min(b[2], b[5]);
            final int z1 = Math.max(b[2], b[5]);
            if (x < x0 || x > x1 || y < y0 || y > y1 || z < z0 || z > z1)
            {
                continue;
            }
            final long volume = (long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1);
            if (volume < bestVolume)
            {
                best = i;
                bestVolume = volume;
            }
        }
        return best;
    }
}
