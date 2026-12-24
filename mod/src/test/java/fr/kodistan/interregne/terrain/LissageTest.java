package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le terrain qu'on voit à la fondation : plat autour de l'hôtel de ville, sans trou, sans colonne seule, l'eau tenue. */
class LissageTest
{
    private static final int L = 176;
    private static final int C = 88;

    /** Un terrain vallonné, troué, avec un lac et des mares. */
    private static Lissage.Grille monde(final int graine)
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        final Random r = new Random(graine);
        final int pente = r.nextInt(3);
        for (int i = 0; i < L * L; i++)
        {
            final int x = i % L;
            final int z = i / L;
            g.sol()[i] = (int) (64 + 14 * Bruit.lisse(x, z, 24, graine) + 4 * Bruit.lisse(x, z, 6, graine + 1) + pente * (x - C) / 6.0);
            g.lit()[i] = g.sol()[i];
        }
        for (int k = 0; k < 12; k++)
        {
            final int cx = 10 + r.nextInt(L - 20);
            final int cz = 10 + r.nextInt(L - 20);
            final int rayon = 2 + r.nextInt(5);
            final int fond = g.sol()[cx + L * cz] - 6 - r.nextInt(30);
            for (int i = 0; i < L * L; i++)
            {
                if (Math.hypot(i % L - cx, i / L - cz) <= rayon)
                {
                    g.sol()[i] = Math.min(g.sol()[i], fond);
                    g.lit()[i] = g.sol()[i];
                }
            }
        }
        for (int i = 0; i < L * L; i++)
        {
            if (i % L < 40 && g.sol()[i] < 72)
            {
                g.lit()[i] = Math.min(g.sol()[i], 71);
                g.sol()[i] = 72;
                g.eau()[i] = true;
            }
        }
        return g;
    }

    @Test
    void platSansTrouNiColonneSeule()
    {
        for (int graine = 0; graine < 20; graine++)
        {
            final Lissage.Grille g = monde(graine);
            final int h = g.sol()[C + L * C];
            final boolean[] lac = Lissage.lacs(g);
            final int[] c = Lissage.cibles(g, C, C, h, 32, 76);
            for (int z = 1; z < L - 1; z++)
            {
                for (int x = 1; x < L - 1; x++)
                {
                    final int i = x + L * z;
                    final double d = Math.hypot(x - C, z - C);
                    if (lac[i])
                    {
                        assertEquals(g.sol()[i], c[i]);
                        continue;
                    }
                    final int[] v = {c[i - 1], c[i + 1], c[i - L], c[i + L]};
                    final boolean rive = lac[i - 1] || lac[i + 1] || lac[i - L] || lac[i + L];
                    if (d <= 32 && !presDuLac(lac, x, z, h - 72))
                    {
                        assertEquals(h, c[i], "graine " + graine + ", plat à " + (int) d + " blocs du centre");
                    }
                    if (d < 74 && !rive)
                    {
                        final int max = Math.max(Math.max(v[0], v[1]), Math.max(v[2], v[3]));
                        final int min = Math.min(Math.min(v[0], v[1]), Math.min(v[2], v[3]));
                        assertTrue(c[i] <= max && c[i] >= min, "graine " + graine + ", colonne seule en " + x + " " + z);
                    }
                    if (rive && d < 74)
                    {
                        assertTrue(c[i] >= 72, "graine " + graine + " : berge sous l'eau");
                    }
                }
            }
        }
    }

    private static boolean presDuLac(final boolean[] lac, final int x, final int z, final int pas)
    {
        for (int dz = -pas - 1; dz <= pas + 1; dz++)
        {
            for (int dx = -pas - 1; dx <= pas + 1; dx++)
            {
                if (Math.abs(dx) + Math.abs(dz) <= pas + 1 && x + dx >= 0 && z + dz >= 0 && x + dx < L && z + dz < L && lac[x + dx + L * (z + dz)])
                {
                    return true;
                }
            }
        }
        return false;
    }

    /** Contre-visite du 24/12 : la ville fondée 15 blocs au-dessus d'une rivière finissait en mur de terre à pic sur l'eau. */
    @Test
    void unSolRehausseDescendEnPenteVersLaRiviere()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        for (int i = 0; i < L * L; i++)
        {
            final int x = i % L;
            g.eau()[i] = x < C - 14;
            g.sol()[i] = x < C - 14 ? 61 : x < C ? 63 : 77;
            g.lit()[i] = x < C - 14 ? 50 : g.sol()[i];
        }
        final int[] c = Lissage.cibles(g, C, C, 77, 32, 76);
        for (int x = C - 15; x < C + 30; x++)
        {
            final int marche = c[x + 1 + L * C] - c[x + L * C];
            assertTrue(marche >= 0 && marche <= 2, "marche de " + marche + " en " + (x - C));
        }
        assertEquals(77, c[C + 3 + L * C], "plat derrière la berge");
    }

    /**
     * Contre-visite 2 du 24/12, 250 -1250 : une crevasse en biais, noyée sur une moitié (plus de 150 colonnes, elle passait
     * pour un lac), sèche sur l'autre, qui sort du territoire. Rien ne reste ouvert, et dehors elle redescend en rampe.
     */
    @Test
    void uneCrevasseAMoitieNoyeeSeComble()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        for (int i = 0; i < L * L; i++)
        {
            final int x = i % L;
            final int z = i / L;
            final boolean fente = z > 70 && Math.abs(x - 105 + (z - 70) / 4) <= 3;
            g.lit()[i] = fente ? 40 : 63;
            g.eau()[i] = fente && z < 125;
            g.sol()[i] = g.eau()[i] ? 57 : g.lit()[i];
        }
        final int[] c = Lissage.cibles(g, C, C, 63, 32, 76);
        for (int i = 0; i < L * L; i++)
        {
            final int x = i % L;
            final int z = i / L;
            final double d = Math.hypot(x - C, z - C);
            if (d <= 75)
            {
                assertTrue(c[i] >= 62 && c[i] <= 63, "crevasse encore ouverte en " + x + "," + z + " : " + c[i]);
            }
            else if (i >= L)
            {
                assertTrue(Math.abs(x - 105 + (z - 70) / 4) > 2 || c[i - L] - c[i] <= 4, "mur au bout de la crevasse en " + x + "," + z);
            }
        }
    }

    @Test
    void uneMareSeBoucheUnLacReste()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        java.util.Arrays.fill(g.sol(), 70);
        java.util.Arrays.fill(g.lit(), 70);
        for (int i = 0; i < L * L; i++)
        {
            if (Math.hypot(i % L - C - 40, i / L - C) <= 5 || Math.hypot(i % L - C, i / L - C - 50) <= 10)
            {
                g.sol()[i] = 69;
                g.lit()[i] = 60;
                g.eau()[i] = true;
            }
        }
        final int[] c = Lissage.cibles(g, C, C, 70, 32, 76);
        assertEquals(70, c[C + 40 + L * C], "mare bouchée");
        assertEquals(69, c[C + L * (C + 50)], "lac gardé");
    }

    @Test
    void unVillageNeFinitPasSurUnPilier()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        for (int i = 0; i < L * L; i++)
        {
            g.sol()[i] = 80;
            g.lit()[i] = 80;
            final boolean maison = Math.abs(i % L - C - 25) <= 3 && Math.abs(i / L - C) <= 3;
            g.fixe()[i] = maison;
            g.construit()[i] = maison;
        }
        final int[] c = Lissage.cibles(g, C, C, 70, 32, 76);
        for (int x = C; x < C + 60; x++)
        {
            assertTrue(Math.abs(c[x + L * C] - c[x + 1 + L * C]) <= 2, "marche contre la maison en " + (x - C));
        }
    }
}
