package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Un geste de l'outil de terraformation : hauteur d'Aplanir verrouillée, limite ±4 autour du sol d'origine, Lisser
 * qui garde ses bords, Élever et Creuser, zones réunies sans double compte, eau et constructions laissées.
 */
class PinceauTest
{
    private static final int L = 40;
    private static final Pinceau.Origine SOL = (x, z, sol) -> sol;

    private static Sol.Carte carte(final IntBinaryOperator sol)
    {
        final Sol.Colonne[] c = new Sol.Colonne[L * L];
        for (int z = 0; z < L; z++)
        {
            for (int x = 0; x < L; x++)
            {
                final int y = sol.applyAsInt(x, z);
                c[x + L * z] = new Sol.Colonne(y, y, 0);
            }
        }
        return new Sol.Carte(0, 0, L, L, c);
    }

    private static Sol.Carte avec(final Sol.Carte carte, final int x, final int z, final Sol.Colonne colonne)
    {
        final Sol.Colonne[] c = carte.colonnes().clone();
        c[x + L * z] = colonne;
        return new Sol.Carte(0, 0, L, L, c);
    }

    private static List<int[]> un(final int x, final int z)
    {
        final List<int[]> l = new ArrayList<>();
        l.add(new int[]{x, z});
        return l;
    }

    @Test
    void aplanirALaHauteurVerrouillee()
    {
        final Sol.Carte carte = carte((x, z) -> 64 + (x + z) % 3);
        final List<Sol.Cible> g = Pinceau.geste(carte, un(20, 20), 7, Pinceau.Mode.APLANIR, 65, 4, SOL);
        for (final Sol.Cible c : g)
        {
            assertEquals(65, c.cible());
            assertTrue(Math.abs(c.x() - 20) <= 3 && Math.abs(c.z() - 20) <= 3, "carré de 7 centré");
            assertEquals(Sol.Nature.PLATEFORME, c.nature());
        }
        int aBouger = 0;
        for (int z = 17; z <= 23; z++)
        {
            for (int x = 17; x <= 23; x++)
            {
                if (64 + (x + z) % 3 != 65)
                {
                    aBouger++;
                }
            }
        }
        assertEquals(aBouger, g.size());
        assertEquals(49 - aBouger, 49 - g.size());
        assertEquals(aBouger, Pinceau.blocs(g), "chaque colonne bouge d'un bloc");
    }

    @Test
    void limiteDeQuatre()
    {
        final Sol.Carte carte = carte((x, z) -> 64);
        for (final Sol.Cible c : Pinceau.geste(carte, un(20, 20), 3, Pinceau.Mode.APLANIR, 80, 4, SOL))
        {
            assertEquals(68, c.cible());
        }
        // Côté serveur, l'origine vient du journal : une colonne déjà montée de 3 ne monte plus que d'un.
        final Pinceau.Origine journal = (x, z, sol) -> sol - 3;
        for (final Sol.Cible c : Pinceau.geste(carte, un(20, 20), 3, Pinceau.Mode.ELEVER, 4, 4, journal))
        {
            assertEquals(65, c.cible());
        }
        for (final Sol.Cible c : Pinceau.geste(carte, un(20, 20), 3, Pinceau.Mode.ELEVER, -4, 4, SOL))
        {
            assertEquals(60, c.cible());
        }
    }

    @Test
    void eleverEtCreuser()
    {
        final Sol.Carte carte = carte((x, z) -> 64 + x / 4);
        final List<Sol.Cible> haut = Pinceau.geste(carte, un(10, 10), 3, Pinceau.Mode.ELEVER, 2, 4, SOL);
        assertEquals(9, haut.size());
        for (final Sol.Cible c : haut)
        {
            assertEquals(c.sol() + 2, c.cible());
        }
        assertEquals(18, Pinceau.blocs(haut));
        final List<Sol.Cible> bas = Pinceau.geste(carte, un(10, 10), 3, Pinceau.Mode.ELEVER, -1, 4, SOL);
        for (final Sol.Cible c : bas)
        {
            assertEquals(c.sol() - 1, c.cible());
        }
        assertTrue(Pinceau.geste(carte, un(10, 10), 3, Pinceau.Mode.ELEVER, 0, 4, SOL).isEmpty(), "un pas de 0 ne fait rien");
    }

