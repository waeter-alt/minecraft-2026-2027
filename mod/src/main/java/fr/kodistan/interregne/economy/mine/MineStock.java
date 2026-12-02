package fr.kodistan.interregne.economy.mine;

/**
 * The arithmetic of a mine's stock, free of Minecraft so the unit tests can check it: what it produces, what can be
 * collected into the treasury, how big its gold heaps are. Stock in thousandths of a Couronne ({@link MineTuning#MILLI}).
 */
public final class MineStock
{
    private static final double TICKS_PER_HOUR = 20 * 3600;

    private MineStock()
    {
    }

    /**
     * The stock after {@code ticks} of work at this level: the hourly rate divided by the workers' slowdown (1 = fed and
     * healthy, see Malus), never above the level's cap. A stock already above the cap (the mine lost a level) is kept.
     */
    public static long produce(final long stockMilli, final int level, final double slowdown, final long ticks)
    {
        final long cap = MineTuning.stockCap(level) * MineTuning.MILLI;
        if (stockMilli >= cap || ticks <= 0)
        {
            return stockMilli;
        }
        final double gain = MineTuning.ratePerHour(level) * (double) MineTuning.MILLI * ticks / TICKS_PER_HOUR / Math.max(1.0, slowdown);
        return Math.min(cap, stockMilli + (long) gain);
    }

    /**
     * Whole Couronnes the treasury can take from this stock: all of them, or only what fits in its room. The rest stays
     * in the mine.
     */
    public static long collectable(final long stockMilli, final long room)
    {
        return Math.max(0, Math.min(stockMilli / MineTuning.MILLI, room));
    }

    /**
     * A collect with a bonus: {@code base} Couronnes leave the mine and {@code bonus} more are created on top.
     */
    public record Collect(long base, long bonus)
    {
        public long total()
        {
            return base + bonus;
        }
    }

    /**
     * What a collect with a bonus of {@code percent} pays: the base leaves the mine, the bonus is added on top, and both
     * together never pass the treasury's room. Whatever does not fit stays in the mine, so a game never loses gold.
     */
    public static Collect collect(final long stockMilli, final long room, final int percent)
    {
        final long whole = Math.max(0, stockMilli / MineTuning.MILLI);
        final int pct = Math.max(0, percent);
        final long base = Math.max(0, Math.min(whole, Math.max(0, room) * 100 / (100 + pct)));
        return new Collect(base, base * pct / 100);
    }

    /**
     * The nuggets a game's report is worth to the server, or -1 to refuse it: it must come between {@link MineTuning#GAME_MIN_MS}
     * and {@link MineTuning#GAME_MAX_MS} after the game's start, with no more hits than shots; hits are brought down to
     * {@link MineTuning#MAX_PLAUSIBLE_HITS}.
     */
    public static int acceptedHits(final long elapsedMs, final int hits, final int shots)
    {
        if (elapsedMs < MineTuning.GAME_MIN_MS || elapsedMs > MineTuning.GAME_MAX_MS || hits < 0 || shots < hits)
        {
            return -1;
        }
        return Math.min(hits, MineTuning.MAX_PLAUSIBLE_HITS);
    }

    /**
     * The stage (0 = nothing, up to {@code maxStage}) of each gold heap, filled in order: one heap grows to its last stage
     * before the next one shows, so a full mine shows every heap at its biggest. Any gold shows at least one small heap.
     */
    public static int[] heaps(final long stockMilli, final long capCouronnes, final int slots, final int maxStage)
    {
        final int[] stages = new int[slots];
        final long units = (long) slots * maxStage;
        final long cap = capCouronnes * MineTuning.MILLI;
        final long filled = stockMilli < MineTuning.MILLI ? 0 : cap <= 0 ? units : Math.min(units, (stockMilli * units + cap - 1) / cap);
        for (int i = 0; i < slots; i++)
        {
            stages[i] = (int) Math.clamp(filled - (long) i * maxStage, 0, maxStage);
        }
        return stages;
    }
}
