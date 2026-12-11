package fr.kodistan.interregne.region;

/**
 * The arithmetic of a Dépôt régional's reserve, free of Minecraft so the unit tests can check it: its cap, what it
 * produces, what cashing it sends to the warehouse (bonus and carried thousandths included), and how the server judges
 * a game of La récolte.
 */
public final class DepotReserve
{
    private DepotReserve()
    {
    }

    /**
     * The reserve's cap at this level, the level brought into [1, 5] (and into the array).
     */
    public static int cap(final int[] caps, final int level)
    {
        if (caps.length == 0)
        {
            return 0;
        }
        final int index = Math.clamp(level, 1, Math.min(5, caps.length)) - 1;
        return Math.max(0, caps[index]);
    }

    /**
     * A production round: the new stock and progress, and how many crates were made.
     */
    public record Produced(int stock, long progress, int made)
    {
    }

    /**
     * Adds {@code elapsed} ticks of work: one crate per {@code interval}, never past the cap. A full reserve stops
     * production and keeps its progress at one interval, so a crate is ready as soon as room is made. A stock already
     * above the cap (cap lowered, level lost) is kept as is.
     */
    public static Produced produce(final int stock, final int cap, final long progress, final long elapsed, final int interval)
    {
        final int step = Math.max(1, interval);
        long p = progress + Math.max(0, elapsed);
        final int made = (int) Math.min(p / step, Math.max(0, cap - stock));
        p -= (long) made * step;
        final int newStock = stock + made;
        if (newStock >= cap)
        {
            p = Math.min(p, step);
        }
        return new Produced(newStock, p, made);
    }

    /**
     * A cash: {@code base} crates leave the reserve, {@code sent} reach the warehouse ({@code bonus} of them created by the
     * game), and {@code carry} thousandths wait for the next cash.
     */
    public record Cash(int base, int sent, int bonus, int carry)
    {
    }

    /**
     * What cashing {@code stock} crates with {@code percent} bonus sends to a warehouse that can take {@code room} crates.
     * Each crate is worth 10 × (100 + percent) thousandths; fractions are carried. Whatever does not fit stays in the
     * reserve: the base is the biggest one whose result fits in the room.
     */
    public static Cash cash(final int stock, final int carry, final int percent, final int room)
    {
        final int s = Math.max(0, stock);
        final long c = Math.clamp(carry, 0, DepotTuning.MILLI - 1);
        final long unit = 10L * (100 + Math.max(0, percent));
        final long r = Math.max(0, room);
        final long raw = s * unit + c;
        final int base;
        final long total;
        if (raw / DepotTuning.MILLI <= r)
        {
            base = s;
            total = raw;
        }
        else
        {
            base = (int) Math.min(s, (r * DepotTuning.MILLI + DepotTuning.MILLI - 1 - c) / unit);
            total = base * unit + c;
        }
        final int sent = (int) (total / DepotTuning.MILLI);
        return new Cash(base, sent, sent - base, (int) (total % DepotTuning.MILLI));
    }

    /**
     * The cash to apply once the warehouse really took {@code stored} crates (fewer than planned): the cash fitted to that
     * room, except that if the warehouse took one crate more than its base pays for, that crate counts as bonus and the
     * carry is reset. The player never loses a crate.
     */
    public static Cash settle(final int stock, final int carry, final int percent, final int stored)
    {
        final Cash fit = cash(stock, carry, percent, stored);
        if (fit.sent() < stored)
        {
            return new Cash(fit.base(), stored, stored - fit.base(), 0);
        }
        return fit;
    }

    /**
     * The catches a game's report is worth to the server, or -1 to refuse it: it must come between
     * {@link DepotTuning#GAME_MIN_MS} and {@link DepotTuning#GAME_MAX_MS} after the game's start, with no negative count.
     * Catches are brought down to {@link DepotTuning#MAX_PLAUSIBLE_CATCHES}, never refused for being too many.
     */
    public static int acceptedCatches(final long elapsedMs, final int catches, final int missed)
    {
        if (elapsedMs < DepotTuning.GAME_MIN_MS || elapsedMs > DepotTuning.GAME_MAX_MS || catches < 0 || missed < 0)
        {
            return -1;
        }
        return Math.min(catches, DepotTuning.MAX_PLAUSIBLE_CATCHES);
    }
}
