package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;

import static fr.kodistan.interregne.terrain.Sol.*;
import static org.junit.jupiter.api.Assertions.*;

class SolTest
{
    private static final Reglages R = Reglages.DEFAUT;

    /** Un bout de monde modifiable, couvrant l'emprise + MARGE + 1. */
    private static final class Monde
    {
        final Emprise emprise;
        final int minX;
        final int minZ;
        final int w;
        final int h;
        final Colonne[] colonnes;

        Monde(final Emprise emprise, final IntBinaryOperator sol)
        {
            this.emprise = emprise;
            this.minX = emprise.minX() - MARGE - 1;
            this.minZ = emprise.minZ() - MARGE - 1;
            this.w = emprise.maxX() - emprise.minX() + 1 + 2 * (MARGE + 1);
            this.h = emprise.maxZ() - emprise.minZ() + 1 + 2 * (MARGE + 1);
            this.colonnes = new Colonne[w * h];
            for (int i = 0; i < w * h; i++)
            {
                final int s = sol.applyAsInt(minX + i % w, minZ + i / w);
                colonnes[i] = new Colonne(s, s, 0);
            }
        }

        void poser(final int x, final int z, final Colonne c)
        {
            colonnes[(x - minX) + w * (z - minZ)] = c;
        }

        Colonne en(final int x, final int z)
        {
            return colonnes[(x - minX) + w * (z - minZ)];
        }

        Carte carte()
        {
            return new Carte(minX, minZ, w, h, colonnes.clone());
        }

        Plan plan(final int p)
        {
            return Sol.plan(carte(), emprise, p, R);
        }

        /** Ce que fera le terrassier : le sol prend la cible, l'eau comblée devient terre, l'arbre abattu disparaît. */
        void appliquer(final Plan plan)
        {
            for (final Cible c : plan.cibles())
            {
                final Colonne avant = en(c.x(), c.z());
                int drapeaux = avant.drapeaux();
                if (c.cible() != avant.sol() || c.nature() == Nature.DIGUE || avant.a(EAU) && c.nature() == Nature.PLATEFORME)
                {
                    drapeaux &= ~EAU;
                }
                if (c.abattage())
                {
                    drapeaux &= ~ARBRE;
                }
                poser(c.x(), c.z(), new Colonne(c.cible(), c.cible(), drapeaux));
            }
        }

        /** Hauteur finale d'une colonne après le plan. */
        Map<Long, Integer> finales(final Plan plan)
        {
            final Map<Long, Integer> f = new HashMap<>();
            for (final Cible c : plan.cibles())
            {
                f.put(cle(c.x(), c.z()), c.cible());
            }
            return f;
        }

        int finale(final Map<Long, Integer> f, final int x, final int z)
        {
            return f.getOrDefault(cle(x, z), en(x, z).sol());
        }
    }

    private static long cle(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    private static Cible cibleEn(final Plan plan, final int x, final int z)
    {
        return plan.cibles().stream().filter(c -> c.x() == x && c.z() == z).findFirst().orElse(null);
    }

    // --- Hauteur ---

    @Test
    void medianeBasse()
    {
        final Monde m = new Monde(new Emprise(0, 0, 3, 0), (x, z) -> 70 + x);
        assertEquals(71, hauteurConseillee(m.carte(), m.emprise, new int[0]));
        assertEquals(71, hauteurConseillee(m.carte(), m.emprise, null));
    }

    @Test
    void medianeIgnoreIntouchableEtBati()
    {
        final Monde m = new Monde(new Emprise(0, 0, 2, 0), (x, z) -> 70);
        m.poser(0, 0, new Colonne(-64, -64, INTOUCHABLE));
        m.poser(1, 0, new Colonne(90, 90, BATI));
        assertEquals(70, hauteurConseillee(m.carte(), m.emprise, new int[0]));
    }

    @Test
    void aucuneColonneLibreSansHauteur()
    {
        final Monde m = new Monde(new Emprise(0, 0, 1, 1), (x, z) -> 70);
        for (int x = 0; x <= 1; x++)
        {
            for (int z = 0; z <= 1; z++)
            {
                m.poser(x, z, new Colonne(70, 70, x == 0 ? INTOUCHABLE : BATI));
            }
        }
        assertEquals(SANS_HAUTEUR, hauteurConseillee(m.carte(), m.emprise, new int[0]));
        final Plan plan = m.plan(70);
        assertEquals(Verdict.OK, plan.verdict());
        assertEquals(0, plan.blocs());
        assertTrue(plan.cibles().isEmpty());
    }

    @Test
    void calageSurLePlateauVoisin()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        assertEquals(68, hauteurConseillee(m.carte(), m.emprise, new int[] {73, 68}));
        assertEquals(70, hauteurConseillee(m.carte(), m.emprise, new int[] {73}));
        assertEquals(69, hauteurConseillee(m.carte(), m.emprise, new int[] {72, 69}));
        assertEquals(68, hauteurConseillee(m.carte(), m.emprise, new int[] {72, 68}));
    }

