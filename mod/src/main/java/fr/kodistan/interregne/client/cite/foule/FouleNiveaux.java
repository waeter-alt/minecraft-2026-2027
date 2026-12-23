package fr.kodistan.interregne.client.cite.foule;

import java.util.Arrays;

/**
 * Which level of detail each passer-by gets this frame, with no game class so JUnit checks it alone. Only those the
 * camera sees are drawn. The nearest ones, up to {@link #budget}, get the model: animated closer than {@link #proche}
 * blocks, limbs still up to {@link #moyen}. Every other one seen, up to {@link #loin}, is an impostor (a flat picture
 * facing the camera), which costs next to nothing and does not count in the budget.
 */
public final class FouleNiveaux
{
    public static final byte CACHE = 0;
    public static final byte PROCHE = 1;
    public static final byte MOYEN = 2;
    public static final byte IMPOSTEUR = 3;

    /** The settings measured in mod/docs/cite-imperiale-foule.md (budget 160, model animated within 24, still to 48). */
    public static final FouleNiveaux DEFAUT = new FouleNiveaux(160, 24, 48, 128);

    public final int budget;
    public final double proche;
    public final double moyen;
    public final double loin;

    private long[] tri = new long[0];

    public FouleNiveaux(final int budget, final double proche, final double moyen, final double loin)
    {
        this.budget = budget;
        this.proche = proche;
        this.moyen = moyen;
        this.loin = loin;
    }

    /**
     * Fills {@code niveaux} for the first {@code n} passers-by from their squared distance to the camera and whether the
     * camera sees them; returns how many get the model.
     */
    public int choisir(final double[] distance2, final boolean[] visible, final int n, final byte[] niveaux)
    {
        final double proche2 = proche * proche;
        final double moyen2 = moyen * moyen;
        final double loin2 = loin * loin;
        if (tri.length < n)
        {
            tri = new long[Math.max(n, 16)];
        }
        int candidats = 0;
        for (int i = 0; i < n; i++)
        {
            if (!visible[i] || distance2[i] > loin2)
            {
                niveaux[i] = CACHE;
            }
            else if (distance2[i] <= moyen2)
            {
                // Distance in the high bits (a float's bits order like the float for positive values), index in the low
                tri[candidats++] = ((long) Float.floatToIntBits((float) distance2[i]) << 32) | i;
                niveaux[i] = IMPOSTEUR;
            }
            else
            {
                niveaux[i] = IMPOSTEUR;
            }
        }
        Arrays.sort(tri, 0, candidats);
        final int detail = Math.min(budget, candidats);
        for (int k = 0; k < detail; k++)
        {
            final int i = (int) tri[k];
            niveaux[i] = distance2[i] <= proche2 ? PROCHE : MOYEN;
        }
        return detail;
    }
}
