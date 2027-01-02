package fr.kodistan.interregne.client.arena.match;

/**
 * A capture's bar between two packets: the server sends one a second, the bar runs on at the pace of the last two, so it
 * never moves in jerks. Pure.
 */
final class BarreLissee
{
    /** Without news for longer, it stops where it is. */
    private static final long PROLONGE_MS = 1200;

    private String cle = "";
    private Object etat;
    private float avant = -1;
    private long avantA;
    private float derniere;
    private long derniereA;
    private float montree;

    /**
     * @param cle    what it is the bar of: another one starts afresh
     * @param etat   the packet the value was read in
     * @param figee  nobody moves it (contested)
     */
    float valeur(final String cle, final Object etat, final float recue, final boolean figee, final long now)
    {
        if (!cle.equals(this.cle))
        {
            this.cle = cle;
            this.etat = etat;
            avant = -1;
            derniere = recue;
            derniereA = now;
            montree = recue;
            return recue;
        }
        if (etat != this.etat)
        {
            this.etat = etat;
            avant = derniere;
            avantA = derniereA;
            derniere = recue;
            derniereA = now;
        }
        float but = derniere;
        if (!figee && avant >= 0 && derniereA > avantA && now - derniereA < PROLONGE_MS)
        {
            but += (derniere - avant) / (derniereA - avantA) * (now - derniereA);
        }
        but = Math.clamp(but, 0F, 1F);
        montree = Math.abs(but - montree) > 0.3F ? but : montree + (but - montree) * 0.2F;
        return montree;
    }
}
