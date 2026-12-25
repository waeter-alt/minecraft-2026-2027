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

    /**
     * Contre-visite 3 : la limite des berges s'arrêtait à 40 colonnes de l'eau et taillait un gouffre à parois droites à côté
     * de l'hôtel de ville. Rien de ce que le lissage remonte ou creuse ne fait une paroi, sur tous les mondes.
     */
    @Test
    void aucuneParoiFabriquee()
    {
        for (int graine = 0; graine < 20; graine++)
        {
            sansParoi(monde(graine), monde(graine).sol()[C + L * C], "graine " + graine);
        }
        for (final int eau : new int[] {20, 35, 45, 60})
        {
            // Une montagne à pic, 48 blocs au-dessus d'un bras de mer
            final Lissage.Grille g = new Lissage.Grille(L, L);
            for (int i = 0; i < L * L; i++)
            {
                final int x = i % L;
                final int z = i / L;
                final double d = Math.hypot(x - C, z - C);
                g.eau()[i] = x > C + eau && z < C + 20;
                g.sol()[i] = g.eau()[i] ? 62 : (int) Math.max(64 + 5 * Bruit.lisse(x, z, 9, eau), 110 - Math.max(0, d - 9) * 4);
                g.lit()[i] = g.eau()[i] ? 50 : g.sol()[i];
            }
            sansParoi(g, 110, "mer à " + eau);
        }
    }

    /** Fondation en jungle, 900 -900 : une rivière tombait dans un puits de 40 blocs, qui passait pour du lac. */
    @Test
    void unPuitsOuTombeUneRiviereSeBouche()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        for (int i = 0; i < L * L; i++)
        {
            final int x = i % L - C;
            final int z = i / L - C;
            final boolean puits = Math.hypot(x + 20, z - 30) <= 4;
            g.eau()[i] = x < -24 || puits;
            g.sol()[i] = puits ? 25 + (x + 20 < 0 ? 30 : 0) : x < -24 ? 62 : 66;
            g.lit()[i] = g.eau()[i] ? g.sol()[i] - 5 : g.sol()[i];
        }
        final int[] c = Lissage.cibles(g, C, C, 66, 32, 76);
        for (int i = 0; i < L * L; i++)
        {
            if (Math.hypot(i % L - C, i / L - C) <= 76)
            {
                assertTrue(c[i] >= 62, "puits ouvert en " + (i % L - C) + " " + (i / L - C) + " : " + c[i]);
            }
        }
    }

    /** Fondation en taïga, 2010 1555 : un bras de mer étroit restait ouvert au pied de l'hôtel de ville. Une rivière, elle, passe. */
    @Test
    void unBrasDeMerSeBoucheUneRivierePasse()
    {
        for (final boolean riviere : new boolean[] {false, true})
        {
            final Lissage.Grille g = new Lissage.Grille(L, L);
            for (int i = 0; i < L * L; i++)
            {
                final int x = i % L - C;
                final int z = i / L - C;
                g.eau()[i] = x < -45 || z >= 15 && z <= 20 && (riviere || x < 10);
                g.sol()[i] = g.eau()[i] ? 62 : 70;
                g.lit()[i] = g.eau()[i] ? 57 : 70;
            }
            final int[] c = Lissage.cibles(g, C, C, 70, 32, 76);
            final int milieu = C + 5 + L * (C + 17);
            assertEquals(riviere ? 62 : 70, c[milieu]);
            assertEquals(62, c[C - 60 + L * C]);
        }
    }

    /** La faille de la taïga : elle s'ouvre deux fois sur la même mer, dont la côte est toute en dents. */
    @Test
    void uneFailleDeLaMerALaMerSeBouche()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        for (int i = 0; i < L * L; i++)
        {
            final int x = i % L - C;
            final int z = i / L - C;
            final int cote = -40 + (Math.floorMod(z, 7) < 3 ? 3 : 0);
            final boolean faille = Math.abs(z) >= 15 && Math.abs(z) <= 19 && x < 20 || x >= 15 && x < 20 && Math.abs(z) <= 19;
            g.eau()[i] = x < cote || faille;
            g.sol()[i] = g.eau()[i] ? 62 : x < cote + 3 ? 63 : 70;
            g.lit()[i] = g.eau()[i] ? 57 : g.sol()[i];
        }
        final int[] c = Lissage.cibles(g, C, C, 70, 32, 76);
        assertEquals(70, c[C + L * (C + 17)], "la faille reste ouverte");
        assertEquals(70, c[C + 17 + L * C], "la faille reste ouverte au fond");
        assertEquals(62, c[C - 60 + L * C], "la mer reste");
    }

    private static void sansParoi(final Lissage.Grille g, final int h, final String nom)
    {
        final int[] c = Lissage.cibles(g, C, C, h, 32, 76);
        final boolean[] lac = Lissage.lacs(g);
        for (int i = L; i < L * L - L; i++)
        {
            for (final int v : i % L == 0 || i % L == L - 1 ? new int[0] : new int[] {i - 1, i + 1, i - L, i + L})
            {
                // La rive tient l'eau du lac, même au-dessus d'un creux
                final boolean rive = lac[i - 1] || lac[i + 1] || lac[i - L] || lac[i + L];
                if (c[i] > g.sol()[i] && !rive)
                {
                    assertTrue(c[i] - c[v] <= Lissage.PAROI + 1, nom + " : paroi remontée de " + (c[i] - c[v]) + " en " + (i % L - C) + " " + (i / L - C));
                }
                if (c[i] < g.sol()[i])
                {
                    assertTrue(c[v] - c[i] <= Lissage.PAROI + 1, nom + " : paroi creusée de " + (c[v] - c[i]) + " en " + (i % L - C) + " " + (i / L - C));
                }
            }
        }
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

    /** Fondé au bord d'un lac, l'hôtel de ville en descend par une rive, pas par un mur. */
    @Test
    void lHotelDeVilleAuBordDUnLacAUneRive()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        for (int i = 0; i < L * L; i++)
        {
            final boolean hotel = Math.abs(i % L - C) <= 10 && Math.abs(i / L - C) <= 10;
            g.eau()[i] = !hotel && i % L > C + 5;
            g.sol()[i] = hotel ? 71 : g.eau()[i] ? 62 : 64;
            g.lit()[i] = g.eau()[i] ? 55 : g.sol()[i];
            g.fixe()[i] = hotel;
        }
        final int[] c = Lissage.cibles(g, C, C, 71, 32, 76);
        for (int x = C; x < C + 40; x++)
        {
            assertTrue(Math.abs(c[x + L * C] - c[x + 1 + L * C]) <= 2, "mur au-dessus de l'eau en " + (x - C) + " : " + c[x + L * C] + " puis " + c[x + 1 + L * C]);
        }
        assertEquals(62, c[C + 30 + L * C], "le lac reste");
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

    /** Contre-visite 6 : sur une pente douce, une tente finissait au fond d'un entonnoir. Côté hôtel de ville, le sol monte vers le plat. */
    @Test
    void uneTenteSurUnePenteDouceNeFinitPasDansUneFosse()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        for (int i = 0; i < L * L; i++)
        {
            g.sol()[i] = 80 - (i % L - C) / 4;
            g.lit()[i] = g.sol()[i];
            final boolean tente = Math.abs(i % L - C - 28) <= 2 && Math.abs(i / L - C) <= 2;
            g.fixe()[i] = tente;
            g.construit()[i] = tente;
        }
        final int[] c = Lissage.cibles(g, C, C, 80, 32, 76);
        for (int d = 1; d <= 8; d++)
        {
            for (final int v : new int[] {C + 28 + L * (C - 2 - d), C + 28 + L * (C + 2 + d), C + 30 + d + L * C})
            {
                assertTrue(Math.abs(c[v] - 73) <= 4, "à " + d + " de la tente : " + c[v]);
            }
        }
        assertEquals(80, c[C + 10 + L * C], "plat devant l'hôtel de ville");
    }

    /** Contre-visite 7 : une anse étroite de la mer restait devant l'hôtel de ville ; un ruisseau qui traverse, lui, reste. */
    @Test
    void uneAnseEtroiteSeCombleEtUnRuisseauReste()
    {
        for (final boolean ruisseau : new boolean[] {false, true})
        {
            final Lissage.Grille g = new Lissage.Grille(L, L);
            for (int i = 0; i < L * L; i++)
            {
                final int x = i % L - C;
                final int z = i / L - C;
                final boolean eau = z > 30 || Math.abs(x) <= 1 && z > 15 || ruisseau && Math.abs(z - 16) <= 1;
                g.sol()[i] = eau ? 62 : 63;
                g.lit()[i] = eau ? 58 : 63;
                g.eau()[i] = eau;
            }
            final boolean[] lac = Lissage.lacs(g, C, C, 63, 32);
            assertEquals(ruisseau, lac[C + L * (C + 20)], "anse, avec ruisseau : " + ruisseau);
            assertTrue(lac[C + L * (C + 50)], "la mer reste");
        }
    }

    /** Contre-visite 5 : l'eau d'un marais restait à dix blocs de l'hôtel de ville. */
    @Test
    void lesFlaquesDUnMaraisSeBouchentAutourDeLHotelDeVille()
    {
        final Lissage.Grille g = new Lissage.Grille(L, L);
        for (int i = 0; i < L * L; i++)
        {
            final boolean eau = i % L % 7 != 0 && i / L % 9 != 0;
            g.sol()[i] = eau ? 62 : 63;
            g.lit()[i] = eau ? 60 : 63;
            g.eau()[i] = eau;
            g.marais()[i] = eau;
        }
        final boolean[] lac = Lissage.lacs(g, L / 2, L / 2, 63, 20);
        for (int i = 0; i < L * L; i++)
        {
            final double d = Math.hypot(i % L - L / 2, i / L - L / 2);
            assertTrue(d > 30 || !lac[i], "flaque gardée à " + d);
        }
    }
}
