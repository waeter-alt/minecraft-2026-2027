package fr.kodistan.interregne.cite.jeux;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The archery range's board of the best shooters: each player's best score, kept with the world. A game that beats the
 * best score of the whole board is a record and pays a bonus per point gained over the old record, capped at {@link #PRIME_MAX} per game.
 */
public final class ArcheryScores extends SavedData
{
    private static final String NAME = "interregne_tir_scores";

    /** Couronnes paid for each point a new record is above the old one. */
    public static final long PRIME_PER_POINT = 20;

    /** The most one game's record can pay (Duncan, 2026-12-22): a first record on an empty board would pay its whole score. */
    public static final long PRIME_MAX = 100;

    /** How many shooters the board shows. */
    public static final int BOARD = 10;

    public record Entry(UUID player, String name, int score)
    {
    }

    /**
     * What a finished game did to the board: the rank it reached (1 = first, 0 = not better than the player's own best),
     * whether it is a record, and the bonus paid.
     */
    public record Result(int rank, boolean record, long prime, int previousBest)
    {
    }

    private final Map<UUID, Entry> best = new LinkedHashMap<>();

    public static ArcheryScores get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ArcheryScores::new, ArcheryScores::load, null), NAME);
    }

    /**
     * The best shooters, best first.
     */
    public List<Entry> top(final int count)
    {
        final List<Entry> all = new ArrayList<>(best.values());
        all.sort(Comparator.comparingInt(Entry::score).reversed().thenComparing(Entry::name));
        return all.subList(0, Math.min(count, all.size()));
    }

    /**
     * The best score of the whole board (0 when empty).
     */
    public int record()
    {
        return best.values().stream().mapToInt(Entry::score).max().orElse(0);
    }

    public int bestOf(final UUID player)
    {
        final Entry e = best.get(player);
        return e == null ? 0 : e.score;
    }

    /**
     * The bonus of a score over the old record: so much per point above it, capped per game.
     */
    public static long prime(final int score, final int previousRecord)
    {
        return Math.min(PRIME_MAX, PRIME_PER_POINT * Math.max(0, score - previousRecord));
    }

    /**
     * Enters a finished game's score.
     */
    public Result submit(final UUID player, final String name, final int score)
    {
        final int previousBest = record();
        final boolean record = score > previousBest;
        final long prime = record ? prime(score, previousBest) : 0;
        final Entry own = best.get(player);
        int rank = 0;
        if (own == null || score > own.score)
        {
            best.put(player, new Entry(player, name, score));
            setDirty();
            final List<Entry> all = top(Integer.MAX_VALUE);
            for (int i = 0; i < all.size(); i++)
            {
                if (all.get(i).player().equals(player))
                {
                    rank = i + 1;
                }
            }
        }
        else if (!own.name.equals(name))
        {
            best.put(player, new Entry(player, name, own.score));
            setDirty();
        }
        return new Result(rank, record, prime, previousBest);
    }

    private static ArcheryScores load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ArcheryScores scores = new ArcheryScores();
        final ListTag list = tag.getList("scores", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++)
        {
            final CompoundTag e = list.getCompound(i);
            final UUID id = e.getUUID("id");
            scores.best.put(id, new Entry(id, e.getString("name"), e.getInt("score")));
        }
        return scores;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final Entry e : best.values())
        {
            final CompoundTag t = new CompoundTag();
            t.putUUID("id", e.player);
            t.putString("name", e.name);
            t.putInt("score", e.score);
            list.add(t);
        }
        tag.put("scores", list);
        return tag;
    }
}
