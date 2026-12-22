package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le lissage du territoire à la fondation : léger (bosses de 1 rabotées, fentes étroites comblées), sans toucher aux
 * falaises, à l'eau, aux pentes régulières ni aux grottes, et une lisière de forêt autour de l'hôtel de ville.
 */
class LissageTest
{
    private static final int L = 21;
    private static final int P = 21;

    private static int[] plat(int y)
    {
        int[] sol = new int[L * P];
        Arrays.fill(sol, y);
        return sol;
    }

    private static int i(int x, int z)
    {
        return x + L * z;
    }

    private static boolean[] aucun()
    {
        return new boolean[L * P];
    }

    @Test
    void platInchange()
    {
        int[] sol = plat(64);
        assertArrayEquals(sol, Lissage.cibles(sol, aucun(), L, P));
    }

    @Test
    void bosseDeUnRabotee()
    {
        int[] sol = plat(64);
        sol[i(10, 10)] = 65;
        int[] c = Lissage.cibles(sol, aucun(), L, P);
        assertArrayEquals(plat(64), c);
    }

    @Test
    void trouDeUnComble()
    {
        int[] sol = plat(64);
        sol[i(10, 10)] = 63;
        assertArrayEquals(plat(64), Lissage.cibles(sol, aucun(), L, P));
    }

    @Test
    void fenteDeTroisComblee()
    {
        int[] sol = plat(64);
        for (int z = 5; z <= 15; z++)
            for (int x = 9; x <= 11; x++)
                sol[i(x, z)] = 59;
        int[] c = Lissage.cibles(sol, aucun(), L, P);
        assertArrayEquals(plat(64), c, "fente de 3 × 5 de fond comblée au niveau des bords");
    }

    @Test
    void ravinTropProfondLaisse()
    {
        int[] sol = plat(64);
        for (int z = 5; z <= 15; z++)
            for (int x = 9; x <= 11; x++)
                sol[i(x, z)] = 54;
        int[] c = Lissage.cibles(sol, aucun(), L, P);
        for (int z = 5; z <= 15; z++)
            for (int x = 9; x <= 11; x++)
                assertEquals(54, c[i(x, z)], "fond du ravin (10 > comblement max 8) intact");
        assertEquals(64, c[i(8, 10)], "rebord du ravin intact (falaise)");
    }

    @Test
    void fenteLargeNonComblee()
    {
        int[] sol = plat(64);
        for (int z = 0; z < P; z++)
            for (int x = 7; x <= 13; x++)
                sol[i(x, z)] = 63;
        int[] c = Lissage.cibles(sol, aucun(), L, P);
        assertEquals(63, c[i(10, 10)], "une vallée de 7 de large n'est pas comblée");
    }

    @Test
    void penteReguliereInchangee()
    {
        for (int pas = 1; pas <= 3; pas++)
        {
            int[] sol = new int[L * P];
            for (int z = 0; z < P; z++)
                for (int x = 0; x < L; x++)
                    sol[i(x, z)] = 40 + pas * x;
            assertArrayEquals(sol, Lissage.cibles(sol, aucun(), L, P), "pente de " + pas);
            int[] diag = new int[L * P];
            for (int z = 0; z < P; z++)
                for (int x = 0; x < L; x++)
                    diag[i(x, z)] = 40 + x + z;
            assertArrayEquals(diag, Lissage.cibles(diag, aucun(), L, P), "pente en diagonale");
        }
    }

    @Test
    void falaiseInchangee()
    {
        int[] sol = new int[L * P];
        for (int z = 0; z < P; z++)
            for (int x = 0; x < L; x++)
                sol[i(x, z)] = x < 10 ? 60 : 72;
        assertArrayEquals(sol, Lissage.cibles(sol, aucun(), L, P));
    }

    @Test
    void eauInchangeeEtRiveJamaisSousLeau()
    {
        int[] sol = plat(64);
        int[] eau = new int[L * P];
        Arrays.fill(eau, Lissage.AUCUNE);
        for (int z = 0; z < P; z++)
            for (int x = 0; x < 8; x++)
            {
                sol[i(x, z)] = 63;
                eau[i(x, z)] = 63;
            }
        // Une berge en légère bosse qui tirerait la rive vers l'eau.
        for (int z = 0; z < P; z++)
            sol[i(8, z)] = 64;
        int[] c = Lissage.cibles(sol, aucun(), null, eau, null, L, P, 8, 2);
        for (int z = 0; z < P; z++)
        {
            for (int x = 0; x < 8; x++)
                assertEquals(63, c[i(x, z)], "eau intacte");
            assertTrue(c[i(8, z)] >= 64, "rive jamais sous la surface de l'eau + 1");
        }
    }

    @Test
    void colonneFixeJamaisModifiee()
    {
        int[] sol = plat(64);
        sol[i(10, 10)] = 63;
        boolean[] fixe = aucun();
        fixe[i(10, 10)] = true;
        assertEquals(63, Lissage.cibles(sol, fixe, L, P)[i(10, 10)]);
    }

    @Test
    void ancreElargieDeDeux()
    {
        // Arbre gardé sur un socle : le socle autour du tronc ne baisse pas.
        int[] sol = plat(64);
        for (int z = 8; z <= 12; z++)
            for (int x = 8; x <= 12; x++)
                sol[i(x, z)] = 66;
        boolean[] ancre = aucun();
        ancre[i(10, 10)] = true;
        int[] c = Lissage.cibles(sol, aucun(), ancre, null, null, L, P, 8, 2);
        for (int z = 8; z <= 12; z++)
            for (int x = 8; x <= 12; x++)
                assertEquals(66, c[i(x, z)]);
    }

