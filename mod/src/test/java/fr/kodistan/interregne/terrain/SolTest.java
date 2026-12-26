package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import static fr.kodistan.interregne.terrain.Sol.*;
import static org.junit.jupiter.api.Assertions.*;

class SolTest
{
    private static final Reglages R = Reglages.DEFAUT;

    /** Un bout de monde modifiable, couvrant l'emprise + {@code bord} colonnes. */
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
            this(emprise, MARGE_MAX + 1, sol);
        }

        Monde(final Emprise emprise, final int bord, final IntBinaryOperator sol)
        {
            this.emprise = emprise;
            this.minX = emprise.minX() - bord;
            this.minZ = emprise.minZ() - bord;
            this.w = emprise.maxX() - emprise.minX() + 1 + 2 * bord;
            this.h = emprise.maxZ() - emprise.minZ() + 1 + 2 * bord;
            this.colonnes = new Colonne[w * h];
            for (int i = 0; i < w * h; i++)
            {
                final int s = sol.applyAsInt(minX + i % w, minZ + i / w);
                colonnes[i] = new Colonne(s, s, 0);
            }
        }

        boolean contient(final int x, final int z)
        {
            return x >= minX && z >= minZ && x < minX + w && z < minZ + h;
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

        Plan plan(final int p, final Mode mode)
        {
            return Sol.plan(carte(), emprise, p, R, mode);
        }

        /** Ce que fera le terrassier : le sol prend la cible, l'eau comblée devient terre, l'arbre abattu disparaît. */
        void appliquer(final Plan plan)
        {
            for (final Cible c : plan.cibles())
            {
                final Colonne avant = en(c.x(), c.z());
                int drapeaux = avant.drapeaux();
                if (c.cible() != avant.sol() || c.nature() == Nature.DIGUE || avant.a(EAU) && c.sol() - avant.lit() > 0 && enPlateforme(c))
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

        private boolean enPlateforme(final Cible c)
        {
            return emprise.distance(c.x(), c.z()) <= 1;
        }

        /** Hauteur finale d'une colonne après le plan. */
        Map<Long, Cible> parColonne(final Plan plan)
        {
            final Map<Long, Cible> f = new HashMap<>();
            for (final Cible c : plan.cibles())
            {
                f.put(cle(c.x(), c.z()), c);
            }
            return f;
        }

        /**
         * Aucune marche de plus d'un bloc créée par le plan, hors escarpement : entre deux colonnes voisines dont l'une
         * bouge, l'écart final ne dépasse ni 1 ni l'écart d'avant, sauf si la colonne haute est un escarpement, un obstacle
         * (eau, bâti, intouchable, inconnue) ou une digue.
         */
        void sansMarche(final Plan plan)
        {
            final Map<Long, Cible> f = parColonne(plan);
            for (int z = minZ; z < minZ + h; z++)
            {
                for (int x = minX; x < minX + w; x++)
                {
                    for (final int[] d : new int[][] {{1, 0}, {0, 1}})
                    {
                        final int nx = x + d[0];
                        final int nz = z + d[1];
                        if (!contient(nx, nz))
                        {
                            continue;
                        }
                        final Cible a = f.get(cle(x, z));
                        final Cible b = f.get(cle(nx, nz));
                        final int avantA = en(x, z).sol();
                        final int avantB = en(nx, nz).sol();
                        final int apresA = a != null ? a.cible() : avantA;
                        final int apresB = b != null ? b.cible() : avantB;
                        if (apresA == avantA && apresB == avantB || Math.abs(apresA - apresB) <= Math.max(1, Math.abs(avantA - avantB)))
                        {
                            continue;
                        }
                        final Cible haute = apresA > apresB ? a : b;
                        final Colonne colHaute = apresA > apresB ? en(x, z) : en(nx, nz);
                        final Colonne colBasse = apresA > apresB ? en(nx, nz) : en(x, z);
                        final boolean permis = haute != null && (haute.nature() == Nature.SOUTENEMENT || haute.nature() == Nature.DIGUE)
                                                 || !colHaute.terre() || colBasse.a(INCONNU);
                        assertTrue(permis, "marche de " + Math.abs(apresA - apresB) + " en " + x + "," + z + " vers " + nx + "," + nz + " : " + a + " / " + b);
                    }
                }
            }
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

    private static boolean escarpement(final Plan plan)
    {
        return plan.cibles().stream().anyMatch(c -> c.nature() == Nature.SOUTENEMENT);
    }

    // --- Hauteur ---

    @Test
    void medianeBasse()
    {
        final Monde m = new Monde(new Emprise(0, 0, 3, 0), (x, z) -> 70 + x);
        assertEquals(71, hauteurConseillee(m.carte(), m.emprise, new int[0]));
        assertEquals(71, hauteurConseillee(m.carte(), m.emprise, new int[0]));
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

    /** Le lot d'à côté contient un gouffre : son fond ne retient pas le remblai, qui descend en pente et pas en mur. */
    @Test
    void unGouffreChezLeVoisinNArretePasLeRemblai()
    {
        final Monde m = new Monde(new Emprise(0, 0, 14, 14), (x, z) -> 67);
        for (int z = 30; z < m.minZ + m.h; z++)
        {
            for (int x = m.minX; x < m.minX + m.w; x++)
            {
                m.poser(x, z, new Colonne(x > 3 && x < 9 && z > 31 ? 20 : 67, 20, INTOUCHABLE));
            }
        }
        m.appliquer(m.plan(71));
        for (int z = 14; z < 29; z++)
        {
            final int marche = m.en(7, z).sol() - m.en(7, z + 1).sol();
            assertTrue(marche <= 1, "marche de " + marche + " en z " + z);
        }
    }

    /** Contre-visite 2 du 24/12 : la terrasse de l'hôpital murait la porte de la banque, à deux colonnes d'elle. */
    @Test
    void leSolRejointCeluiDuVoisinSansMur()
    {
        for (final int ecart : new int[] {1, 2, 3, 4, 5, 6, 8, 12})
        {
            for (final int haut : new int[] {-9, -5, 0, 5, 9})
            {
                final Emprise voisine = new Emprise(-20, -5, -1 - ecart, 25);
                // Le voisin et son anneau à 70, la pente du terrain au-delà
                final Monde m = new Monde(new Emprise(0, 0, 14, 14), (x, z) -> x <= -ecart ? 70 : 70 + (int) Math.round(haut * Math.min(1, (x + ecart) / 4.0)));
                for (int z = -6; z <= 26; z++)
                {
                    for (int x = -21; x <= -ecart; x++)
                    {
                        m.poser(x, z, new Colonne(70, 70, INTOUCHABLE));
                    }
                }
                final int p = hauteurConseillee(m.carte(), m.emprise, java.util.List.of(new Sol.Voisin(voisine, 70)));
                assertTrue(Math.abs(p - 70) <= Math.max(0, ecart - 2), "écart " + ecart + ", terrain " + haut + " : P " + p);
                final int[][] avant = new int[15][ecart + 1];
                for (int z = 0; z <= 14; z++)
                {
                    for (int x = -ecart; x <= 0; x++)
                    {
                        avant[z][x + ecart] = m.en(x, z).sol();
                    }
                }
                m.appliquer(m.plan(p));
                for (int z = 0; z <= 14; z++)
                {
                    for (int x = -ecart; x < 0; x++)
                    {
                        final int marche = Math.abs(m.en(x + 1, z).sol() - m.en(x, z).sol());
                        // Une marche déjà là entre les deux n'est pas de notre fait, mais on n'en ajoute aucune
                        final int permise = Math.max(1, Math.abs(avant[z][x + 1 + ecart] - avant[z][x + ecart]));
                        assertTrue(marche <= permise, "écart " + ecart + ", terrain " + haut + " : marche de " + marche + " en " + x + "," + z);
                    }
                }
            }
        }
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

    // --- Forme ---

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
        assertFalse(plan.partiel());
        assertEquals(PALIER, plan.marge(), "du plat ne demande que le premier palier");
        assertEquals(0, plan.aLire());
    }

    @Test
    void contourDeLaPlateformeNonRectangulaire()
    {
        // Une cuvette trop haute de 2 partout : tout ce qui est mis à P hors de l'emprise dessine le tablier
        final Monde m = new Monde(new Emprise(0, 0, 29, 15), (x, z) -> 72);
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        final Map<Long, Cible> f = m.parColonne(plan);
        final Set<Integer> largeursNord = new HashSet<>();
        final Set<Integer> largeursEst = new HashSet<>();
        for (int x = 0; x <= 29; x++)
        {
            int l = 0;
            while (f.containsKey(cle(x, -1 - l)) && f.get(cle(x, -1 - l)).cible() == 70)
            {
                l++;
            }
            largeursNord.add(l);
        }
        for (int z = 0; z <= 15; z++)
        {
            int l = 0;
            while (f.containsKey(cle(30 + l, z)) && f.get(cle(30 + l, z)).cible() == 70)
            {
                l++;
            }
            largeursEst.add(l);
        }
        assertTrue(largeursNord.size() >= 2, "bord nord droit : " + largeursNord);
        assertTrue(largeursEst.size() >= 2, "bord est droit : " + largeursEst);
        for (final int l : largeursNord)
        {
            assertTrue(l >= 1 && l <= 3, "tablier de 1 à 3 colonnes : " + largeursNord);
        }
        for (final Cible c : plan.cibles())
        {
            final double d = m.emprise.distance(c.x(), c.z());
            if (d <= 1)
            {
                assertEquals(70, c.cible());
                assertEquals(Nature.PLATEFORME, c.nature());
            }
            if (c.nature() == Nature.PLATEFORME)
            {
                assertTrue(d <= 3, "plateforme à " + d);
                assertEquals(70, c.cible());
            }
        }
        m.sansMarche(plan);
    }

    @Test
    void penteDouceQuandLaMargeSuffit()
    {
        // Un versant à 0,3 bloc par colonne : la marge grandit jusqu'à rejoindre le relief, la pente reste douce
        final Monde m = new Monde(new Emprise(0, 0, 7, 7), (x, z) -> 70 + (int) Math.floor(0.3 * x));
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        final Plan plan = m.plan(p);
        assertEquals(Verdict.APLANIR, plan.verdict());
        assertEquals(40, plan.pente(), "la marge suffit : pente douce");
        assertTrue(plan.marge() > PALIER && plan.marge() <= MARGE_MAX, "marge " + plan.marge());
        assertEquals(0, plan.aLire());
        assertFalse(escarpement(plan), "aucun escarpement sans obstacle ni relief hors d'atteinte");
        double somme = 0;
        int n = 0;
        for (final Cible c : plan.cibles())
        {
            final double d = m.emprise.distance(c.x(), c.z());
            if (c.nature() == Nature.TALUS && c.cible() != c.sol())
            {
                somme += Math.abs(c.cible() - p) / d;
                n++;
                assertTrue(d <= plan.marge(), "modifiée au-delà de la marge : " + c);
            }
        }
        assertTrue(n > 20, "le talus existe : " + n);
        assertTrue(somme / n <= 0.45, "pente moyenne " + somme / n);
        m.sansMarche(plan);
        for (int z = 0; z <= 7; z++)
        {
            for (int x = 0; x <= 7; x++)
            {
                final Cible c = cibleEn(plan, x, z);
                assertEquals(p, c != null ? c.cible() : m.en(x, z).sol());
            }
        }
        rejoueSansRien(m, p);
    }

    @Test
    void reliefDejaDouxIntact()
    {
        // Des bosses d'un bloc, loin de l'emprise plate : rien à faire là où le sol tient déjà dans l'écart permis
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> m(x, z));
        final Plan plan = m.plan(70);
        for (final Cible c : plan.cibles())
        {
            assertTrue(m.emprise.distance(c.x(), c.z()) <= PALIER, "touchée loin : " + c);
        }
        assertEquals(PALIER, plan.marge());
    }

    private static int m(final int x, final int z)
    {
        return x >= -5 && x <= 14 && z >= -5 && z <= 14 ? 70 : 70 + Math.floorMod(x / 3 + z / 4, 2);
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

    // --- Pose permissive : plus aucun refus pour le relief ---

    private static Monde versant(final double pente)
    {
        return new Monde(new Emprise(0, 0, 15, 11), (x, z) -> 70 + (int) Math.floor(pente * x));
    }

    private static void poseSurVersant(final double pente, final int deniveleMin)
    {
        final Monde m = versant(pente);
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        final Plan plan = m.plan(p);
        assertEquals(Verdict.APLANIR, plan.verdict(), plan.raison());
        assertTrue(plan.denivele() >= deniveleMin - 3, "dénivelé " + plan.denivele());
        assertEquals(MARGE_MAX, plan.marge());
        for (int z = 0; z <= 11; z++)
        {
            for (int x = 0; x <= 15; x++)
            {
                assertEquals(p, cibleEn(plan, x, z) != null ? cibleEn(plan, x, z).cible() : m.en(x, z).sol(), "plateforme en " + x + "," + z);
            }
        }
        m.sansMarche(plan);
        rejoueSansRien(m, p);
    }

    @Test
    void deniveleSeizeSansRefus()
    {
        poseSurVersant(1.0, 16);
    }

    @Test
    void deniveleVingtQuatreSansRefus()
    {
        poseSurVersant(1.5, 24);
    }

    @Test
    void deniveleQuaranteHuitSansRefus()
    {
        final Monde m = versant(3.0);
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        final Plan plan = m.plan(p);
        assertEquals(Verdict.APLANIR, plan.verdict(), plan.raison());
        assertEquals(100, plan.pente(), "relief hors d'atteinte : la pente plafonne à un bloc par colonne");
        assertTrue(escarpement(plan), "ce qui dépasse finit en escarpement");
        m.sansMarche(plan);
        rejoueSansRien(m, p);
    }

    @Test
    void marcheDansLEmpriseSansRefus()
    {
        // L'ancien refus « Terrain trop raide : 11 blocs de dénivelé » : la moitié de l'emprise 11 blocs plus haut
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x <= 4 ? 70 : 81);
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict(), plan.raison());
        assertEquals(11, plan.denivele());
        m.sansMarche(plan);
        rejoueSansRien(m, 70);
    }

    @Test
    void replatAuPiedDUneFalaise()
    {
        // L'emprise est plate (dénivelé 0) ; une falaise de 12 se dresse à 5 colonnes : la marge et la pente viennent de la
        // marge, pas de l'emprise
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 15 ? 82 : 70);
        final Plan plan = m.plan(70);
        assertEquals(0, plan.denivele());
        assertEquals(Verdict.APLANIR, plan.verdict());
        assertEquals(MARGE_MAX, plan.marge());
        // La marge va chercher le relief assez loin pour que la pente douce suffise
        assertTrue(plan.pente() >= 40 && plan.pente() < 100, "pente tirée de l'anneau extérieur : " + plan.pente());
        final Cible pied = cibleEn(plan, 15, 5);
        assertNotNull(pied, "le pied de la falaise est raboté");
        assertTrue(pied.cible() - 70 <= 5, "pied " + pied);
        // La falaise est à portée : elle devient une rampe, le replat qui la précède monte à sa rencontre. Aucune marche de
        // plus d'un bloc entre le bâtiment et le haut de la falaise
        rampeDevantLeBatiment(m, plan, 1);
        escarpementsHorsDAtteinte(m, plan);
        m.sansMarche(plan);
        rejoueSansRien(m, 70);
    }

    @Test
    void replatAuBordDUneChute()
    {
        // Le cas symétrique : une chute de 12 à 5 colonnes, comblée en talus ; le replat descend à sa rencontre
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 15 ? 58 : 70);
        final Plan plan = m.plan(70);
        assertEquals(0, plan.denivele());
        assertEquals(Verdict.APLANIR, plan.verdict());
        rampeDevantLeBatiment(m, plan, -1);
        escarpementsHorsDAtteinte(m, plan);
        m.sansMarche(plan);
        rejoueSansRien(m, 70);
    }

    /**
     * Devant le bâtiment (z de −3 à 12), aucun escarpement. Plus loin, là où la marche devient hors d'atteinte (près du
     * bord extérieur du talus), chaque escarpement borde une colonne laissée telle quelle (l'escarpement lui-même, ou la
     * colonne en contrebas) : jamais une marche entre deux colonnes que le plan a toutes deux bougées.
     */
    private static void escarpementsHorsDAtteinte(final Monde m, final Plan plan)
    {
        final Map<Long, Cible> f = m.parColonne(plan);
        for (final Cible c : plan.cibles())
        {
            if (c.nature() != Nature.SOUTENEMENT)
            {
                continue;
            }
            // Au bord extérieur (les 4 dernières colonnes de la marge), les lignes de niveau courbées peuvent arriver un bloc court
            assertTrue(c.z() < -3 || c.z() > 12 || m.emprise.distance(c.x(), c.z()) >= plan.marge() - 4, "escarpement devant le bâtiment : " + c);
            boolean contreLaissee = false;
            for (final int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                final Cible v = f.get(cle(c.x() + d[0], c.z() + d[1]));
                final int sol = m.en(c.x() + d[0], c.z() + d[1]).sol();
                final int apres = v != null ? v.cible() : sol;
                contreLaissee |= c.cible() - apres >= 2 && (c.cible() == c.sol() || apres == sol);
            }
            assertTrue(contreLaissee, "escarpement entre deux colonnes bougées : " + c);
        }
    }

    /**
     * Sur chaque rangée devant le bâtiment (z de 0 à 9), de l'emprise au bord de la carte : le sol final va dans un seul
     * sens, une marche d'un bloc au plus, et le replat entre l'emprise et l'ancienne marche (x de 11 à 14) a bougé. Seule
     * exception : au bord extérieur du talus (les 4 dernières colonnes de la marge), là où les lignes de niveau courbées
     * arrivent un bloc trop court, un escarpement de 2 au plus contre la falaise laissée.
     */
    private static void rampeDevantLeBatiment(final Monde m, final Plan plan, final int sens)
    {
        final Map<Long, Cible> f = m.parColonne(plan);
        for (int z = 0; z <= 9; z++)
        {
            int avant = 70;
            int replat = 0;
            for (int x = 10; x < m.minX + m.w; x++)
            {
                final Cible c = f.get(cle(x, z));
                final int y = c != null ? c.cible() : m.en(x, z).sol();
                final boolean bord = x - 9 >= plan.marge() - 4 && Math.abs(y - avant) <= 2
                                       && (c != null && c.nature() == Nature.SOUTENEMENT
                                             || f.get(cle(x - 1, z)) != null && f.get(cle(x - 1, z)).nature() == Nature.SOUTENEMENT);
                assertTrue((y - avant) * sens >= 0 && (Math.abs(y - avant) <= 1 || bord), "marche de " + avant + " à " + y + " en " + x + "," + z);
                if (x >= 11 && x <= 14 && y != 70)
                {
                    replat++;
                }
                avant = y;
            }
            assertTrue(replat >= 1, "le replat ne rejoint pas le relief sur la rangée " + z);
        }
    }

    @Test
    void falaiseHorsDAtteinteResteUneFalaise()
    {
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 15 ? 110 : 70);
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict(), plan.raison());
        assertEquals(100, plan.pente());
        assertTrue(escarpement(plan));
        // Le haut de la falaise, au bord extérieur, n'est pas touché
        final Cible haut = cibleEn(plan, 9 + MARGE_MAX, 5);
        assertTrue(haut == null || haut.cible() == haut.sol(), "bord extérieur raboté : " + haut);
        m.sansMarche(plan);
        rejoueSansRien(m, 70);
    }

    @Test
    void carteCourteSansRefus()
    {
        // Une carte lue sur l'emprise + 10 seulement (l'ancienne largeur de la v1) : le talus tient dans ce qui est lu
        final int lu = 9;
        final Monde m = new Monde(new Emprise(0, 0, 15, 11), lu + 1, (x, z) -> 70 + x);
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        final Plan plan = m.plan(p);
        assertEquals(Verdict.APLANIR, plan.verdict(), plan.raison());
        assertEquals(lu, plan.marge());
        for (final Cible c : plan.cibles())
        {
            assertTrue(m.emprise.distance(c.x(), c.z()) <= lu, "hors de la carte lue : " + c);
        }
        m.sansMarche(plan);
    }

    // --- Lecture par paliers ---

    @Test
    void margeALireParPaliers()
    {
        final IntBinaryOperator raide = (x, z) -> 70 + x;
        final Emprise e = new Emprise(0, 0, 15, 11);
        final int p = 78;
        for (int lue = PALIER; lue < MARGE_MAX; lue += PALIER)
        {
            assertEquals(lue + PALIER, margeALire(new Monde(e, lue + 1, raide).carte(), e, p, R), "carte de " + lue + " lue");
        }
        assertEquals(0, margeALire(new Monde(e, MARGE_MAX + 1, raide).carte(), e, p, R));
        // Du plat : le premier palier suffit, et lire plus large ne change pas le plan
        final IntBinaryOperator bosse = (x, z) -> x >= 2 && x <= 4 && z == 3 ? 72 : 70;
        assertEquals(0, margeALire(new Monde(e, 7, bosse).carte(), e, 70, R));
        final Plan court = new Monde(e, 7, bosse).plan(70);
        final Plan large = new Monde(e, 25, bosse).plan(70);
        assertEquals(court.cibles(), large.cibles());
        assertEquals(court.marge(), large.marge());
    }

    // --- Refus qui restent ---

    private static Monde mare(final int colonnesDEau, final int fond)
    {
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        for (int i = 0; i < colonnesDEau; i++)
        {
            m.poser(i % 10, i / 10, new Colonne(70, 70 - fond, EAU));
        }
        return m;
    }

    @Test
    void refusEauProfondePlusDeLaMoitie()
    {
        final Plan plan = mare(51, 3).plan(70);
        assertEquals(Verdict.REFUS, plan.verdict());
        assertEquals("Trop d'eau profonde sous le bâtiment", plan.raison());
        assertTrue(plan.cibles().isEmpty());
        assertEquals(51, plan.fautives().size());
        assertTrue(plan.fautives().contains(new Point(0, 0)));
        // La moitié tout juste : comblée
        final Plan moitie = mare(50, 3).plan(70);
        assertEquals(Verdict.APLANIR, moitie.verdict());
        assertEquals(50 * 3, moitie.blocs());
        assertTrue(moitie.fautives().isEmpty());
    }

    @Test
    void eauPeuProfondeToujoursComblee()
    {
        final Plan plan = mare(100, 2).plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict(), plan.raison());
        final Cible c = cibleEn(plan, 0, 0);
        assertNotNull(c);
        assertEquals(70, c.cible());
        assertEquals(Nature.PLATEFORME, c.nature());
    }

    @Test
    void refusLave()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        m.poser(5, 2, new Colonne(70, 70, LAVE));
        final Plan plan = m.plan(70);
        assertEquals(Verdict.REFUS, plan.verdict());
        assertEquals("De la lave sous le bâtiment", plan.raison());
        assertEquals(java.util.List.of(new Point(5, 2)), plan.fautives());
        // Plus loin que le bâtiment : pas de refus, la lave est un obstacle
        final Monde loin = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        loin.poser(7, 2, new Colonne(70, 70, LAVE));
        assertEquals(Verdict.OK, loin.plan(70).verdict());
    }

    @Test
    void refusFailleAuDelaDUnQuart()
    {
        // 25 colonnes sur 100 à 33 sous P : comblées ; 26 : refus
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        for (int i = 0; i < 25; i++)
        {
            m.poser(i % 10, i / 10, new Colonne(37, 37, 0));
        }
        assertEquals(Verdict.APLANIR, m.plan(70).verdict());
        m.poser(5, 2, new Colonne(37, 37, 0));
        final Plan plan = m.plan(70);
        assertEquals(Verdict.REFUS, plan.verdict());
        assertEquals("Faille trop profonde sous le bâtiment", plan.raison());
        assertEquals(26, plan.fautives().size());
        // 32 de fond tout juste, sur toute l'emprise : ce n'est pas une faille
        final Monde creux = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 0 && x <= 9 && z >= 0 && z <= 9 ? 38 : 70);
        assertNotEquals(Verdict.REFUS, creux.plan(70).verdict());
    }

    @Test
    void puitsIsoleComble()
    {
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        m.poser(3, 3, new Colonne(20, 20, 0));
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        assertEquals(70, cibleEn(plan, 3, 3).cible());
        assertEquals(50, plan.blocs());
        rejoueSansRien(m, 70);
    }

    @Test
    void lacProfondSousLaMoitieComble()
    {
        // 30 colonnes d'un lac de 20 de fond, surface juste sous P : mesuré depuis la surface, ce n'est pas une faille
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
    void inconnu()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        m.poser(4, 4, Colonne.HORS);
        assertEquals(Verdict.INCONNU, m.plan(70).verdict());
        // Dans l'emprise + 6 : on attend encore
        final Monde pres = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        pres.poser(10, 2, Colonne.HORS);
        assertEquals(Verdict.INCONNU, pres.plan(70).verdict());
        // Dans la marge utile : le plan se fait, et dit qu'il est partiel
        final Monde marge = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        marge.poser(11, 2, Colonne.HORS);
        final Plan partiel = marge.plan(70);
        assertEquals(Verdict.OK, partiel.verdict());
        assertTrue(partiel.partiel());
        // Plus loin que la marge utile : rien à dire
        final Monde loin = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        loin.poser(20, 2, Colonne.HORS);
        assertFalse(loin.plan(70).partiel());
    }

    @Test
    void inconnuDansLeTalusPasDEscarpementContreLui()
    {
        // Un remblai de 6 qui bute sur des colonnes non chargées : partiel, et aucune colonne n'est marquée contre l'inconnu
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 64);
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            for (int x = 18; x < m.minX + m.w; x++)
            {
                m.poser(x, z, Colonne.HORS);
            }
        }
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        assertTrue(plan.partiel());
        for (int z = 0; z <= 9; z++)
        {
            final Cible bord = cibleEn(plan, 17, z);
            assertTrue(bord == null || bord.nature() != Nature.SOUTENEMENT, "escarpement contre l'inconnu : " + bord);
        }
    }

    // --- Obstacles ---

    @Test
    void cheminBatiTraiteEnObstacle()
    {
        // Un remblai de 6 ; un chemin (BATI) traverse le talus à 4 colonnes : il n'est pas touché, le talus s'arrête
        // contre lui en escarpement
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 64);
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            m.poser(13, z, new Colonne(64, 64, BATI));
        }
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict());
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            final Cible chemin = cibleEn(plan, 13, z);
            assertTrue(chemin == null || chemin.cible() == chemin.sol() && chemin.nature() != Nature.SOUTENEMENT, "chemin touché : " + chemin);
        }
        final Cible contre = cibleEn(plan, 12, 5);
        assertNotNull(contre);
        assertTrue(contre.cible() >= 68, "remblai contre le chemin : " + contre);
        assertEquals(Nature.SOUTENEMENT, contre.nature());
        m.sansMarche(plan);
        rejoueSansRien(m, 70);
    }

    @Test
    void deblaiRemonteVersUnVoisinPlusHaut()
    {
        // Un déblai de 6 ; un voisin intouchable à 8 colonnes, au sol d'origine. Sans remontée, la face mise à nu serait la
        // sienne (un mur de terre qu'on n'a pas le droit d'habiller) : le déblai remonte vers lui d'un bloc par colonne
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 76);
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            m.poser(17, z, new Colonne(76, 76, INTOUCHABLE));
        }
        final Plan plan = m.plan(70);
        for (int z = 0; z <= 9; z++)
        {
            for (int x = 13; x <= 16; x++)
            {
                final Cible c = cibleEn(plan, x, z);
                final int apres = c == null ? 76 : c.cible();
                assertTrue(apres >= 76 - (17 - x), "déblai qui ne remonte pas vers le voisin en " + x + "," + z + " : " + c);
            }
        }
        m.sansMarche(plan);
    }

    @Test
    void voisinIntouchableEscarpement()
    {
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 64);
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            for (int x = 13; x < m.minX + m.w; x++)
            {
                m.poser(x, z, new Colonne(64, 64, INTOUCHABLE));
            }
        }
        final Plan plan = m.plan(70);
        for (final Cible c : plan.cibles())
        {
            assertTrue(c.x() < 13, "écrit chez le voisin : " + c);
        }
        // Le remblai descend jusqu'au voisin : le mur qui reste est contre le bâtiment posé trop haut, jamais chez le voisin
        assertNull(cibleEn(plan, 12, 5), "le sol devant le voisin ne monte pas");
        m.appliquer(plan);
        assertTrue(m.en(11, 5).sol() <= 65, "sol à " + m.en(11, 5).sol() + " à deux colonnes du voisin");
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
    void batiNiveleSousLeBatimentIntactAilleurs()
    {
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> 70);
        m.poser(2, 2, new Colonne(72, 72, BATI));
        m.poser(9, 2, new Colonne(75, 75, BATI));
        m.poser(8, 2, new Colonne(75, 75, 0));
        m.poser(2, 6, new Colonne(72, 72, BATI));
        final Plan plan = m.plan(70);
        final Cible c = cibleEn(plan, 2, 2);
        assertNotNull(c);
        assertEquals(70, c.cible());
        final Cible t = cibleEn(plan, 9, 2);
        assertTrue(t == null || t.cible() == 75, "le bâti du talus garde sa hauteur");
        final Cible tablier = cibleEn(plan, 2, 6);
        assertTrue(tablier == null || tablier.cible() == 72, "le bâti du tablier garde sa hauteur");
    }

    @Test
    void platformeAuBordDUnLacSansRefus()
    {
        // L'ancien refus « mur sorti du lac » : la colonne qui touche l'emprise est comblée, 12 blocs au-dessus de l'eau
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> 70);
        for (int z = m.minZ; z < m.minZ + m.h; z++)
        {
            for (int x = 10; x < m.minX + m.w; x++)
            {
                m.poser(x, z, x == 10 ? new Colonne(61, 50, EAU) : new Colonne(58, 48, EAU));
            }
        }
        final Plan plan = m.plan(70);
        assertEquals(Verdict.APLANIR, plan.verdict(), plan.raison());
        assertEquals(Nature.SOUTENEMENT, cibleEn(plan, 10, 5).nature());
        assertEquals(70, cibleEn(plan, 10, 5).cible());
        assertNull(cibleEn(plan, 11, 5), "le lac n'est pas comblé");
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
        loin.poser(2, -23, new Colonne(70, 68, EAU));
        assertNull(cibleEn(loin.plan(66), 2, -23));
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

    // --- Colonnes hors d'atteinte ---

    @Test
    void falaiseEnContrebasNiRefuseeNiComblee()
    {
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 11 ? 40 : 70);
        final Plan plan = m.plan(70);
        assertNotEquals(Verdict.REFUS, plan.verdict());
        for (final Cible c : plan.cibles())
        {
            // Seul le tablier (une à trois colonnes) est rempli devant la façade ; au-delà, la falaise reste
            assertTrue(c.x() < 11 || c.cible() == c.sol() || dansLeTablier(m.emprise, c.x(), c.z()) && c.cible() == 70, "vide comblé : " + c);
        }
    }

    @Test
    void tablierRempliAuBordDUnTrou()
    {
        // Un trou de 20 sous P à 2 colonnes de l'emprise (creux24 de T9) : le tablier est rempli à P, la paroi recule d'autant
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 11 ? 50 : 70);
        final Plan plan = m.plan(70);
        int remplies = 0;
        for (int z = 0; z <= 9; z++)
        {
            final Cible c = cibleEn(plan, 11, z);
            if (dansLeTablier(m.emprise, 11, z))
            {
                assertEquals(70, c.cible(), "tablier en 11," + z);
                remplies++;
            }
        }
        assertTrue(remplies >= 5, "tablier rempli sur " + remplies + " colonnes");
        m.sansMarche(plan);
        rejoueSiBouge(m, 70);
    }

    @Test
    void gradinsNonParallelesSurPenteForte()
    {
        // Versant d'un bloc par colonne : les lignes de niveau du déblai ne longent plus le bâtiment
        final Monde m = versant(1.0);
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        final Plan plan = m.plan(p);
        final Map<Long, Cible> f = m.parColonne(plan);
        for (final int niveau : new int[] {5, 6})
        {
            final Set<Integer> ou = new HashSet<>();
            for (int z = 0; z <= 11; z++)
            {
                int x = 16;
                while (x < 16 + MARGE_MAX && (f.containsKey(cle(x, z)) ? f.get(cle(x, z)).cible() : m.en(x, z).sol()) < p + niveau)
                {
                    x++;
                }
                ou.add(x);
            }
            assertTrue(ou.size() >= 3, "ligne de niveau " + niveau + " droite : " + ou);
        }
        m.sansMarche(plan);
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
                assertTrue(c.cible() - c.sol() <= (dansLeTablier(m.emprise, c.x(), c.z()) ? remblaiTablier(R) : R.ravinProfondeur()),
                  "colonne de marge trop remontée : " + c);
            }
            if (c.z() >= 2 && c.z() <= 7)
            {
                assertTrue(c.x() < 15 || c.cible() == c.sol(), "ravin ou ce qu'il cache touché : " + c);
            }
        }
        m.sansMarche(plan);
        rejoueSiBouge(m, 70);
    }

    @Test
    void trouDeLaMargeLaisseSansIlot()
    {
        // Un creux à 20 sous P dans la marge, avec une colonne moins basse isolée dedans : rien n'est remonté de plus de
        // ravinProfondeur, et la colonne isolée n'est pas remontée seule en pilier
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 14 ? 50 : 70);
        m.poser(16, 5, new Colonne(60, 60, 0));
        final Plan plan = m.plan(70);
        assertNotEquals(Verdict.REFUS, plan.verdict());
        final Cible ilot = cibleEn(plan, 16, 5);
        assertTrue(ilot == null || ilot.cible() == ilot.sol(), "pilier : " + ilot);
        for (final Cible c : plan.cibles())
        {
            assertTrue(m.emprise.distance(c.x(), c.z()) <= 1 || c.cible() - c.sol() <= R.ravinProfondeur(), "trop remontée : " + c);
        }
    }

    @Test
    void puitsDeLaMargeComble()
    {
        // Partie j1 (Entrepôt au bord du creux) : un trou de 20 au pied de la plateforme, que le tablier comble presque tout ;
        // ses colonnes de la marge, entourées de sol, ne restent pas un puits de 20 blocs au milieu du talus
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 10 && x <= 13 && z >= 4 && z <= 6 ? 50 : 70);
        final Plan plan = m.plan(70);
        final Map<Long, Cible> f = m.parColonne(plan);
        for (int x = 10; x <= 13; x++)
        {
            for (int z = 4; z <= 6; z++)
            {
                final Cible c = f.get(cle(x, z));
                assertTrue(c != null && c.cible() == 70, "puits en " + x + "," + z + " : " + c);
            }
        }
        m.sansMarche(plan);
        rejoueSiBouge(m, 70);
    }

    @Test
    void grandTrouDeLaMargeToujoursLaisse()
    {
        // Le même trou, mais qui file loin dans la marge : ce n'est plus un puits, il reste un creux hors d'atteinte
        final Monde m = new Monde(new Emprise(0, 0, 9, 9), (x, z) -> x >= 10 && z >= 4 && z <= 6 ? 50 : 70);
        final Plan plan = m.plan(70);
        for (final Cible c : plan.cibles())
        {
            assertTrue(m.emprise.distance(c.x(), c.z()) <= 1 || dansLeTablier(m.emprise, c.x(), c.z())
                         || c.cible() - c.sol() <= R.ravinProfondeur(), "trop remontée : " + c);
        }
    }

    /** Aucune colonne que le talus déplace ne finit plus basse que ses quatre voisines (un trou d'un bloc, partie j1). */
    private static void sansCuvette(final Monde m, final Plan plan)
    {
        final Map<Long, Cible> f = m.parColonne(plan);
        for (final Cible c : plan.cibles())
        {
            if (c.nature() != Nature.TALUS)
            {
                continue;
            }
            int bas = Integer.MAX_VALUE;
            boolean entouree = true;
            for (final int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                final int nx = c.x() + d[0];
                final int nz = c.z() + d[1];
                if (!m.contient(nx, nz) || !m.en(nx, nz).terre())
                {
                    entouree = false;
                    break;
                }
                final Cible v = f.get(cle(nx, nz));
                bas = Math.min(bas, v != null ? v.cible() : m.en(nx, nz).sol());
            }
            assertFalse(entouree && bas > c.cible(), "trou d'un bloc en " + c.x() + "," + c.z() + " : " + c);
        }
    }

    // --- Modes et idempotence ---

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

    private static void rejoueSiBouge(final Monde m, final int p)
    {
        if (!m.plan(p).cibles().isEmpty())
        {
            rejoueSansRien(m, p);
        }
    }

    @Test
    void poseRejoueeSurTerrainBossele()
    {
        final Monde m = new Monde(new Emprise(0, 0, 7, 5), (x, z) -> 70 + (int) Math.round(2 * Math.sin(x * 0.7) + 1.5 * Math.cos(z * 0.5)));
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        m.sansMarche(m.plan(p));
        rejoueSansRien(m, p);
    }

    @Test
    void poseRejoueeGrandBatimentSurPente()
    {
        final Monde m = new Monde(new Emprise(0, 0, 29, 15), (x, z) -> 70 + Math.floorDiv(x, 3) / 2 + Math.floorDiv(z, 4));
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        m.sansMarche(m.plan(p));
        rejoueSansRien(m, p);
    }

    @Test
    void poseRejoueeSurCentTerrains()
    {
        // Des reliefs tirés d'une graine, du doux au très raide : jamais de refus, jamais de marche créée, et le plan
        // rejoué sur son résultat ne déplace plus rien
        for (int graine = 0; graine < 100; graine++)
        {
            final int g = graine;
            final double raideur = 0.2 + 0.03 * graine;
            final Emprise e = new Emprise(0, 0, 5 + graine % 17, 4 + graine % 11);
            final Monde m = new Monde(e, (x, z) -> 70 + (int) Math.round(raideur * (10 * Bruit.lisse(x, z, 12, g) + 4 * Bruit.lisse(x, z, 5, g + 1000))));
            final int p = hauteurConseillee(m.carte(), e, new int[0]);
            final Plan plan = m.plan(p);
            assertNotEquals(Verdict.REFUS, plan.verdict(), "graine " + graine + " : " + plan.raison());
            m.sansMarche(plan);
            sansCuvette(m, plan);
            m.appliquer(plan);
            final Plan second = m.plan(p);
            assertEquals(0, second.blocs(), "graine " + graine + " rejouée : " + second.cibles());
        }
    }

    @Test
    void poseRejoueeAvecLacDigueEtArbres()
    {
        // Un lac (surface 70) au nord de la cuvette : sa première rangée devient digue, et reste une rive au tour suivant
        final Monde m = new Monde(new Emprise(0, 0, 4, 4), (x, z) -> x >= -1 && x <= 5 && z >= -1 && z <= 5 ? 66 : 72);
        for (int z = m.minZ; z <= -4; z++)
        {
            for (int x = m.minX; x < m.minX + m.w; x++)
            {
                m.poser(x, z, new Colonne(70, 62, EAU));
            }
        }
        m.poser(1, 1, new Colonne(66, 64, EAU));
        m.poser(7, 7, new Colonne(72, 72, ARBRE));
        final Plan plan = m.plan(66);
        assertTrue(plan.cibles().stream().anyMatch(c -> c.nature() == Nature.DIGUE));
        rejoueSansRien(m, 66);
    }

    @Test
    void entretienNeRemetQueLaPlateforme()
    {
        final Monde m = versant(1.0);
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        final Plan pose = m.plan(p);
        m.appliquer(pose);
        assertTrue(m.plan(p, Mode.ENTRETIEN).cibles().isEmpty(), "rien n'a bougé : rien à entretenir");

        // Un bloc creusé dans le tablier, trois dans le remblai du talus, un bloc posé (BATI) dans l'emprise
        final Cible tablier = pose.cibles().stream()
          .filter(c -> c.nature() == Nature.PLATEFORME && m.emprise.distance(c.x(), c.z()) > 1).findFirst().orElseThrow();
        final Cible talus = pose.cibles().stream()
          .filter(c -> c.nature() == Nature.TALUS && c.cible() > c.sol() && m.emprise.distance(c.x(), c.z()) > 8).findFirst().orElseThrow();
        m.poser(tablier.x(), tablier.z(), new Colonne(p - 1, p - 1, 0));
        m.poser(talus.x(), talus.z(), new Colonne(talus.cible() - 3, talus.cible() - 3, 0));
        m.poser(3, 3, new Colonne(p + 4, p + 4, BATI));
        final Plan entretien = m.plan(p, Mode.ENTRETIEN);
        assertEquals(1, entretien.cibles().size(), "cette seule colonne : " + entretien.cibles());
        final Cible c = entretien.cibles().get(0);
        assertEquals(tablier.x(), c.x());
        assertEquals(tablier.z(), c.z());
        assertEquals(p, c.cible());
        assertEquals(Nature.PLATEFORME, c.nature());
        assertEquals(1, entretien.blocs());
        assertEquals(0, entretien.aLire());

        // La pose, elle, refait aussi le talus et nivelle le bloc posé
        final Plan repose = m.plan(p);
        assertNotNull(cibleEn(repose, talus.x(), talus.z()));
        assertEquals(p, cibleEn(repose, 3, 3).cible());
    }

    @Test
    void entretienSurTerrainJamaisTerrasseSansTalus()
    {
        final Monde m = versant(1.0);
        final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
        final Plan plan = m.plan(p, Mode.ENTRETIEN);
        assertEquals(Verdict.APLANIR, plan.verdict());
        for (final Cible c : plan.cibles())
        {
            assertTrue(m.emprise.distance(c.x(), c.z()) <= 3, "talus recalculé : " + c);
            assertTrue(c.cible() == p || c.cible() == c.sol(), "hors plateforme : " + c);
        }
    }

    // --- Plans en butte (La Comté) et talus de forte pente ---

    /**
     * Le plan de la partie j3 (habitation de La Comté, emprise 24 × 16) : une butte montée par le plan lui-même, à 3 au-dessus
     * de P au nord, à 2 au sud, rien à l'est (la cour, au niveau de P).
     */
    private static Bords butte(final Emprise e, final int p)
    {
        final int lx = e.maxX() - e.minX() + 1;
        final int lz = e.maxZ() - e.minZ() + 1;
        final int[] haut = new int[lx * lz];
        java.util.Arrays.fill(haut, SANS_HAUTEUR);
        for (int z = 0; z < lz; z++)
        {
            for (int x = 0; x < lx - 6; x++)
            {
                haut[x + lx * z] = p + (z < lz / 2 ? 3 : 2) + (x > 2 && x < lx - 9 && z > 2 && z < lz - 3 ? 2 : 0);
            }
        }
        return new Bords(e.minX(), e.minZ(), lx, lz, haut);
    }

    /** Colonnes de la marge (distance 1 à 3) plus basses que le haut du plan sur sa colonne de bord la plus proche, et le pire écart. */
    private static int[] fosse(final Monde m, final Plan plan, final Bords bords)
    {
        final Map<Long, Cible> f = m.parColonne(plan);
        final Emprise e = m.emprise;
        int n = 0;
        int pire = 0;
        for (int z = e.minZ() - 3; z <= e.maxZ() + 3; z++)
        {
            for (int x = e.minX() - 3; x <= e.maxX() + 3; x++)
            {
                if (e.contient(x, z))
                {
                    continue;
                }
                final int bord = bords.en(Math.max(e.minX(), Math.min(e.maxX(), x)), Math.max(e.minZ(), Math.min(e.maxZ(), z)));
                if (bord == SANS_HAUTEUR)
                {
                    continue;
                }
                final int fin = f.containsKey(cle(x, z)) ? f.get(cle(x, z)).cible() : m.en(x, z).sol();
                // Seulement ce que le plan a creusé, ou un sol bas qu'il a laissé contre le bord
                if (fin < bord && (fin < m.en(x, z).sol() || e.distance(x, z) <= 1))
                {
                    n++;
                    pire = Math.max(pire, bord - fin);
                }
            }
        }
        return new int[] {n, pire};
    }

    @Test
    void butteDuPlanSansFosse()
    {
        // Partie j3 : terrain à 75 autour d'une habitation posée à 71. Sans le relief du plan, la rangée qui touche l'emprise
        // était creusée à 71 au pied d'une butte de 74 : une tranchée d'une colonne
        final Emprise e = new Emprise(0, 0, 23, 15);
        final int p = 71;
        final Bords bords = butte(e, p);
        for (final int autour : new int[] {75, 68})
        {
            final Monde m = new Monde(e, (x, z) -> e.contient(x, z) ? p : autour);
            final Plan sans = Sol.plan(m.carte(), e, p, R, Mode.POSE, Bords.AUCUN);
            final Plan avec = Sol.plan(m.carte(), e, p, R, Mode.POSE, bords);
            final int[] avant = fosse(m, sans, bords);
            final int[] apres = fosse(m, avec, bords);
            System.out.println("butte, terrain à " + autour + " : fossé sans le relief du plan " + avant[0] + " colonnes (pire -" + avant[1]
                                 + "), avec " + apres[0] + " (pire -" + apres[1] + ")");
            assertEquals(0, apres[0], "colonnes plus basses que le bord du plan : " + apres[0] + ", pire -" + apres[1]);
            assertTrue(avant[0] > 0, "le cas reproduit bien le fossé");
            m.sansMarche(avec);
            // La cour, elle, reste à P
            for (int z = e.minZ(); z <= e.maxZ(); z++)
            {
                final Cible c = cibleEn(avec, e.maxX() + 1, z);
                assertEquals(p, c != null ? c.cible() : m.en(e.maxX() + 1, z).sol(), "cour en " + (e.maxX() + 1) + "," + z);
            }
            m.appliquer(avec);
            assertEquals(0, Sol.plan(m.carte(), e, p, R, Mode.POSE, bords).blocs(), "rejoué");
        }
    }

    /** Pour chaque niveau, l'étendue (en colonnes) des positions de sa ligne de niveau le long du bâtiment, côté déblai. */
    private static int[] lignes(final Monde m, final Plan plan, final int p, final int[] niveaux)
    {
        final Map<Long, Cible> f = m.parColonne(plan);
        final int[] etendue = new int[niveaux.length];
        for (int k = 0; k < niveaux.length; k++)
        {
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (int z = m.emprise.minZ(); z <= m.emprise.maxZ(); z++)
            {
                int x = m.emprise.maxX() + 1;
                while (x < m.minX + m.w - 1 && (f.containsKey(cle(x, z)) ? f.get(cle(x, z)).cible() : m.en(x, z).sol()) < p + niveaux[k])
                {
                    x++;
                }
                min = Math.min(min, x);
                max = Math.max(max, x);
            }
            etendue[k] = max - min;
        }
        return etendue;
    }

    /** Largeur moyenne du talus côté déblai : de l'emprise à la dernière colonne touchée, rangée par rangée. */
    private static double largeurTalus(final Monde m, final Plan plan)
    {
        final Map<Long, Cible> f = m.parColonne(plan);
        double somme = 0;
        int n = 0;
        for (int z = m.emprise.minZ(); z <= m.emprise.maxZ(); z++)
        {
            int dernier = 0;
            for (int x = m.emprise.maxX() + 1; x < m.minX + m.w; x++)
            {
                final Cible c = f.get(cle(x, z));
                if (c != null && c.cible() != c.sol())
                {
                    dernier = x - m.emprise.maxX();
                }
            }
            somme += dernier;
            n++;
        }
        return somme / n;
    }

    @Test
    void talusDePenteForteIrregulier()
    {
        // Retour 3 de Duncan, toujours vu en j3 : sur forte pente, des gradins d'un bloc droits et réguliers le long du bâtiment
        final int[] niveaux = {2, 4, 6, 8, 10, 12};
        for (final double raideur : new double[] {0.6, 1.0})
        {
            // Une habitation de 14 × 24 dont le long côté fait face à l'amont
            final Monde m = new Monde(new Emprise(0, 0, 13, 23), (x, z) -> 70 + (int) Math.floor(raideur * x));
            final int p = hauteurConseillee(m.carte(), m.emprise, new int[0]);
            final Plan plan = m.plan(p);
            final int[] etendue = lignes(m, plan, p, niveaux);
            System.out.println("versant " + raideur + " : marge " + plan.marge() + ", pente " + plan.pente() + " %, talus large de "
                                 + String.format(java.util.Locale.ROOT, "%.1f", largeurTalus(m, plan)) + " colonnes, lignes de niveau "
                                 + java.util.Arrays.toString(niveaux) + " étalées sur " + java.util.Arrays.toString(etendue) + " colonnes");
            int ondulees = 0;
            for (final int t : etendue)
            {
                ondulees += t >= 3 ? 1 : 0;
            }
            assertTrue(ondulees >= niveaux.length - 1, "lignes de niveau droites : " + java.util.Arrays.toString(etendue));
            m.sansMarche(plan);
            rejoueSansRien(m, p);
        }
    }

    // --- Réglages ---

    @Test
    void reglagesParDefaut()
    {
        final Reglages d = Reglages.DEFAUT;
        assertEquals(40, d.penteCentiemes());
        assertEquals(12, d.ravinProfondeur());
        assertEquals(MARGE_MAX, d.margeMax());
        assertEquals(50, d.eauProfondePourCent());
        assertEquals(32, d.failleProfondeur());
        assertEquals(25, d.faillePourCent());
    }

    @Test
    void margeMaxReglable()
    {
        final Monde m = versant(1.0);
        final Reglages court = new Reglages(40, 12, 12, 50, 32, 25);
        final Plan plan = Sol.plan(m.carte(), m.emprise, 78, court);
        assertEquals(12, plan.marge());
        assertEquals(0, plan.aLire());
        for (final Cible c : plan.cibles())
        {
            assertTrue(m.emprise.distance(c.x(), c.z()) <= 12, "au-delà de la marge : " + c);
        }
    }

    // --- Bord d'un ravin (raide16, partie talus-fosse) ---

    /**
     * raide16 : à l'est de l'Habitation, une pente qui descend vers une corniche, puis un ravin de 30. Le remblai du talus
     * rehaussait la lèvre du ravin (paroi de 30 à 48 blocs), et le ravin, jamais au repos, étirait la marge à 36.
     */
    @Test
    void levreDUnRavinJamaisRehaussee()
    {
        final Emprise e = new Emprise(0, 0, 13, 13);
        final IntBinaryOperator corniche = (x, z) -> x <= 13 ? 70 : x <= 16 ? 70 - 3 * (x - 13) : x <= 21 ? 62 - (x - 17) : 70;
        final IntBinaryOperator ravin = (x, z) -> x >= 22 && x <= 27 ? 19 : corniche.applyAsInt(x, z);
        final Monde sans = new Monde(e, corniche);
        final Monde avec = new Monde(e, ravin);
        final Plan planSans = sans.plan(70);
        final Plan planAvec = avec.plan(70);
        System.out.println("ravin : marge " + planSans.marge() + " -> " + planAvec.marge() + ", pente " + planSans.pente() + " -> " + planAvec.pente());
        assertTrue(planAvec.marge() <= planSans.marge(), "le ravin étire la marge : " + planSans.marge() + " -> " + planAvec.marge());
        final Map<Long, Cible> f = avec.parColonne(planAvec);
        for (int z = -6; z <= 19; z++)
        {
            final Cible levre = f.get(cle(21, z));
            assertTrue(levre == null || levre.cible() <= avec.en(21, z).sol(), "lèvre du ravin rehaussée en 21," + z + " : " + levre);
        }
        avec.sansMarche(planAvec);
        rejoueSansRien(avec, 70);
    }
}
