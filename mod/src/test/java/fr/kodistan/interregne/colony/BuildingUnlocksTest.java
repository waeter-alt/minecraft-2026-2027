package fr.kodistan.interregne.colony;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The town hall's unlock table is the one list the catalogue and the server both trust: it must hold every hut once, put it in
 * a category, give it a level a town hall can reach, and agree with the other town hall rules.
 */
class BuildingUnlocksTest
{
    /** « Armée, commerce, murailles »: what the tutorial's card and the town hall's window promise for level 2 (T13). */
    @Test
    void level2OpensTheArmyTheTradeAndTheWalls()
    {
        for (final String id : List.of("barracks", "combatacademy", "relais_commercial"))
        {
            assertEquals(2, BuildingUnlocks.levelOf(id), id);
        }
        assertNotNull(BuildingUnlocks.wallRefusal(1));
        assertNull(BuildingUnlocks.wallRefusal(2));
    }

    @Test
    void everyHutIsListedOnce()
    {
        final Set<String> seen = new HashSet<>();
        for (final BuildingUnlocks.Rule rule : BuildingUnlocks.rules())
        {
            assertTrue(seen.add(rule.id()), rule.id() + " is listed twice");
            assertNotNull(rule.group(), rule.id() + " has no category");
        }
    }

    @Test
    void everyLevelIsOneATownHallCanReach()
    {
        for (final BuildingUnlocks.Rule rule : BuildingUnlocks.rules())
        {
            assertTrue(rule.level() >= 0 && rule.level() <= BuildingUnlocks.MAX_LEVEL, rule.id() + " asks for town hall level " + rule.level());
            // Only the town hall itself is never locked
            assertEquals(rule.id().equals("townhall"), rule.level() == 0, rule.id());
        }
    }

    /**
     * Duncan's table of 2026-12-01: 8, 18, 14, 8 and 2 buildings at levels 1 to 5, 50 in all, in these categories; plus the
     * Mine à couronnes (2026-12-02) and the Écurie (2026-12-21), both in the fundamentals at level 1.
     */
    @Test
    void theTableIsDuncans()
    {
        final int[] perLevel = {10, 18, 14, 8, 2};
        for (int level = 1; level <= 5; level++)
        {
            final int each = level;
            assertEquals(perLevel[level - 1], BuildingUnlocks.rules().stream().filter(r -> r.counted() && r.level() == each).count(), "level " + level);
        }
        assertEquals(52, BuildingUnlocks.total());
        assertEquals(10, BuildingUnlocks.unlocked(1));
        assertEquals(28, BuildingUnlocks.unlocked(2));
        assertEquals(52, BuildingUnlocks.unlocked(BuildingUnlocks.MAX_LEVEL));

        final int[] perGroup = {8, 13, 10, 5, 7, 5, 4};
        for (final BuildingUnlocks.Group group : BuildingUnlocks.Group.values())
        {
            assertEquals(perGroup[group.ordinal()], BuildingUnlocks.total(group), group.name());
        }
    }

    /**
     * The same family of rule as the cap on a hut's level: a building unlocked at level N must be placeable once the town hall is
     * at N, and never above it.
     */
    @Test
    void agreesWithTheTownHallCap()
    {
        for (final BuildingUnlocks.Rule rule : BuildingUnlocks.rules())
        {
            if (rule.level() == 0)
            {
                continue;
            }
            assertNull(TownHallCap.refusal(false, 1, rule.level()), rule.id() + " could not be placed once unlocked");
            assertNotNull(TownHallCap.refusal(false, rule.level() + 1, rule.level()), "the cap lets " + rule.id() + " pass its town hall");
            assertNull(BuildingUnlocks.hutRefusal(rule.id(), rule.level()), rule.id());
            assertNotNull(BuildingUnlocks.hutRefusal(rule.id(), rule.level() - 1), rule.id());
        }
    }

    @Test
    void theDepotComesBeforeTheCratesItMakes()
    {
        // Crates are asked from level 2 of a building on: the depot that makes them is there from the first level
        assertEquals(1, BuildingUnlocks.levelOf("depot_regional"));
        assertEquals(1, BuildingUnlocks.levelOf("warehouse"));
    }

    @Test
    void theTownHallIsNeverLocked()
    {
        assertNull(BuildingUnlocks.hutRefusal("townhall", 0));
    }

    @Test
    void aHutTheTableDoesNotKnowIsUnlockedFromLevelOne()
    {
        assertFalse(BuildingUnlocks.known("brand_new_hut"));
        assertEquals(1, BuildingUnlocks.levelOf("brand_new_hut"));
        assertEquals(BuildingUnlocks.Group.SERVICES, BuildingUnlocks.groupOf("brand_new_hut"));
        assertNull(BuildingUnlocks.hutRefusal("brand_new_hut", 1));
    }

    /** R52: at any level; it is in no category either. */
    @Test
    void theUniversityIsRefusedAtEveryLevel()
    {
        assertEquals(Set.of("university"), BuildingUnlocks.RETIRES);
        assertFalse(BuildingUnlocks.known("university"));
        for (int level = 0; level <= BuildingUnlocks.MAX_LEVEL; level++)
        {
            assertEquals(BuildingUnlocks.RETIRE_REFUSAL, BuildingUnlocks.hutRefusal("university", level));
        }
    }

