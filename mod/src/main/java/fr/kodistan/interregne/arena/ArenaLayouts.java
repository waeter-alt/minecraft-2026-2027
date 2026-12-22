package fr.kodistan.interregne.arena;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The {@link ArenaLayout} of each arena, read with its file by {@link Arenas}. The GameTests put their own with
 * {@link #override} (positions relative to the test), which wins over the file until {@link #clearOverride}.
 */
public final class ArenaLayouts
{
    private static volatile Map<String, ArenaLayout> loaded = Map.of();
    private static final Map<String, ArenaLayout> OVERRIDES = new ConcurrentHashMap<>();

    private ArenaLayouts()
    {
    }

    /** The arena's layout, {@link ArenaLayout#EMPTY} when its file has none (or it is not loaded). */
    public static ArenaLayout get(final String id)
    {
        final ArenaLayout override = OVERRIDES.get(id);
        if (override != null)
        {
            return override;
        }
        return loaded.getOrDefault(id, ArenaLayout.EMPTY);
    }

    /** The file's layout, whatever a test overrides (to find what an earlier real layout left in the world). */
    public static ArenaLayout fromFile(final String id)
    {
        return loaded.getOrDefault(id, ArenaLayout.EMPTY);
    }

    public static ArenaLayout get(final ArenaDefinition arena)
    {
        return get(arena.id());
    }

    /** For the GameTests: this layout instead of the file's, until {@link #clearOverride}. */
    public static void override(final String id, final ArenaLayout layout)
    {
        OVERRIDES.put(id, layout);
    }

    public static void clearOverride(final String id)
    {
        OVERRIDES.remove(id);
    }

    /** Every file read again (a /reload): replaces the whole table. */
    static void set(final Map<String, ArenaLayout> layouts)
    {
        loaded = Map.copyOf(layouts);
    }
}
