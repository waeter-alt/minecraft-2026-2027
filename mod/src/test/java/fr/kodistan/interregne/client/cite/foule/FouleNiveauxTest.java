package fr.kodistan.interregne.client.cite.foule;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The crowd's levels of detail: model only for the nearest within budget, animated only close by, impostors beyond,
 * nothing for what the camera does not see or what is too far.
 */
class FouleNiveauxTest
{
    private static final FouleNiveaux N = new FouleNiveaux(3, 24, 48, 128);

    private static byte[] choisir(final FouleNiveaux niveaux, final double[] distances, final boolean[] vus)
    {
        final double[] d2 = new double[distances.length];
        for (int i = 0; i < d2.length; i++)
        {
            d2[i] = distances[i] * distances[i];
        }
        final byte[] out = new byte[distances.length];
        niveaux.choisir(d2, vus, distances.length, out);
        return out;
    }

    @Test
    void parDistance()
    {
        final byte[] l = choisir(N, new double[] {5, 30, 60, 200}, new boolean[] {true, true, true, true});
        assertEquals(FouleNiveaux.PROCHE, l[0]);
        assertEquals(FouleNiveaux.MOYEN, l[1]);
        assertEquals(FouleNiveaux.IMPOSTEUR, l[2]);
        assertEquals(FouleNiveaux.CACHE, l[3]);
    }

    @Test
    void horsDuChampDeVueRienNEstDessine()
    {
        final byte[] l = choisir(N, new double[] {2, 40, 90}, new boolean[] {false, false, false});
        for (final byte b : l)
        {
            assertEquals(FouleNiveaux.CACHE, b);
        }
    }

    @Test
    void auDelaDuBudgetLesPlusProchesGardentLeModele()
    {
        // Five within the model's reach, budget three: the three nearest get it, in whatever order they come
        final byte[] l = choisir(N, new double[] {40, 10, 45, 3, 20}, new boolean[] {true, true, true, true, true});
        assertEquals(FouleNiveaux.IMPOSTEUR, l[0]);
        assertEquals(FouleNiveaux.PROCHE, l[1]);
        assertEquals(FouleNiveaux.IMPOSTEUR, l[2]);
        assertEquals(FouleNiveaux.PROCHE, l[3]);
        assertEquals(FouleNiveaux.PROCHE, l[4]);
    }

    @Test
    void leBudgetNeCompteQueLesModeles()
    {
        final int n = 1000;
        final double[] d = new double[n];
        final boolean[] v = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            d[i] = (i * 0.12) % 120;
            v[i] = true;
        }
        final double[] d2 = new double[n];
        for (int i = 0; i < n; i++)
        {
            d2[i] = d[i] * d[i];
        }
        final byte[] out = new byte[n];
        final int modeles = FouleNiveaux.DEFAUT.choisir(d2, v, n, out);
        int compte = 0;
        int imposteurs = 0;
        for (final byte b : out)
        {
            compte += b == FouleNiveaux.PROCHE || b == FouleNiveaux.MOYEN ? 1 : 0;
            imposteurs += b == FouleNiveaux.IMPOSTEUR ? 1 : 0;
        }
        assertEquals(FouleNiveaux.DEFAUT.budget, modeles);
        assertEquals(modeles, compte);
        assertEquals(n - modeles, imposteurs);
    }
}
