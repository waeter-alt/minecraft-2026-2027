package fr.kodistan.interregne.music;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/**
 * Which sound events make up each pool, and how a track is drawn from one. Pure logic, no Minecraft in it.
 * <p>
 * A pool is not listed anywhere: it is every sound event of the mod called {@code music.<pool>.<track>} in a
 * {@code sounds.json} (the mod's own, or the resource pack that carries the real files). Adding a track is one entry
 * there, nothing in the code.
 */
public final class TrackPools
{
    /**
     * Pool of the imperial city's theme.
     */
    public static final String CITY = "cite";
    /**
     * Pool of the imperial domain's theme, around the city.
     */
    public static final String DOMAIN = "domaine";
    /**
     * Pool of the imperial palace's theme (platform and great stair, from the middle of the stair up).
     */
    public static final String PALACE = "palais";
    /**
     * Pools of the three dungeons, one theme each, looped for as long as the player is inside.
     */
    public static final String DUNGEON_1 = "donjon_1";
    public static final String DUNGEON_2 = "donjon_2";
    public static final String DUNGEON_3 = "donjon_3";
    /**
     * Every pool that has one looped theme taken up again where it was left, in the order of the sources.
     */
    public static final List<String> THEME_POOLS = List.of(CITY, DOMAIN, PALACE, DUNGEON_1, DUNGEON_2, DUNGEON_3);
    /**
     * Pool played inside the colonies.
     */
    public static final String COLONY = "colonie";
    /**
     * The creative-mode tracks of Minecraft, added to the survival music.
     */
    public static final String CREATIVE = "creatif";
    /**
     * Pool of the mini-games of the city (the archery range...): each game asks for its own track by name.
     */
    public static final String MINIGAME = "minijeu";

    /**
     * A track named like this is a stand-in (a Minecraft track used while the real file is missing). It is dropped
     * from its pool as soon as the pool has one real track.
     */
    public static final String PLACEHOLDER_PREFIX = "placeholder_";

    private static final String EVENT_PREFIX = "music.";
    /**
     * The one track of each arena (arena id to track name), looped as long as the fight lasts.
     */
    private static final Map<String, String> ARENA_TRACKS = Map.of(
      "tenebres", "megalomaniac",
      "piege", "spider_eggs",
      "feu", "karacho",
      "jungle", "starjunk_lx_777",
      "abysses", "starjunk_groove_district",
      "portes", "starjunk_grimestar",
      "croissant", "blizzard_kalopsia");

    private TrackPools()
    {
    }

    /**
     * The pool of dungeon n (1 to 3), null for another number.
     */
    @Nullable
    public static String dungeon(final int n)
    {
        return switch (n)
        {
            case 1 -> DUNGEON_1;
            case 2 -> DUNGEON_2;
            case 3 -> DUNGEON_3;
            default -> null;
        };
    }

    /**
     * Whether a sound event path ({@code music.colonie.village_1}) belongs to the pool.
     */
    public static boolean belongs(final String eventPath, final String pool)
    {
        return eventPath.startsWith(EVENT_PREFIX + pool + ".") && eventPath.length() > (EVENT_PREFIX + pool + ".").length();
    }

    public static boolean isPlaceholder(final String eventPath, final String pool)
    {
        return belongs(eventPath, pool) && eventPath.substring((EVENT_PREFIX + pool + ".").length()).startsWith(PLACEHOLDER_PREFIX);
    }

    /**
     * The tracks of a pool among all the mod's sound event paths, sorted by name (a stable order, whatever the order
     * the resource packs were read in). Stand-ins are left out once the pool has a real track.
     */
    public static List<String> tracks(final Collection<String> eventPaths, final String pool)
    {
        final List<String> all = new ArrayList<>();
        final List<String> real = new ArrayList<>();
        for (final String path : eventPaths)
        {
            if (belongs(path, pool))
            {
                all.add(path);
                if (!isPlaceholder(path, pool))
                {
                    real.add(path);
                }
            }
        }
        final List<String> chosen = real.isEmpty() ? all : real;
        chosen.sort(String::compareTo);
        return chosen;
    }

    /**
     * Draws a track at random, never the one drawn just before unless it is the only one.
     *
     * @param nextInt gives a number in {@code [0, bound)}
     * @return null for an empty pool
     */
    @Nullable
    public static String pick(final List<String> pool, @Nullable final String last, final IntUnaryOperator nextInt)
    {
        if (pool.isEmpty())
        {
            return null;
        }
        if (pool.size() == 1)
        {
            return pool.get(0);
        }
        final int lastIndex = last == null ? -1 : pool.indexOf(last);
        if (lastIndex < 0)
        {
            return pool.get(nextInt.applyAsInt(pool.size()));
        }
        // Draw among the others only: shifting past the last one's place keeps every other track equally likely
        final int index = nextInt.applyAsInt(pool.size() - 1);
        return pool.get(index >= lastIndex ? index + 1 : index);
    }

    /**
     * The city plays one theme, in a loop, and so does its domain: the first of the pool in name order.
     */
    @Nullable
    public static String theme(final List<String> pool)
    {
        return pool.isEmpty() ? null : pool.get(0);
    }

    /**
     * The track a mini-game asks for ({@code music.minijeu.<name>}), else the first of the pool, so a game whose own
     * track is missing still has music when the pool has any.
     *
     * @return null for an empty pool: the game is played in silence
     */
    @Nullable
    public static String minigameTrack(final List<String> minigamePool, final String name)
    {
        final String wanted = EVENT_PREFIX + MINIGAME + "." + name;
        return minigamePool.contains(wanted) ? wanted : theme(minigamePool);
    }

    /**
     * The track of an arena among the arena pool. An arena without a track of its own, or whose file is missing, gets
     * the first of the pool rather than silence.
     */
    @Nullable
    public static String arenaTrack(final List<String> arenaPool, final String arenaId)
    {
        final String own = ARENA_TRACKS.get(arenaId);
        for (final String path : arenaPool)
        {
            if (own != null && path.endsWith("." + own))
            {
                return path;
            }
        }
        return theme(arenaPool);
    }

    /**
     * Whether Minecraft's music chosen here can have the creative tracks mixed into it: the generic survival music and
     * the overworld biomes' music, not the Nether, the End, the water or the deep dark, whose mood is part of the place.
     */
    public static boolean creativeMixesInto(final String eventPath)
    {
        return eventPath.equals("music.game")
                 || (eventPath.startsWith("music.overworld.") && !eventPath.equals("music.overworld.deep_dark"));
    }
}
