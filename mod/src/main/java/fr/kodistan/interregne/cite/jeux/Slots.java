package fr.kodistan.interregne.cite.jeux;

import java.util.random.RandomGenerator;

/**
 * The slot machine of the casino: three reels with the same weighted symbols. Three alike pay a multiple of the stake,
 * two cherries pay double, and three gems are the jackpot: a rare item (see {@link GrosLots}) on top of the usual
 * payout. The odds are set so that, over a long time, the machine keeps about one Couronne in nine ({@link #returnRate()}).
 */
public final class Slots
{
    public enum Symbol
    {
        CERISE("Cerise", 8, 5),
        POMME("Pomme", 6, 10),
        CLOCHE("Cloche", 4, 18),
        EPEE("Épée", 3, 30),
        COURONNE("Couronne", 2, 60),
        GEMME("Gemme", 2, 25);

        private final String label;
        private final int    weight;
        private final int    triple;

        Symbol(final String label, final int weight, final int triple)
        {
            this.label = label;
            this.weight = weight;
            this.triple = triple;
        }

        public String label()
        {
            return label;
        }

        /** Chances out of {@link #TOTAL_WEIGHT} for a reel to stop on it. */
        public int weight()
        {
            return weight;
        }

        /** What three of them pay, in times the stake. */
        public int triple()
        {
            return triple;
        }
    }

    public static final int TOTAL_WEIGHT;

    /** Times the stake paid for exactly two cherries. */
    public static final int TWO_CHERRIES = 2;

    static
    {
        int total = 0;
        for (final Symbol s : Symbol.values())
        {
            total += s.weight;
        }
        TOTAL_WEIGHT = total;
    }

    /**
     * One spin: the symbol each reel stops on, what it pays in times the stake, and whether it is the jackpot.
     */
    public record Spin(Symbol[] reels, int multiplier, boolean jackpot)
    {
        public int[] ordinals()
        {
            final int[] out = new int[reels.length];
            for (int i = 0; i < out.length; i++)
            {
                out[i] = reels[i].ordinal();
            }
            return out;
        }
    }

    private Slots()
    {
    }

    public static Symbol reel(final RandomGenerator random)
    {
        int pick = random.nextInt(TOTAL_WEIGHT);
        for (final Symbol s : Symbol.values())
        {
            pick -= s.weight;
            if (pick < 0)
            {
                return s;
            }
        }
        throw new IllegalStateException("weights do not add up");
    }

    public static Spin spin(final RandomGenerator random)
    {
        return result(reel(random), reel(random), reel(random));
    }

    public static Spin result(final Symbol a, final Symbol b, final Symbol c)
    {
        final Symbol[] reels = {a, b, c};
        if (a == b && b == c)
        {
            return new Spin(reels, a.triple, a == Symbol.GEMME);
        }
        int cherries = 0;
        for (final Symbol s : reels)
        {
            if (s == Symbol.CERISE)
            {
                cherries++;
            }
        }
        return new Spin(reels, cherries == 2 ? TWO_CHERRIES : 0, false);
    }

    /**
     * The average payout per Couronne staked, counted over every one of the reels' combinations (the jackpot item is
     * not counted).
     */
    public static double returnRate()
    {
        double total = 0;
        for (final Symbol a : Symbol.values())
        {
            for (final Symbol b : Symbol.values())
            {
                for (final Symbol c : Symbol.values())
                {
                    final double p = (double) a.weight * b.weight * c.weight / ((double) TOTAL_WEIGHT * TOTAL_WEIGHT * TOTAL_WEIGHT);
                    total += p * result(a, b, c).multiplier();
                }
            }
        }
        return total;
    }

    /**
     * Chance of the jackpot on one spin.
     */
    public static double jackpotChance()
    {
        final double p = (double) Symbol.GEMME.weight / TOTAL_WEIGHT;
        return p * p * p;
    }
}