    @Test
    void entreeDeGrotteNonBouchee()
    {
        int[] sol = plat(64);
        sol[i(10, 10)] = 59;
        int[] air = new int[L * P];
        Arrays.fill(air, Lissage.AUCUNE);
        air[i(10, 10)] = 60; // une galerie part sur le côté, sous le niveau du sol voisin
        int[] c = Lissage.cibles(sol, aucun(), null, null, air, L, P, 8, 2);
        assertEquals(59, c[i(10, 10)]);
    }

    @Test
    void ecartBorneADeux()
    {
        Random r = new Random(1234);
        int[] sol = new int[L * P];
        for (int k = 0; k < sol.length; k++)
            sol[k] = 64 + r.nextInt(4);
        int[] c = Lissage.cibles(sol, aucun(), L, P);
        int[] encore = Lissage.cibles(sol, aucun(), L, P);
        assertArrayEquals(c, encore, "même entrée, même sortie");
        for (int k = 0; k < sol.length; k++)
        {
            assertTrue(c[k] >= sol[k] - 2, "jamais plus de 2 sous le sol d'origine");
            assertTrue(c[k] <= sol[k] + 8, "jamais plus de 8 au-dessus (comblement)");
        }
    }

    @Test
    void lisiere()
    {
        int rase = 48, bois = 72;
        int gardesCentre = 0, total = 0;
        for (int x = -12; x <= 12; x++)
            for (int z = -12; z <= 12; z++)
            {
                if (x * x + z * z > 12 * 12)
                    continue;
                total++;
                if (Lissage.arbreGarde(1000 + x, -500 + z, 1000, -500, rase, bois))
                    gardesCentre++;
                assertEquals(Lissage.arbreGarde(1000 + x, -500 + z, 1000, -500, rase, bois),
                        Lissage.arbreGarde(1000 + x, -500 + z, 1000, -500, rase, bois), "déterministe");
            }
        double part = gardesCentre / (double) total;
        assertTrue(part > 0.06 && part < 0.30, "environ un arbre sur six gardé au centre : " + part);

        for (int a = 0; a < 360; a += 5)
        {
            double t = Math.toRadians(a);
            int x = (int) Math.round(85 * Math.cos(t)), z = (int) Math.round(85 * Math.sin(t));
            assertTrue(Lissage.arbreGarde(1000 + x, -500 + z, 1000, -500, rase, bois), "forêt gardée à 85 blocs");
        }

        // La lisière est progressive : plus d'arbres gardés à 66 qu'à 54.
        int a54 = 0, a66 = 0;
        for (int a = 0; a < 360; a++)
        {
            double t = Math.toRadians(a);
            if (Lissage.arbreGarde(1000 + (int) Math.round(54 * Math.cos(t)), -500 + (int) Math.round(54 * Math.sin(t)), 1000, -500, rase, bois))
                a54++;
            if (Lissage.arbreGarde(1000 + (int) Math.round(66 * Math.cos(t)), -500 + (int) Math.round(66 * Math.sin(t)), 1000, -500, rase, bois))
                a66++;
        }
        assertTrue(a66 > a54, "lisière progressive : " + a54 + " gardés à 54, " + a66 + " à 66");
    }

    @Test
    void fosseContreColonneFixeLaissee()
    {
        // Une fosse de 3 × 3 et 4 de fond dont la colonne du milieu est fixe (grotte) : combler les autres ferait des
        // marches de 4 contre elle, la fosse reste comme elle est.
        int[] sol = plat(64);
        for (int z = 9; z <= 11; z++)
            for (int x = 9; x <= 11; x++)
                sol[i(x, z)] = 60;
        boolean[] fixe = aucun();
        fixe[i(10, 10)] = true;
        int[] c = Lissage.cibles(sol, fixe, L, P);
        assertArrayEquals(sol, c);
    }

    @Test
    void jamaisDeMarcheCreee()
    {
        // Pour toute colonne modifiée : écart avec chaque voisine après <= max(1, écart d'avant), sur des terrains
        // bosselés au hasard avec colonnes fixes, ancres, eau et air aux flancs.
        for (int graine = 0; graine < 300; graine++)
        {
            Random r = new Random(graine);
            int[] sol = new int[L * P];
            int[] eau = new int[L * P];
            int[] air = new int[L * P];
            Arrays.fill(eau, Lissage.AUCUNE);
            Arrays.fill(air, Lissage.AUCUNE);
            boolean[] fixe = aucun();
            boolean[] ancre = aucun();
            for (int k = 0; k < sol.length; k++)
            {
                sol[k] = 64 + r.nextInt(3 + graine % 5) - (r.nextInt(12) == 0 ? r.nextInt(9) : 0);
                fixe[k] = r.nextInt(15) == 0;
                ancre[k] = r.nextInt(60) == 0;
                if (r.nextInt(40) == 0)
                    eau[k] = sol[k];
                if (r.nextInt(30) == 0)
                    air[k] = sol[k] + 1 + r.nextInt(3);
            }
            int[] c = Lissage.cibles(sol, fixe, ancre, eau, air, L, P, 8, 2);
            for (int z = 0; z < P; z++)
                for (int x = 0; x < L; x++)
                {
                    int k = i(x, z);
                    if (c[k] == sol[k])
                        continue;
                    for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } })
                    {
                        int vx = x + d[0], vz = z + d[1];
                        if (vx < 0 || vz < 0 || vx >= L || vz >= P)
                            continue;
                        int v = i(vx, vz);
                        assertTrue(Math.abs(c[k] - c[v]) <= Math.max(1, Math.abs(sol[k] - sol[v])),
                                "graine " + graine + " : marche créée en " + x + "," + z + " (" + sol[k] + "→" + c[k] + " contre " + sol[v] + "→" + c[v] + ")");
                    }
                }
        }
    }
}
