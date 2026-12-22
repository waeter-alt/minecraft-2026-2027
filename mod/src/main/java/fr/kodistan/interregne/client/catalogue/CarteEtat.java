package fr.kodistan.interregne.client.catalogue;

/**
 * What a catalogue card tells the player. A "✔" must mean "you cannot place another": only a building the town may have once, or
 * has all it is allowed, ends greyed at the bottom. A house (rebuildable) carries no mark at all, built or not.
 */
public enum CarteEtat
{
    /** Can be placed: normal card, no mark. */
    POSABLE,
    /** Waits for a higher town hall level or a requirement. */
    VERROUILLE,
    /** Unique and already built (or under construction), or quota reached: greyed, last, with its status. */
    PLUS_POSABLE;

    public static CarteEtat de(final boolean unique, final int construits, final boolean quotaAtteint, final boolean verrouille)
    {
        if ((unique && construits > 0) || quotaAtteint)
        {
            return PLUS_POSABLE;
        }
        return verrouille ? VERROUILLE : POSABLE;
    }
}
