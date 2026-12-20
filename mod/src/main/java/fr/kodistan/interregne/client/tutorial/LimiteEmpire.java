package fr.kodistan.interregne.client.tutorial;

/**
 * When the founder is told he left the Empire (colony.FondationLimites, the distance at which founding is refused): a big
 * message as he crosses the limit, then a quiet mark as long as he is out. Pure: {@code LimiteEmpireTest}.
 * <p>
 * Walking along the limit must not blink: the mark goes {@link #RETOUR} blocks inside, and the big message waits for a real
 * return ({@link #REARME} blocks) before it shows again.
 */
final class LimiteEmpire
{
    enum Etat
    {
        RIEN, MESSAGE, MARQUE
    }

    static final long MESSAGE_MS = 6000;
    static final double RETOUR = 8;
    static final double REARME = 48;

    private boolean dehors;
    private boolean arme = true;
    /** How long the message has been read; a screen over it stops the clock. */
    private long lu = MESSAGE_MS;

    /**
     * @param concerne   the tutorial guides a player without a town
     * @param depassement blocks beyond the limit, negative inside, minus infinity without a limit
     * @param ms         time the HUD was visible since the last call
     */
    Etat maj(final boolean concerne, final double depassement, final long ms)
    {
        if (!concerne || depassement <= -REARME)
        {
            dehors = false;
            arme = true;
            lu = MESSAGE_MS;
            return Etat.RIEN;
        }
        if (depassement > 0)
        {
            if (!dehors && arme)
            {
                lu = 0;
                arme = false;
                dehors = true;
                return Etat.MESSAGE;
            }
            dehors = true;
        }
        else if (depassement <= -RETOUR)
        {
            dehors = false;
            lu = MESSAGE_MS;
        }
        lu = Math.min(MESSAGE_MS, lu + ms);
        return !dehors ? Etat.RIEN : lu < MESSAGE_MS ? Etat.MESSAGE : Etat.MARQUE;
    }

    long lu()
    {
        return lu;
    }
}
