package fr.kodistan.interregne.client.build;

/**
 * Le clic droit des vues aériennes (R31, demande de Duncan) : un cran en arrière par clic dans ce qui est en prévisualisation,
 * puis le catalogue quand il ne reste rien. Rien à voir avec Ctrl+Z, qui annule la dernière action et n'ouvre jamais le
 * catalogue. Les vues décrivent où en est le joueur, cette classe dit quoi faire.
 */
public final class ClicDroit
{
    public enum Cran
    {
        RIEN,
        /** Le bâtiment posé revient à la souris. */
        REPRENDRE,
        /** Le bâtiment à la souris est lâché, et le catalogue s'ouvre dans le même clic. */
        LACHER,
        /** La dernière étape du tracé (point du chemin ; porte, fermeture ou tour de la muraille) s'en va. */
        RETIRER,
        CATALOGUE
    }

    private ClicDroit()
    {
    }

    /**
     * @param catalogue faux pour le camp et le navire, qui n'en ont pas
     * @param pose      le fantôme est posé, « Reprendre / Construire » est affiché
     * @param enMain    il suit la souris (faux les mains vides, un chantier regardé, un plan qui charge)
     */
    public static Cran batiment(final boolean catalogue, final boolean pose, final boolean enMain)
    {
        return pose ? Cran.REPRENDRE : !catalogue ? Cran.RIEN : enMain ? Cran.LACHER : Cran.CATALOGUE;
    }

    public static Cran chemin(final int points)
    {
        return points > 0 ? Cran.RETIRER : Cran.CATALOGUE;
    }

    /** Jamais un coup de pinceau d'annulé. */
    public static Cran terrain(final boolean brosseTenue)
    {
        return brosseTenue ? Cran.RIEN : Cran.CATALOGUE;
    }

    /**
     * @param tient      une tour ou une porte est tenue au clic gauche
     * @param enChantier la muraille se bâtit : son tracé ne bouge plus
     * @param etapes     il reste une étape à lui à retirer (une muraille déjà bâtie n'en est pas une)
     */
    public static Cran muraille(final boolean tient, final boolean enChantier, final boolean etapes)
    {
        return tient ? Cran.RIEN : !enChantier && etapes ? Cran.RETIRER : Cran.CATALOGUE;
    }
}