    // --- Plan ---

    @Test
    void platSansRien()
    {
        final Monde m = new Monde(new Emprise(0, 0, 6, 6), (x, z) -> 70);
        final Plan plan = m.plan(70);
        assertEquals(Verdict.OK, plan.verdict());
        assertEquals(0, plan.blocs());
        assertEquals(0, plan.denivele());
        assertTrue(plan.cibles().isEmpty());
        assertEquals("", plan.raison());
    }

    @Test
    void penteDouceTalusMarchesDUnBloc()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70 + Math.floorDiv(x, 4) + Math.floorDiv(z, 5));
        final int p = hauteurConseillee(m.carte(), m.emprise, null);
        final Plan plan = m.plan(p);
        assertEquals(Verdict.APLANIR, plan.verdict());
        assertTrue(plan.blocs() > 0);
        assertTrue(plan.cibles().stream().noneMatch(c -> c.nature() == Nature.SOUTENEMENT), "pas de mur sur une pente douce");
        final Map<Long, Integer> f = m.finales(plan);
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            for (int x = m.minX; x < m.minX + m.w; x++)
            {
                for (final int[] d : new int[][] {{1, 0}, {0, 1}})
                {
                    final int nx = x + d[0];
                    final int nz = z + d[1];
                    if (m.emprise.distance(x, z) <= MARGE && m.emprise.distance(nx, nz) <= MARGE)
                    {
                        assertTrue(Math.abs(m.finale(f, x, z) - m.finale(f, nx, nz)) <= 1, "marche en " + x + "," + z);
                    }
                }
            }
        }
        for (int z = 0; z <= 4; z++)
        {
            for (int x = 0; x <= 4; x++)
            {
                assertEquals(p, m.finale(f, x, z));
            }
        }
    }

    @Test
    void ordreZPuisXEtMemePlanDeuxFois()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70 + (x * 7 + z * 3) % 4);
        final Plan a = m.plan(71);
        final Plan b = m.plan(71);
        assertEquals(a, b);
        for (int i = 1; i < a.cibles().size(); i++)
        {
            final Cible avant = a.cibles().get(i - 1);
            final Cible apres = a.cibles().get(i);
            assertTrue(avant.z() < apres.z() || avant.z() == apres.z() && avant.x() < apres.x());
        }
    }

    private static Monde marche(final int haut)
    {
        // Emprise 10 × 10 : la moitié ouest à 70, la moitié est (et tout l'est) à 70 + haut
        return new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x <= 4 ? 70 : 70 + haut);
    }

    @Test
    void deniveleHuitSoutenementAuPied()
    {
        final Monde m = marche(8);
        final int p = hauteurConseillee(m.carte(), m.emprise, null);
        assertEquals(70, p);
        final Plan plan = m.plan(p);
        assertEquals(Verdict.APLANIR, plan.verdict());
        assertEquals(8, plan.denivele());
        final Cible pied = cibleEn(plan, 11, 5);
        assertNotNull(pied);
        assertEquals(Nature.SOUTENEMENT, pied.nature());
        // Mur de m = 2, plus au plus un bloc de talus
        assertTrue(pied.cible() - p >= 2 && pied.cible() - p <= 3, "mur " + (pied.cible() - p));
    }

    @Test
    void deniveleOnzeRefuse()
    {
        final Plan plan = marche(11).plan(70);
        assertEquals(Verdict.REFUS, plan.verdict());
        assertEquals("Terrain trop raide : 11 blocs de dénivelé, 10 au plus", plan.raison());
        assertEquals(11, plan.denivele());
        assertTrue(plan.cibles().isEmpty());
    }

    @Test
    void deniveleSixSansMur()
    {
        final Plan plan = marche(6).plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        // Au pied de la plateforme, côté amont : un talus, pas de mur (plus loin, la falaise naturelle nord-sud de la
        // marche est rabotée en partie et garde un mur, c'est voulu)
        assertTrue(plan.cibles().stream().noneMatch(c -> c.nature() == Nature.SOUTENEMENT && c.z() >= 0 && c.z() <= 9));
        final Cible pied = cibleEn(plan, 11, 5);
        assertTrue(pied.cible() - 70 <= 1);
    }

    private static Monde mare(final int colonnesDEau)
    {
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        for (int i = 0; i < colonnesDEau; i++)
        {
            m.poser(i % 10, i / 10, new Colonne(70, 67, EAU));
        }
        return m;
    }

    @Test
    void eauTrentePourCentComblee()
    {
        final Plan plan = mare(30).plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        assertEquals(30 * 3, plan.blocs());
        final Cible c = cibleEn(plan, 0, 0);
        assertNotNull(c);
        assertEquals(70, c.cible());
        assertEquals(Nature.PLATEFORME, c.nature());
    }

    @Test
    void eauQuarantePourCentRefusee()
    {
        final Plan plan = mare(40).plan(70);
        assertEquals(Verdict.REFUS, plan.verdict());
        assertEquals("Trop d'eau : plus du tiers du bâtiment", plan.raison());
    }

    @Test
    void lave()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        m.poser(5, 2, new Colonne(70, 70, LAVE));
        final Plan plan = m.plan(70);
        assertEquals(Verdict.REFUS, plan.verdict());
        assertEquals("De la lave sous le bâtiment", plan.raison());
        // Plus loin que la plateforme : pas de refus
        final Monde loin = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        loin.poser(7, 2, new Colonne(70, 70, LAVE));
        assertEquals(Verdict.OK, loin.plan(70).verdict());
    }

    @Test
    void puitsIsoleComble()
    {
        // Une seule colonne à 17 sous P : comblée jusqu'en bas, pas de refus
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        m.poser(3, 3, new Colonne(53, 53, 0));
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        assertEquals(70, cibleEn(plan, 3, 3).cible());
        assertEquals(17, plan.blocs());
        rejoueSansRien(m, 70);
    }

    @Test
    void failleSeulementAuDelaDeCinqPourCent()
    {
        // 4 colonnes profondes sur 100 : comblées ; 6 : refus (avec les réglages par défaut, le dénivelé q95 − q5 les voit
        // aussi et refuse le premier)
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        for (int i = 0; i < 4; i++)
        {
            m.poser(i, 4, new Colonne(50, 50, 0));
        }
        assertEquals(Verdict.APLANIR, m.plan(70).verdict());
        m.poser(4, 4, new Colonne(50, 50, 0));
        m.poser(5, 4, new Colonne(50, 50, 0));
        assertEquals(Verdict.REFUS, m.plan(70).verdict());
        // Règle seule, dénivelé permis : 6 % de colonnes à plus de 16 refusent, 5 % non
        final Reglages large = new Reglages(6, 40, 33, 16);
        assertEquals("Faille trop profonde sous le bâtiment", Sol.plan(m.carte(), m.emprise, 70, large).raison());
        m.poser(5, 4, new Colonne(70, 70, 0));
        assertEquals(Verdict.APLANIR, Sol.plan(m.carte(), m.emprise, 70, large).verdict());
    }

    @Test
    void lacProfondSousMoinsDUnTiersComble()
    {
        // 30 colonnes d'un lac de 20 de fond, surface au niveau de P : mesuré depuis la surface, il se comble
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        for (int i = 0; i < 30; i++)
        {
            m.poser(i % 10, i / 10, new Colonne(69, 49, EAU));
        }
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        // Le compte part du fond : 21 blocs par colonne d'eau
        assertEquals(30 * 21, plan.blocs());
        rejoueSansRien(m, 70);
    }

    @Test
    void digue()
    {
        // Une cuvette à 66 pour le bâtiment, une berge à 72, une mare (surface 70) dans la berge
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> x >= -1 && x <= 5 && z >= -1 && z <= 5 ? 66 : 72);
        m.poser(2, -3, new Colonne(70, 68, EAU));
        final Plan plan = m.plan(66);
        final Cible d = cibleEn(plan, 2, -3);
        assertNotNull(d, "la mare au bord du déblai devient digue");
        assertEquals(Nature.DIGUE, d.nature());
        assertEquals(70, d.cible());
        final Cible sous = cibleEn(plan, 2, -2);
        assertNotNull(sous);
        assertTrue(sous.cible() < 70);
        // Le remblai de la digue (70 - 68) est compté
        int attendu = 0;
        for (final Cible c : plan.cibles())
        {
            attendu += c.nature() == Nature.DIGUE ? c.cible() - 68 : Math.abs(c.cible() - c.sol());
        }
        assertEquals(attendu, plan.blocs());
        // Une eau dont aucune voisine ne descend sous sa surface reste intacte
        final Monde loin = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> x >= -1 && x <= 5 && z >= -1 && z <= 5 ? 66 : 72);
        loin.poser(2, -8, new Colonne(70, 68, EAU));
        assertNull(cibleEn(loin.plan(66), 2, -8));
    }

    @Test
    void intouchableJamaisDansLePlanEtHorsDuDenivele()
    {
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70 + (x + z) % 3);
        m.poser(2, 2, new Colonne(-64, -64, INTOUCHABLE));
        m.poser(3, 3, new Colonne(120, 120, INTOUCHABLE));
        m.poser(12, 4, new Colonne(90, 90, INTOUCHABLE));
        final Plan plan = m.plan(71);
        assertNotEquals(Verdict.REFUS, plan.verdict());
        assertTrue(plan.denivele() <= 2);
        assertNull(cibleEn(plan, 2, 2));
        assertNull(cibleEn(plan, 3, 3));
        assertNull(cibleEn(plan, 12, 4));
    }

    @Test
    void batiNiveleEnPlateformeIntactEnTalus()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        m.poser(2, 2, new Colonne(72, 72, BATI));
        m.poser(9, 2, new Colonne(75, 75, BATI));
        m.poser(8, 2, new Colonne(75, 75, 0));
        final Plan plan = m.plan(70);
        final Cible c = cibleEn(plan, 2, 2);
        assertNotNull(c);
        assertEquals(70, c.cible());
        final Cible t = cibleEn(plan, 9, 2);
        assertTrue(t == null || t.cible() == 75, "le bâti du talus garde sa hauteur");
    }

    @Test
    void inconnuDansLEmprise()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        m.poser(4, 4, Colonne.HORS);
        assertEquals(Verdict.INCONNU, m.plan(70).verdict());
        // Dans la marge : traitée comme intouchable
        final Monde marge = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        marge.poser(7, 7, Colonne.HORS);
        assertEquals(Verdict.OK, marge.plan(70).verdict());
    }

    @Test
    void arbres()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        m.poser(2, 2, new Colonne(70, 70, ARBRE));
        m.poser(7, 2, new Colonne(70, 70, ARBRE));
        m.poser(10, 2, new Colonne(70, 70, ARBRE));
        final Plan plan = m.plan(70);
        assertEquals(Verdict.OK, plan.verdict(), "un arbre ne compte pas dans les blocs");
        assertTrue(cibleEn(plan, 2, 2).abattage());
        assertTrue(cibleEn(plan, 7, 2).abattage(), "tronc à 3 colonnes : la couronne passe au-dessus");
        assertNull(cibleEn(plan, 10, 2));
    }

    @Test
    void bornesDeLaMarge()
    {
        // Un mur de terre haut tout autour, loin : la plateforme est à 70, le talus le rabote jusqu'à MARGE
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 76);
        for (int z = 0; z <= 4; z++)
        {
            for (int x = 0; x <= 4; x++)
            {
                m.poser(x, z, new Colonne(70, 70, 0));
            }
        }
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        boolean auBord = false;
        for (final Cible c : plan.cibles())
        {
            final double d = m.emprise.distance(c.x(), c.z());
            assertTrue(d <= MARGE, "modifiée au-delà de la marge : " + c);
            if (c.nature() == Nature.PLATEFORME)
            {
                assertTrue(d <= 1);
            }
            if (d > 1 && c.cible() != c.sol())
            {
                auBord |= d > 4;
            }
        }
        assertTrue(auBord, "le talus va plus loin que la plateforme");
        // La diagonale de l'angle (distance √2) est du talus, le côté (distance 1) de la plateforme
        assertEquals(Nature.PLATEFORME, cibleEn(plan, 5, 2).nature());
        assertNotEquals(Nature.PLATEFORME, cibleEn(plan, 5, 5).nature());
        assertEquals(70, cibleEn(plan, 5, 2).cible());
    }

    // --- Idempotence ---

    private static void rejoueSansRien(final Monde m, final int p)
    {
        final Plan premier = m.plan(p);
        assertTrue(premier.blocs() > 0 || !premier.cibles().isEmpty());
        m.appliquer(premier);
        final Plan second = m.plan(p);
        assertEquals(0, second.blocs(), "rejoué : " + second.cibles());
        assertTrue(second.cibles().isEmpty(), "rejoué : " + second.cibles());
        assertEquals(Verdict.OK, second.verdict());
    }

    @Test
    void idempotentSurPente()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70 + Math.floorDiv(x, 4) + Math.floorDiv(z, 5));
        rejoueSansRien(m, hauteurConseillee(m.carte(), m.emprise, null));
    }

    @Test
    void idempotentAvecMur()
    {
        final Monde m = marche(9);
        rejoueSansRien(m, 70);
        // Côté remblai aussi : le mur est en bas
        final Monde bas = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x <= 4 ? 79 : 70);
        rejoueSansRien(bas, 79);
    }

    @Test
    void idempotentAvecDigueEauEtArbres()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> x >= -1 && x <= 5 && z >= -1 && z <= 5 ? 66 : 72);
        m.poser(2, -3, new Colonne(70, 68, EAU));
        m.poser(1, 1, new Colonne(66, 64, EAU));
        m.poser(7, 7, new Colonne(72, 72, ARBRE));
        rejoueSansRien(m, 66);
    }

    @Test
    void idempotentSurTerrainBossele()
    {
        final Monde m = new Monde(new Emprise(0, 0, 7, 5), (x, z) -> 70 + (int) Math.round(2 * Math.sin(x * 0.7) + 1.5 * Math.cos(z * 0.5)));
        final int p = hauteurConseillee(m.carte(), m.emprise, null);
        rejoueSansRien(m, p);
    }

    // --- Correction 3 (partie j1) ---

    /** Un lac à l'est : la marge plate (x = 10) est sur l'eau, surface {@code surfaceBord} ; plus loin, surface {@code surface}. */
    private static Monde lacALEst(final int surfaceBord, final int surface)
    {
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            for (int x = 10; x < m.minX + m.w; x++)
            {
                m.poser(x, z, x == 10 ? new Colonne(surfaceBord, 50, EAU) : new Colonne(surface, 48, EAU));
            }
        }
        return m;
    }

    @Test
    void murSortiDuLacRefuseAuDelaDeMurMax()
    {
        final Plan haut = lacALEst(61, 58).plan(70);
        assertEquals(Verdict.REFUS, haut.verdict());
        assertEquals("Terrain trop raide : 12 blocs de dénivelé, 10 au plus", haut.raison());
        assertTrue(haut.cibles().isEmpty());
        // 10 blocs au-dessus de l'eau : un mur, permis
        final Plan dix = lacALEst(61, 60).plan(70);
        assertEquals(Verdict.APLANIR, dix.verdict());
        assertEquals(Nature.SOUTENEMENT, cibleEn(dix, 10, 5).nature());
        assertEquals(70, cibleEn(dix, 10, 5).cible());
    }

    @Test
    void falaiseNaturelleAuBordNeRefusePas()
    {
        // Une falaise de 20 blocs que le plan ne crée pas (la plateforme est déjà à P, rien ne bouge) : pas de refus
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 11 ? 50 : 70);
        assertNotEquals(Verdict.REFUS, m.plan(70).verdict());
    }

    @Test
    void ravinPasBoucheParLeTalus()
    {
        // Un ravin de 40 blocs à 5 colonnes à l'est, et derrière lui un replat à 60 que le talus aurait remonté
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 15 && x <= 16 ? 30 : x >= 17 ? 60 : 70);
        final Plan plan = m.plan(70);
        assertNotEquals(Verdict.REFUS, plan.verdict());
        for (final Cible c : plan.cibles())
        {
            if (m.emprise.distance(c.x(), c.z()) > 1)
            {
                assertTrue(c.cible() - c.sol() <= R.talusMax(), "colonne de marge trop remontée : " + c);
            }
            if (c.z() >= 2 && c.z() <= 7)
            {
                assertTrue(c.x() < 15 || c.cible() == c.sol(), "ravin ou ce qu'il cache touché : " + c);
            }
        }
        rejoueSiBouge(m, 70);
    }

    @Test
    void collineDeLaMargeRaboteeEnPente()
    {
        // Arbitrage corr3 : seule une colonne à REMONTER de plus de talusMax est laissée ; une colline se rabote en pente
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 13 ? 90 : 70);
        final Plan plan = m.plan(70);
        assertNotEquals(Verdict.REFUS, plan.verdict());
        final Cible pied = cibleEn(plan, 13, 5);
        assertNotNull(pied, "la colline n'est plus laissée");
        assertTrue(pied.cible() < pied.sol());
        assertTrue(pied.cible() - 70 <= 3, "pas de mur au pied : " + pied);
        rejoueSansRien(m, 70);
    }

    @Test
    void trouDeLaMargeLaisseSansIlot()
    {
        // Un creux à 20 sous P dans la marge, avec une colonne moins basse isolée dedans : rien n'est remonté de plus de
        // talusMax, et la colonne isolée n'est pas remontée seule en pilier
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 13 ? 50 : 70);
        m.poser(15, 5, new Colonne(60, 60, 0));
        final Plan plan = m.plan(70);
        assertNotEquals(Verdict.REFUS, plan.verdict());
        assertNull(cibleEn(plan, 15, 5));
        for (final Cible c : plan.cibles())
        {
            assertTrue(m.emprise.distance(c.x(), c.z()) <= 1 || c.cible() - c.sol() <= R.talusMax(), "trop remontée : " + c);
        }
    }

    @Test
    void penteSansMarcheDePlusDUnBlocEtSansAngleDroit()
    {
        for (final Emprise e : new Emprise[] {new Emprise(0, 0, 4, 4), new Emprise(-7, 3, 24, 12), new Emprise(100, -40, 102, -10)})
        {
            for (int z = e.minZ() - MARGE; z <= e.maxZ() + MARGE; z++)
            {
                for (int x = e.minX() - MARGE; x <= e.maxX() + MARGE; x++)
                {
                    assertTrue(Math.abs(Sol.pente(e, x, z) - Sol.pente(e, x + 1, z)) <= 1, "pente en " + x + "," + z);
                    assertTrue(Math.abs(Sol.pente(e, x, z) - Sol.pente(e, x, z + 1)) <= 1, "pente en " + x + "," + z);
                }
            }
        }
        // Le long d'un grand côté, à 5 colonnes du bâtiment, l'écart permis varie : la ligne de niveau n'est pas droite
        final Emprise grand = new Emprise(0, 0, 39, 9);
        final java.util.Set<Integer> valeurs = new java.util.HashSet<>();
        for (int x = 0; x <= 39; x++)
        {
            valeurs.add(Sol.pente(grand, x, -5));
        }
        assertTrue(valeurs.size() >= 2, "ligne de niveau droite : " + valeurs);
    }

    @Test
    void talusGrandBatimentMarchesDUnBlocEtIdempotent()
    {
        final Monde m = new Monde(new Emprise(0, 0, 29, 15), (x, z) -> 70 + Math.floorDiv(x, 3) / 2 + Math.floorDiv(z, 4));
        final int p = hauteurConseillee(m.carte(), m.emprise, null);
        final Plan plan = m.plan(p);
        final Map<Long, Integer> f = m.finales(plan);
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            for (int x = m.minX; x < m.minX + m.w; x++)
            {
                for (final int[] d : new int[][] {{1, 0}, {0, 1}})
                {
                    if (m.emprise.distance(x, z) <= MARGE && m.emprise.distance(x + d[0], z + d[1]) <= MARGE)
                    {
                        assertTrue(Math.abs(m.finale(f, x, z) - m.finale(f, x + d[0], z + d[1])) <= 1, "marche en " + x + "," + z);
                    }
                }
            }
        }
        rejoueSansRien(m, p);
    }

    private static void rejoueSiBouge(final Monde m, final int p)
    {
        final Plan premier = m.plan(p);
        if (premier.cibles().isEmpty())
        {
            return;
        }
        rejoueSansRien(m, p);
    }
}

