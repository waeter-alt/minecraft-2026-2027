package fr.kodistan.interregne.production;

/**
 * The figures of the service huts (composter, hospital, school, library), apart from the game so they can be tested:
 * each works on its own by level, and the warehouse's surplus only makes it work better.
 */
public final class ServiceRules
{
    /** Vegetal surplus that makes one compost. */
    public static final int ITEMS_PER_COMPOST = 8;
    /** Compost a farm or florist keeps in store, one used per production cycle. */
    public static final int COMPOST_STORE = 16;
    /** Compost a composter makes with nothing to take, per level and per production cycle. */
    public static final double BASE_COMPOST_PER_LEVEL = 0.25;
    /** Care a hospital gives per level and per production cycle; one cure takes {@link #CARE_PER_CURE}. */
    public static final int CARE_PER_CURE = 10;
    /** XP bonus of a school or library, per level, in percent; the surplus adds half as much again. */
    public static final int XP_PERCENT_PER_LEVEL = 4;
    public static final int XP_SURPLUS_PERCENT_PER_LEVEL = 2;

    private ServiceRules()
    {
    }

    /**
     * Vegetal surplus a composter of this level may take in one cycle.
     */
    public static int compostIntake(final int level, final int perLevel)
    {
        return Math.max(0, level) * Math.max(0, perLevel);
    }

    /**
     * Compost made from this much surplus, plus what was left over last time (in items): {[compost, items left]}.
     */
    public static int[] compostFrom(final int items, final int leftover)
    {
        final int total = Math.max(0, items) + Math.max(0, leftover);
        return new int[] {total / ITEMS_PER_COMPOST, total % ITEMS_PER_COMPOST};
    }

    /**
     * Compost made with nothing to take, in fractions carried over from cycle to cycle: {[compost, fraction left]}.
     */
    public static double[] baseCompost(final int level, final double carried)
    {
        final double total = Math.max(0, carried) + Math.max(0, level) * BASE_COMPOST_PER_LEVEL;
        final int whole = (int) Math.floor(total + 1e-9);
        return new double[] {whole, total - whole};
    }

    /**
     * A farm's or florist's goods with one compost used: half again, at least one more.
     */
    public static int withCompost(final int amount)
    {
        return amount <= 0 ? amount : amount + Math.max(1, amount / 2);
    }

    /**
     * Care a hospital of this level gives in one cycle.
     */
    public static int carePerCycle(final int level)
    {
        return Math.max(0, level);
    }

    /**
     * Cures given out of {@code care} for {@code sick} citizens: {[cures, care left]}. Care is not banked past one cure
     * while nobody is sick, so a quiet hospital does not cure a whole epidemic at once.
     */
    public static int[] cures(final int care, final int sick)
    {
        final int cures = Math.min(Math.max(0, sick), Math.max(0, care) / CARE_PER_CURE);
        final int left = Math.max(0, care) - cures * CARE_PER_CURE;
        return new int[] {cures, sick > cures ? left : Math.min(left, CARE_PER_CURE)};
    }

    /**
     * Seconds between two cures for a hospital of this level, production cycles of {@code cycleSeconds}.
     */
    public static int secondsPerCure(final int level, final int cycleSeconds)
    {
        if (level <= 0)
        {
            return 0;
        }
        return (int) Math.ceil(CARE_PER_CURE / (double) carePerCycle(level)) * cycleSeconds;
    }

    /**
     * Remedies a hospital of this level may use from the surplus in one cycle, one more patient cured at once each.
     */
    public static int remediesPerCycle(final int level)
    {
        return Math.max(0, level);
    }

    /**
     * The XP bonus of a school or library of this level, in percent.
     */
    public static int xpPercent(final int level)
    {
        return Math.max(0, level) * XP_PERCENT_PER_LEVEL;
    }

    /**
     * What paper (school) or books (library) in surplus add to it, in percent.
     */
    public static int xpSurplusPercent(final int level)
    {
        return Math.max(0, level) * XP_SURPLUS_PERCENT_PER_LEVEL;
    }

    /**
     * Experience gained with the town's bonus in percent.
     */
    public static double withBonus(final double xp, final int percent)
    {
        return percent <= 0 || xp <= 0 ? xp : xp * (1 + percent / 100.0);
    }
}
