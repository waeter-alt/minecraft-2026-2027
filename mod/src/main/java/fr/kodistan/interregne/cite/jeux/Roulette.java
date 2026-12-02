package fr.kodistan.interregne.cite.jeux;

import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The roulette: 37 pockets (0 to 36), the zero belongs to the house. One bet per spin: a colour, odd or even, the low or
 * high half, a dozen (pay 3 times the stake), or a single number (36 times). Even-money bets pay 2 times the stake, which
 * leaves the house 1 in 37 over time.
 */
public final class Roulette
{
    public enum Bet
    {
        ROUGE("Rouge", 2), NOIR("Noir", 2), PAIR("Pair", 2), IMPAIR("Impair", 2), MANQUE("1 à 18", 2), PASSE("19 à 36", 2),
        DOUZAINE_1("1 à 12", 3), DOUZAINE_2("13 à 24", 3), DOUZAINE_3("25 à 36", 3), PLEIN("Numéro plein", 36);

        private final String label;
        private final int    multiplier;

        Bet(final String label, final int multiplier)
        {
            this.label = label;
            this.multiplier = multiplier;
        }

        public String label()
        {
            return label;
        }

        /** Times the stake given back (stake included) when the bet wins. */
        public int multiplier()
        {
            return multiplier;
        }

        public static Bet of(final int code)
        {
            final Bet[] all = values();
            return code < 0 || code >= all.length ? null : all[code];
        }
    }

    private static final Set<Integer> RED = Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);

    public static final int POCKETS = 37;

    private Roulette()
    {
    }

    public static int spin(final RandomGenerator random)
    {
        return random.nextInt(POCKETS);
    }

    public static boolean red(final int number)
    {
        return RED.contains(number);
    }

    public static boolean black(final int number)
    {
        return number != 0 && !red(number);
    }

    /**
     * Whether the bet wins on this number ({@code pick} is the number a {@link Bet#PLEIN} is placed on).
     */
    public static boolean wins(final Bet bet, final int pick, final int number)
    {
        if (number == 0)
        {
            return bet == Bet.PLEIN && pick == 0;
        }
        return switch (bet)
        {
            case ROUGE -> red(number);
            case NOIR -> black(number);
            case PAIR -> number % 2 == 0;
            case IMPAIR -> number % 2 == 1;
            case MANQUE -> number <= 18;
            case PASSE -> number >= 19;
            case DOUZAINE_1 -> number <= 12;
            case DOUZAINE_2 -> number >= 13 && number <= 24;
            case DOUZAINE_3 -> number >= 25;
            case PLEIN -> pick == number;
        };
    }

    /**
     * What the bet pays back for this stake on this number: 0 when it loses.
     */
    public static long payout(final Bet bet, final int pick, final int number, final long stake)
    {
        return wins(bet, pick, number) ? stake * bet.multiplier : 0;
    }

    /**
     * The average payout per Couronne staked on a bet, counted over the 37 pockets.
     */
    public static double returnRate(final Bet bet)
    {
        long won = 0;
        for (int number = 0; number < POCKETS; number++)
        {
            won += payout(bet, 17, number, 1);
        }
        return (double) won / POCKETS;
    }
}
