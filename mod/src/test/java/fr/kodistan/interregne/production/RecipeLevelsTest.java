package fr.kodistan.interregne.production;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The hut level a crafter needs for a recipe of the game, and what its tile shows.
 */
class RecipeLevelsTest
{
    @Test
    void woodAndStoneAtLevelOne()
    {
        assertEquals(1, RecipeLevels.levelOf(List.of("oak_stairs", "oak_planks")));
        assertEquals(1, RecipeLevels.levelOf(List.of("stone_bricks", "stone")));
        assertEquals(1, RecipeLevels.levelOf(List.of("stone_pickaxe", "cobblestone", "stick")));
        assertEquals(1, RecipeLevels.levelOf(List.of("glass", "sand")));
    }

    @Test
    void rarestMaterialSetsTheLevel()
    {
        assertEquals(2, RecipeLevels.levelOf(List.of("iron_pickaxe", "iron_ingot", "stick")));
        assertEquals(2, RecipeLevels.levelOf(List.of("leather_boots", "leather")));
        assertEquals(3, RecipeLevels.levelOf(List.of("golden_apple", "gold_ingot", "apple")));
        assertEquals(3, RecipeLevels.levelOf(List.of("redstone_torch", "redstone", "stick")));
        assertEquals(4, RecipeLevels.levelOf(List.of("diamond_sword", "diamond", "stick")));
        assertEquals(5, RecipeLevels.levelOf(List.of("netherite_ingot", "netherite_scrap", "gold_ingot")));
    }

    @Test
    void stateFollowsLevelHoldingAndSwitch()
    {
        assertEquals(RecipeLevels.State.LOCKED, RecipeLevels.state(3, 2, 0, 0));
        assertEquals(RecipeLevels.State.LOCKED, RecipeLevels.state(3, 2, 1, 0), "a level above the hut's stays locked whatever is held");
        assertEquals(RecipeLevels.State.WAITING, RecipeLevels.state(1, 2, 0, 0));
        assertEquals(RecipeLevels.State.ON, RecipeLevels.state(2, 2, 3, 0));
        assertEquals(RecipeLevels.State.ON, RecipeLevels.state(2, 2, 3, 1), "a recipe with a variant still on is on");
        assertEquals(RecipeLevels.State.OFF, RecipeLevels.state(2, 5, 3, 3));
    }
}