    @Test
    void lisserGardeLesBords()
    {
        // Une bosse de 4 au milieu d'un plat : lissée dans la zone, rien hors de la zone.
        final Sol.Carte carte = carte((x, z) -> x >= 19 && x <= 21 && z >= 19 && z <= 21 ? 68 : 64);
        final List<Sol.Cible> g = Pinceau.geste(carte, un(20, 20), 7, Pinceau.Mode.LISSER, 0, 4, SOL);
        assertFalse(g.isEmpty());
        int maxApres = 0;
        for (final Sol.Cible c : g)
        {
            assertTrue(Math.abs(c.x() - 20) <= 3 && Math.abs(c.z() - 20) <= 3, "rien hors de la zone");
            assertTrue(c.cible() >= 64 && c.cible() <= 68);
            if (c.x() == 20 && c.z() == 20)
            {
                maxApres = c.cible();
            }
        }
        assertTrue(maxApres > 64 && maxApres < 68, "le sommet descend sans tout raser : " + maxApres);

        // Une pente régulière ne bouge pas.
        final Sol.Carte pente = carte((x, z) -> 50 + x);
        assertTrue(Pinceau.geste(pente, un(20, 20), 7, Pinceau.Mode.LISSER, 0, 4, SOL).isEmpty());
    }

    @Test
    void zonesReuniesSansDoubleCompte()
    {
        final Sol.Carte carte = carte((x, z) -> 64);
        final List<int[]> centres = new ArrayList<>();
        centres.add(new int[]{10, 10});
        centres.add(new int[]{12, 10}); // recouvre la première sur 5 × 7
        final List<Sol.Cible> g = Pinceau.geste(carte, centres, 7, Pinceau.Mode.ELEVER, 1, 4, SOL);
        final Set<Long> vues = new HashSet<>();
        for (final Sol.Cible c : g)
        {
            assertTrue(vues.add(((long) c.x() << 32) | (c.z() & 0xffffffffL)), "colonne en double");
        }
        assertEquals(9 * 7, g.size());
        assertEquals(63, Pinceau.blocs(g));
        for (int k = 1; k < g.size(); k++)
        {
            final Sol.Cible a = g.get(k - 1), b = g.get(k);
            assertTrue(a.z() < b.z() || a.z() == b.z() && a.x() < b.x(), "ordre z puis x");
        }
    }

    @Test
    void auPlusSeizeZones()
    {
        final Sol.Carte carte = carte((x, z) -> 64);
        final List<int[]> centres = new ArrayList<>();
        for (int k = 0; k < 20; k++)
        {
            centres.add(new int[]{1 + 2 * (k % 18), 1 + 3 * (k / 18) * 10});
        }
        final List<Sol.Cible> g = Pinceau.geste(carte, centres, 1, Pinceau.Mode.ELEVER, 1, 4, SOL);
        assertEquals(Pinceau.MAX_ZONES, g.size());
    }

    @Test
    void colonnesLaissees()
    {
        Sol.Carte carte = carte((x, z) -> 64);
        carte = avec(carte, 20, 20, new Sol.Colonne(64, 64, Sol.INTOUCHABLE));
        carte = avec(carte, 21, 20, new Sol.Colonne(64, 64, Sol.BATI));
        carte = avec(carte, 19, 20, new Sol.Colonne(64, 60, Sol.EAU));
        carte = avec(carte, 20, 21, new Sol.Colonne(64, 64, Sol.ARBRE));
        final List<Sol.Cible> g = Pinceau.geste(carte, un(20, 20), 7, Pinceau.Mode.ELEVER, -2, 4, SOL);
        for (final Sol.Cible c : g)
        {
            assertFalse(c.x() == 20 && c.z() == 20, "intouchable");
            assertFalse(c.x() == 21 && c.z() == 20, "bâti");
            assertFalse(c.x() == 19 && c.z() == 20, "eau");
            assertTrue(Math.abs(c.x() - 19) > 1 || Math.abs(c.z() - 20) > 1, "voisine d'une eau plus haute que sa cible");
            assertEquals(c.x() == 20 && c.z() == 21, c.abattage(), "arbre abattu sur sa colonne seulement");
        }
        assertEquals(49 - 10, g.size(), "le 3×3 autour de l'eau (eau et intouchable compris) et le bâti sont laissés");

        // En montant, la rive reste au-dessus de l'eau : elle peut bouger.
        final List<Sol.Cible> monte = Pinceau.geste(carte, un(20, 20), 7, Pinceau.Mode.ELEVER, 1, 4, SOL);
        assertEquals(49 - 3, monte.size(), "seules intouchable, bâti et eau sont laissées");
    }

    @Test
    void horsDeLaCarteLaisse()
    {
        final Sol.Carte carte = carte((x, z) -> 64);
        final List<Sol.Cible> g = Pinceau.geste(carte, un(0, 0), 3, Pinceau.Mode.ELEVER, 1, 4, SOL);
        assertEquals(4, g.size());
    }
}
