package fr.kodistan.interregne.terrain;

/**
 * Quelle surface poser sur un sol refait (conception v2, 2.1). Pur : aucune classe Minecraft, {@link Terrassier} traduit
 * les blocs en codes et les codes en blocs.
 * <p>
 * Retour de Duncan sur la v1 : « je veux pas de vieille terre moche, on met de la vraie herbe ». Une peau vivante est
 * gardée ; une peau morte (terre nue sous un tronc ou un surplomb, gravier, roche, bloc inconnu) prend celle du lieu.
 */
public enum Peau
{
    HERBE(true),
    SABLE(true),
    SABLE_ROUGE(true),
    NEIGE(true),
    ROCHE(false),
    GRAVIER(false),
    TERRE_CUITE(true),
    MYCELIUM(true),
    PODZOL(true),
    /** Terre nue, stérile, racinaire, boue. */
    TERRE(false),
    AUTRE(false);

    /** Rayon du voisinage que {@link Terrassier} lit autour d'une colonne dont la peau est morte. */
    public static final int RAYON = 4;

    private final boolean vivante;

    Peau(final boolean vivante)
    {
        this.vivante = vivante;
    }

    /** Une peau qu'on garde telle quelle : celle du lieu. */
    public boolean vivante()
    {
        return vivante;
    }

    /**
     * La peau à poser sur une colonne.
     *
     * @param peau      la peau qu'elle porte aujourd'hui
     * @param voisinage les peaux des colonnes voisines (rayon {@value #RAYON}), sans ordre ; vide si rien n'est connu
     * @return {@code peau} si elle est vivante ; sinon la roche si plus de la moitié du voisinage est de la roche (flanc
     * de montagne nu) ; sinon la peau vivante la plus fréquente du voisinage ; sinon l'herbe
     */
    public static Peau choisir(final Peau peau, final Iterable<Peau> voisinage)
    {
        if (peau.vivante)
        {
            return peau;
        }
        final int[] compte = new int[values().length];
        int total = 0;
        for (final Peau v : voisinage)
        {
            compte[v.ordinal()]++;
            total++;
        }
        if (2 * compte[ROCHE.ordinal()] > total)
        {
            return ROCHE;
        }
        Peau choisie = HERBE;
        int max = 0;
        // À égalité, la première de la liste : l'herbe d'abord
        for (final Peau v : values())
        {
            if (v.vivante && compte[v.ordinal()] > max)
            {
                max = compte[v.ordinal()];
                choisie = v;
            }
        }
        return choisie;
    }
}