    @Test
    void theUniqueHutsAreInTheTable()
    {
        for (final String id : UniqueHuts.ids())
        {
            assertTrue(BuildingUnlocks.known(id), id + " is a unique hut the catalogue could not sort");
        }
    }

    /**
     * Every building the catalogue describes has a category and a level; the University is gone with research.
     */
    @Test
    void everyDescribedBuildingIsInTheTable() throws Exception
    {
        final Set<String> missing = new HashSet<>();
        try (InputStreamReader reader = new InputStreamReader(getClass().getResourceAsStream("/assets/interregne/building_info.json"), StandardCharsets.UTF_8))
        {
            JsonParser.parseReader(reader).getAsJsonObject().keySet().forEach(id -> {
                if (!id.startsWith("_") && !BuildingUnlocks.RETIRES.contains(id) && !BuildingUnlocks.known(id))
                {
                    missing.add(id);
                }
            });
        }
        assertTrue(missing.isEmpty(), "buildings with no category or level: " + missing);
    }

    @Test
    void amenagementsOpenFromTheStartDecorationsAndWallsAtLevelTwo()
    {
        assertEquals(1, BuildingUnlocks.GROUNDS_LEVEL);
        assertEquals(2, BuildingUnlocks.DECORATION_LEVEL);
        assertEquals(2, BuildingUnlocks.WALLS_LEVEL);
        // The town hall's own map has opened from level 2 since the maps were made: the kingdom map follows it
        assertEquals(ColonyMaps.UNLOCK_LEVEL, BuildingUnlocks.MAPS_LEVEL);

        assertNotNull(BuildingUnlocks.wallRefusal(1));
        assertNull(BuildingUnlocks.wallRefusal(2));
        assertNull(BuildingUnlocks.planRefusal(BuildingUnlocks.PlanKind.GROUNDS, 1));
        assertNotNull(BuildingUnlocks.planRefusal(BuildingUnlocks.PlanKind.DECORATION, 1));
        assertNull(BuildingUnlocks.planRefusal(BuildingUnlocks.PlanKind.DECORATION, 2));
        // A Plantation field follows the Plantation it serves: never locked by itself
        assertNull(BuildingUnlocks.planRefusal(BuildingUnlocks.PlanKind.FIELD, 1));
    }

    @Test
    void plansWithoutAHutAreToldApart()
    {
        assertEquals(BuildingUnlocks.PlanKind.FARM_FIELD, BuildingUnlocks.kindOfPlan("fields/wheat", "blockscarecrow", false));
        assertEquals(BuildingUnlocks.PlanKind.FARM_FIELD, BuildingUnlocks.kindOfPlan("decorations/gardens", "oak_planks", true));
        assertEquals(BuildingUnlocks.PlanKind.FIELD, BuildingUnlocks.kindOfPlan("decorations", "blockplantationfield", false));
        assertEquals(BuildingUnlocks.PlanKind.FIELD, BuildingUnlocks.kindOfPlan("fields/plantation", "air", false));
        for (final String folder : List.of("infrastructure/roads", "x/bridge", "rails", "wall", "canal"))
        {
            assertEquals(BuildingUnlocks.PlanKind.GROUNDS, BuildingUnlocks.kindOfPlan(folder, "air", false), folder);
        }
        assertEquals(BuildingUnlocks.PlanKind.DECORATION, BuildingUnlocks.kindOfPlan("decorations/gardens", "oak_planks", false));
    }

    /**
     * Farm fields are gone (each farm now carries its own): a plan with a scarecrow is refused at every town hall level, and
     * outside any colony too, where the build wand and creative building still reach.
     */
    @Test
    void farmFieldsAreAlwaysRefused()
    {
        for (int level = 0; level <= BuildingUnlocks.MAX_LEVEL; level++)
        {
            assertEquals(BuildingUnlocks.FARM_FIELD_REFUSAL, BuildingUnlocks.planRefusal(BuildingUnlocks.PlanKind.FARM_FIELD, level), "level " + level);
        }
        // No colony: refused before anything reads the colony or the anchor
        assertEquals(BuildingUnlocks.FARM_FIELD_REFUSAL, BuildingUnlocks.refusal(null, null, "fields/wheat/wheatfield1", true));
        // No colony and no scarecrow: nothing is refused
        assertNull(BuildingUnlocks.refusal(null, null, "fields/plantation/sugarcane1", false));
    }

    @Test
    void plantationFieldsAreNeverRefused()
    {
        final BuildingUnlocks.PlanKind kind = BuildingUnlocks.kindOfPlan("agriculture/plantation", "blockplantationfield", false);
        assertEquals(BuildingUnlocks.PlanKind.FIELD, kind);
        // From the first town hall level on, as before: a colony always has its town hall
        for (int level = 1; level <= BuildingUnlocks.MAX_LEVEL; level++)
        {
            assertNull(BuildingUnlocks.planRefusal(kind, level), "level " + level);
        }
    }
}
