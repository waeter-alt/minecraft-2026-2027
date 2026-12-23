package fr.kodistan.interregne.production;

import java.util.Collection;
import java.util.List;

/**
 * The hut level a crafter needs for a recipe it knows from the game's own recipes (not a MineColonies datapack recipe,
 * which carries its own): the tier of its rarest material, read from the item names. Wood, stone and the like at level
 * 1, iron and its kin at 2, gold and redstone at 3, diamond at 4, netherite and the End at 5. Pure, so it is tested
 * without a game.
 */
public final class RecipeLevels
{
    public static final int MAX = 5;

    /** Name parts per tier, highest first; an item takes the highest tier any of them matches. */
    private static final List<List<String>> TIERS = List.of(
      List.of("netherite", "nether_star", "dragon", "shulker", "elytra", "beacon", "conduit", "end_crystal", "heavy_core", "totem"),
      List.of("diamond", "emerald", "obsidian", "amethyst", "prismarine", "echo_shard", "blaze", "ghast", "sculk", "heart_of_the_sea", "nautilus",
        "end_stone", "end_rod", "purpur", "chorus", "ender_eye"),
      List.of("gold", "redstone", "lapis", "quartz", "glowstone", "ender_pearl", "slime", "magma", "honey", "nether_brick", "blackstone", "crimson",
        "warped", "soul", "basalt"),
      List.of("iron", "copper", "coal", "leather", "wool", "chain"));

    private RecipeLevels()
    {
    }

    /**
     * The tier of one item, from its registry path ("gold_ingot"): 1 to {@link #MAX}.
     */
    public static int tierOf(final String path)
    {
        if (path.equals("charcoal"))
        {
            // Burnt wood, not coal
            return 1;
        }
        for (int i = 0; i < TIERS.size(); i++)
        {
            for (final String part : TIERS.get(i))
            {
                if (path.contains(part))
                {
                    return MAX - i;
                }
            }
        }
        return 1;
    }

    /**
     * The level a recipe needs: the highest tier among what it takes and makes.
     */
    public static int levelOf(final Collection<String> paths)
    {
        int level = 1;
        for (final String path : paths)
        {
            level = Math.max(level, tierOf(path));
        }
        return level;
    }

    /**
     * What a tile of the recipes grid shows.
     */
    public enum State
    {
        /** The hut is below the level the recipe needs. */
        LOCKED,
        /** Level reached but the crafter does not hold it (a datapack recipe waiting for a research). */
        WAITING,
        ON,
        OFF
    }

    /**
     * @param held     how many of the recipe's variants the crafter holds
     * @param disabled how many of those the player switched off
     */
    public static State state(final int required, final int buildingLevel, final int held, final int disabled)
    {
        if (buildingLevel < required)
        {
            return State.LOCKED;
        }
        if (held == 0)
        {
            return State.WAITING;
        }
        return disabled >= held ? State.OFF : State.ON;
    }
}
