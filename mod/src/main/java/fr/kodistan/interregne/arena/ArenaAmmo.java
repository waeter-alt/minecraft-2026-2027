package fr.kodistan.interregne.arena;

import org.jetbrains.annotations.Nullable;

/**
 * The arithmetic of the Quake-like ammunition (mod/docs/mode-pvp.md, 5.2), pure: what a crystal gives under the cap,
 * how many crystals a victim drops, what a change of kit keeps, and how much of a melee kit's cooldowns a crystal takes
 * off (Duncan's decision: a melee kit has no ammunition, a crystal shortens its skills' cooldowns instead).
 */
public final class ArenaAmmo
{
    private ArenaAmmo()
    {
    }

    /** The count after a crystal of {@code n}, never above the cap, and never taking away what a player already had above it. */
    public static int add(final int count, final int cap, final int n)
    {
        if (n <= 0 || count >= cap)
        {
            return count;
        }
        return Math.min(cap, count + n);
    }

    /** How many the crystal really gives: 0 at the cap, where it stays on its pedestal or on the ground. */
    public static int gained(final int count, final int cap, final int n)
    {
        return add(count, cap, n) - count;
    }

    /**
     * Small crystals dropped by a victim who carried {@code count}: the share, rounded down in crystals of
     * {@code crystalSize} (half of 23 arrows with crystals of 5: 2 crystals).
     */
    public static int droppedCrystals(final int count, final double share, final int crystalSize)
    {
        if (count <= 0 || share <= 0 || crystalSize <= 0)
        {
            return 0;
        }
        return (int) Math.floor(count * Math.min(1, share) / crystalSize + 1e-9);
    }

    /** What a change of kit at the counter keeps: see {@link ArenaKit#ammoAfterSwap}. */
    public static int convert(@Nullable final ArenaKit.Ammo from, final int had, @Nullable final ArenaKit.Ammo to)
    {
        return ArenaKit.ammoAfterSwap(from, had, to);
    }

    /** A cooldown of {@code remaining} ticks once a crystal took {@code fraction} of it off (0: nothing, 1: all of it). */
    public static int reducedCooldown(final int remaining, final double fraction)
    {
        if (remaining <= 0)
        {
            return 0;
        }
        final double kept = 1 - Math.max(0, Math.min(1, fraction));
        return Math.max(0, (int) Math.round(remaining * kept));
    }
}
