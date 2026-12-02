package fr.kodistan.interregne.colony;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Huts a colony may have several of, but only as many as its town hall's level allows: the Mine à couronnes (Duncan,
 * 2026-12-02: one from the start, a second at town hall level 3, a third at level 5). Same family as {@link UniqueHuts} (one
 * only), refused when the blueprint is put down ({@code SurvivalHandlerMixin}) and greyed in the catalogue with the level
 * that allows one more. A copy still being built counts.
 */
public final class HutQuotas
{
    /**
     * Building id (registry path) to how many copies a town hall of level 1 to 5 allows (index 0 = level 1).
     */
    private static final Map<String, int[]> MAX_BY_TOWN_HALL = Map.of("mine_couronnes", new int[] {1, 1, 2, 2, 3});

    /**
     * How the messages name one copy and several.
     */
    private static final Map<String, String[]> NAMES = Map.of("mine_couronnes", new String[] {"mine à couronnes", "mines à couronnes"});

    private HutQuotas()
    {
    }

    public static boolean has(final String buildingId)
    {
        return MAX_BY_TOWN_HALL.containsKey(buildingId);
    }

    /**
     * How many copies a town hall of this level allows; no limit for a hut without a quota. Below level 1 (no town hall) it
     * reads as level 1: the unlock table, not this one, says the hut is not yet open.
     */
    public static int max(final String buildingId, final int townHallLevel)
    {
        final int[] table = MAX_BY_TOWN_HALL.get(buildingId);
        if (table == null)
        {
            return Integer.MAX_VALUE;
        }
        return table[Math.clamp(townHallLevel, 1, table.length) - 1];
    }

    /**
     * The next town hall level that allows one more copy, or -1 when this one already allows the most.
     */
    public static int nextLevel(final String buildingId, final int townHallLevel)
    {
        final int[] table = MAX_BY_TOWN_HALL.get(buildingId);
        if (table == null)
        {
            return -1;
        }
        final int now = max(buildingId, townHallLevel);
        for (int level = Math.max(townHallLevel, 0) + 1; level <= table.length; level++)
        {
            if (table[level - 1] > now)
            {
                return level;
            }
        }
        return -1;
    }

    public static boolean atQuota(final String buildingId, final int count, final int townHallLevel)
    {
        return has(buildingId) && count >= max(buildingId, townHallLevel);
    }

    private static String name(final String buildingId, final int count)
    {
        final String[] names = NAMES.getOrDefault(buildingId, new String[] {buildingId, buildingId});
        return count > 1 ? names[1] : names[0];
    }

    /**
     * The sentence for one copy too many: the level that allows another, or that the colony has the most it can ever have.
     */
    public static String message(final String buildingId, final int townHallLevel)
    {
        final int max = max(buildingId, townHallLevel);
        final int next = nextLevel(buildingId, townHallLevel);
        if (next < 0)
        {
            return "Une colonie a au plus " + max + " " + name(buildingId, max) + " : la vôtre les a toutes.";
        }
        return "Votre hôtel de ville (niveau " + townHallLevel + ") permet " + max + " " + name(buildingId, max) + " : améliorez-le au niveau "
          + next + " pour en rajouter.";
    }

    /**
     * What a full catalogue card says: the level that allows one more, or the count when no level allows more. Not decided by
     * Duncan for the second case (town hall at its top with every copy built).
     */
    public static String cardText(final String buildingId, final int count, final int townHallLevel)
    {
        final int next = nextLevel(buildingId, townHallLevel);
        return next < 0 ? count + " / " + max(buildingId, townHallLevel) + " (maximum)" : "Améliorer au niveau " + next + " pour en rajouter";
    }

    /**
     * The same, short, for a card too narrow for {@link #cardText} on two lines.
     */
    public static String cardShort(final String buildingId, final int count, final int townHallLevel)
    {
        final int next = nextLevel(buildingId, townHallLevel);
        return next < 0 ? count + " / " + max(buildingId, townHallLevel) : "Hôtel niv. " + next;
    }

    /**
     * Why this hut cannot be placed in the colony, or null when it can: the colony already has as many as its town hall allows,
     * construction sites included.
     */
    @Nullable
    public static String refusal(@Nullable final IColony colony, final Block block)
    {
        if (colony == null || !(block instanceof AbstractBlockHut<?> hut))
        {
            return null;
        }
        final String id = hut.getBuildingEntry().getRegistryName().getPath();
        if (!has(id))
        {
            return null;
        }
        int count = 0;
        for (final IBuilding existing : colony.getBuildingManager().getBuildings().values())
        {
            if (existing.getBuildingType() == hut.getBuildingEntry())
            {
                count++;
            }
        }
        final int townHall = BuildingUnlocks.townHallLevel(colony);
        return atQuota(id, count, townHall) ? message(id, townHall) : null;
    }
}
