package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que le joueur voit après ses gestes : trou bouché, zone plate, eau qui tient, interdit annoncé. Pas de recette interne. */
class BrosseTest
{
    private static final int L = 128;
    private static final int C = 64;

    /** Un monde plat de 128 × 128 dont les passes changent vraiment les hauteurs. */
    private static final class Monde
    {
        final int[] sol = new int[L * L];
        final int[] lit = new int[L * L];
        final int[] drapeaux = new int[L * L];

        Monde(final int hauteur)
        {
            java.util.Arrays.fill(sol, hauteur);
            java.util.Arrays.fill(lit, hauteur);
        }

        int i(final int x, final int z)
        {
            return x + L * z;
        }

        int en(final int x, final int z)
        {
            return sol[i(x, z)];
        }

        void met(final int x, final int z, final int h)
        {
            sol[i(x, z)] = h;
            lit[i(x, z)] = h;
        }

        void eau(final int x, final int z, final int surface, final int fond)
        {
            sol[i(x, z)] = surface;
            lit[i(x, z)] = fond;
            drapeaux[i(x, z)] = Sol.EAU;
        }

        Sol.Colonne lire(final int x, final int z)
        {
            return x < 0 || z < 0 || x >= L || z >= L ? Sol.Colonne.HORS : new Sol.Colonne(sol[i(x, z)], lit[i(x, z)], drapeaux[i(x, z)]);
        }

        Brosse.Passe passe(final Brosse.Geste g, final int x, final int z, final int d)
        {
            final Brosse.Passe p = g.passe(this::lire, x, z, d);
            for (final Sol.Cible c : p.cibles())
            {
                assertEquals(sol[i(c.x(), c.z())], c.sol(), "le geste connaît le sol qu'il change");
                assertEquals(0, drapeaux[i(c.x(), c.z())] & (Sol.INTOUCHABLE | Sol.BATI | Sol.INCONNU), "jamais une colonne interdite");
                met(c.x(), c.z(), c.cible());
                drapeaux[i(c.x(), c.z())] = 0;
            }
            return p;
        }

        void tenir(final Brosse.Mode mode, final int sens, final int x, final int z, final int d, final int passes)
        {
            final Brosse.Geste g = new Brosse.Geste(mode, sens);
            for (int k = 0; k < passes; k++)
            {
                passe(g, x, z, d);
            }
        }

        /** Aucune eau au-dessus d'un sol sec voisin. */
        void eauTient()
        {
            for (int z = 1; z < L - 1; z++)
            {
                for (int x = 1; x < L - 1; x++)
                {
                    if ((drapeaux[i(x, z)] & Sol.EAU) != 0)
                    {
                        for (final int[] c : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                        {
                            final int v = i(x + c[0], z + c[1]);
                            assertTrue((drapeaux[v] & Sol.EAU) != 0 || sol[v] >= en(x, z), "eau suspendue en " + x + " " + z);
                        }
                    }
                }
            }
        }
    }

    private static void disque(final int rayon, final java.util.function.BiConsumer<Integer, Integer> f)
    {
        for (int z = -rayon; z <= rayon; z++)
        {
            for (int x = -rayon; x <= rayon; x++)
            {
                if (x * x + z * z <= rayon * rayon)
                {
                    f.accept(C + x, C + z);
                }
            }
        }
    }

    @Test
    void unTrouDe30BlocsSeBoucheAFleurEnQuelquesClics()
    {
        for (final int profondeur : new int[] {4, 12, 30, 60})
        {
            final Monde m = new Monde(64);
            disque(6, (x, z) -> m.met(x, z, 64 - profondeur));
            final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
            m.passe(g, C, C, 13);
            m.passe(g, C + 3, C, 13);
            m.passe(g, C - 3, C + 1, 13);
            m.passe(g, C, C - 3, 13);
            assertTrue(g.trou());
            for (final int h : m.sol)
            {
                assertEquals(64, h, "trou de " + profondeur + " : à fleur, sans bosse autour");
            }
        }
    }

    /** Contre-visite 2 du 24/12 : Élever tenu dans un trou plein d'eau montait une butte. */
    @Test
    void unTrouPleinDEauSeCombleAFleurMemeEnTenant()
    {
        for (final int bas : new int[] {0, 1, 8})
        {
            final Monde m = new Monde(64);
            disque(5, (x, z) -> m.eau(x, z, 64 - bas, 50));
            m.tenir(Brosse.Mode.ELEVER, 1, C, C, 13, 20);
            for (int k = 0; k < m.sol.length; k++)
            {
                assertEquals(64, m.sol[k], "surface " + bas + " sous le bord, en " + k % L + "," + k / L);
                assertEquals(0, m.drapeaux[k] & Sol.EAU, "eau restée");
            }
        }
    }

    /** Le trou qu'on creuse à la brosse puis qu'on rebouche, avec le même pinceau, ne laisse pas de rigole autour. */
    @Test
    void unTrouCreuseALaBrosseSeReboucheSansTrace()
    {
        final Monde m = new Monde(70);
        m.tenir(Brosse.Mode.ELEVER, -1, C, C, 7, 22);
        assertTrue(m.en(C, C) < 62);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
        for (final int[] d : new int[][] {{0, 0}, {4, 0}, {-4, 0}, {0, 4}, {0, -4}})
        {
            m.passe(g, C + d[0], C + d[1], 7);
        }
        for (final int h : m.sol)
        {
            assertEquals(70, h);
        }
    }

    @Test
    void unTrouSeBoucheAuNiveauDeSonTourPasDeSonPointLePlusBas()
    {
        final Monde m = new Monde(70);
        for (int z = 0; z < L; z++)
        {
            for (int x = C + 5; x < L; x++)
            {
                m.met(x, z, 69);
            }
        }
        disque(5, (x, z) -> m.met(x, z, 55));
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
        m.passe(g, C, C, 13);
        assertEquals(70, g.visee());
        assertEquals(70, m.en(C - 3, C));
    }

    /** La fosse de l'écran 1 de Duncan : un cône de 44 de large et 50 de fond, une route au bord, le clic sur le flanc. */
    @Test
    void uneGrandeFosseSeBoucheMemeDepuisSonFlanc()
    {
        for (final int decale : new int[] {0, 10, 17})
        {
            final Monde m = new Monde(70);
            disque(22, (x, z) -> m.met(x, z, 70 - (int) (50 * Math.min(1, (22 - Math.hypot(x - C, z - C)) / 12))));
            for (int k = 0; k < L * L; k++)
            {
                if (k / L > C + 16)
                {
                    m.met(k % L, k / L, 66);
                    m.drapeaux[k] = Sol.BATI | Sol.INTOUCHABLE;
                }
            }
            final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
            m.passe(g, C, C - decale, 13);
            assertEquals(70, g.visee());
            assertEquals(70, m.en(C, C - decale));
        }
    }

    @Test
    void unVallonEvaseNEstPasUnTrou()
    {
        final Monde m = new Monde(70);
        disque(40, (x, z) -> m.met(x, z, 66 + (int) (Math.hypot(x - C, z - C) / 10)));
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
        m.passe(g, C, C, 9);
        assertFalse(g.trou());
        assertEquals(67, m.en(C, C));
    }

    /** Contre-visite 4 : un clic au fond d'un vallon plat montait une pyramide de 1 500 blocs. */
    @Test
    void unVallonAFondPlatNEstPasUnTrou()
    {
        final Monde m = new Monde(71);
        disque(40, (x, z) -> m.met(x, z, 61 + Math.max(0, Math.min(10, ((int) Math.hypot(x - C, z - C) - 14) / 2))));
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
        m.passe(g, C, C, 7);
        assertFalse(g.trou());
        assertEquals(62, m.en(C, C));
    }

    @Test
    void uneFailleOuverteAuxDeuxBoutsSeBouche()
    {
        final Monde m = new Monde(70);
        for (int z = 0; z < L; z++)
        {
            for (int x = C - 4; x <= C + 4; x++)
            {
                m.met(x, z, 40);
            }
        }
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
        for (int z = C - 20; z <= C + 20; z += 4)
        {
            m.passe(g, C, z, 13);
        }
        assertEquals(70, g.visee());
        for (int z = C - 20; z <= C + 20; z++)
        {
            for (int x = C - 4; x <= C + 4; x++)
            {
                assertEquals(70, m.en(x, z));
            }
        }
    }

    @Test
    void unAppuiLongSurDuPlatResteUnRelief()
    {
        final Monde m = new Monde(64);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
        m.passe(g, C, C, 9);
        assertFalse(g.trou());
        assertEquals(65, m.en(C, C), "un clic, un bloc");
        for (int k = 0; k < 100; k++)
        {
            m.passe(g, C, C, 9);
        }
        assertTrue(m.en(C, C) >= 64 + 60, "aucune limite de hauteur");
    }

    /** Contre-visite du 24/12 : 3 s d'appui sur une corniche dressaient une tour de terre à pic. */
    @Test
    void unAppuiLongAuBordDUnAPicRedevientUnePente()
    {
        final Monde m = new Monde(64);
        for (int z = 0; z < L; z++)
        {
            for (int x = C + 2; x < L; x++)
            {
                m.met(x, z, 44);
            }
        }
        m.tenir(Brosse.Mode.ELEVER, 1, C, C, 7, 15);
        assertTrue(m.en(C, C) >= 70, "le sol a monté");
        int pire = 0;
        for (int x = C; x < C + 12; x++)
        {
            pire = Math.max(pire, m.en(x, C) - m.en(x + 1, C));
        }
        System.out.println("berge : à-pic " + pire + ", centre " + m.en(C, C) + ", pied " + m.en(C + 2, C));
        assertTrue(pire <= 10, "l'à-pic de 20 est au moins coupé en deux : " + pire);
        assertTrue(m.en(C + 2, C) > 60, "le pied est remblayé : " + m.en(C + 2, C));
    }

    @Test
    void lisserAdouciVraimentUneBergeRaide()
    {
        final Monde m = new Monde(64);
        for (int z = 0; z < L; z++)
        {
            for (int x = 0; x < L; x++)
            {
                m.met(x, z, 64 + Math.clamp(2 * (x - C), 0, 14));
            }
        }
        final int[] avant = m.sol.clone();
        m.tenir(Brosse.Mode.LISSER, 1, C + 3, C, 15, 10);
        int bouge = 0;
        int pire = 0;
        for (int k = 0; k < avant.length; k++)
        {
            bouge += Math.abs(m.sol[k] - avant[k]);
        }
        for (int x = C - 5; x < C + 12; x++)
        {
            pire = Math.max(pire, Math.abs(m.en(x, C) - m.en(x + 1, C)));
        }
        System.out.println("berge : " + bouge + " blocs, marche " + pire);
        assertTrue(bouge >= 150, "deux secondes d'appui se voient : " + bouge);
        assertTrue(pire <= 2, "pas de marche : " + pire);
    }

    @Test
    void uneMontagneTresRaideRedevientPlate()
    {
        for (final int sens : new int[] {1, -1})
        {
            final Monde m = new Monde(64);
            for (int geste = 0; geste < 6; geste++)
            {
                m.tenir(Brosse.Mode.ELEVER, sens, C, C, 9, 40);
            }
            assertTrue(Math.abs(m.en(C, C) - 64) > 50, "la montagne est haute");
            final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.APLANIR, 1);
            for (int z = C - 40; z <= C + 40; z += 6)
            {
                for (int x = C - 40; x <= C + 40; x += 6)
                {
                    m.passe(g, x, z, 13);
                }
            }
            for (int z = C - 36; z <= C + 36; z++)
            {
                for (int x = C - 36; x <= C + 36; x++)
                {
                    assertEquals(64, m.en(x, z), "plat en " + x + " " + z);
                }
            }
        }
    }

    @Test
    void aplanirSurUnTerrainQuelconqueDonneDuPlatEnUnePasse()
    {
        final Random r = new Random(5);
        for (int essai = 0; essai < 40; essai++)
        {
            final Monde m = new Monde(64);
            for (int k = 0; k < L * L; k++)
            {
                m.met(k % L, k / L, 40 + r.nextInt(60));
            }
            final int d = Brosse.diametre(3 + r.nextInt(31));
            final int h = m.en(C, C);
            m.passe(new Brosse.Geste(Brosse.Mode.APLANIR, 1), C, C, d);
            for (int z = 0; z < L; z++)
            {
                for (int x = 0; x < L; x++)
                {
                    if (Brosse.poids(C, C, x, z, d) > 0)
                    {
                        assertEquals(h, m.en(x, z));
                    }
                }
            }
        }
    }

    @Test
    void lEauSeCombleSeVideEtNeResteJamaisSuspendue()
    {
        final Monde m = new Monde(64);
        disque(14, (x, z) -> m.eau(x, z, 63, 45));
        // Depuis la rive : le lac de 18 blocs de fond devient du sol
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.APLANIR, 1);
        m.passe(g, C - 18, C, 13);
        m.passe(g, C - 9, C, 13);
        assertEquals(64, m.en(C - 9, C));
        m.eauTient();
        // Creuser dedans vide la colonne, les voisines deviennent des berges
        m.tenir(Brosse.Mode.ELEVER, -1, C + 4, C, 7, 5);
        assertTrue(m.en(C + 4, C) < 46);
        m.eauTient();
    }

    @Test
    void lisserAdoucitSansCreerDeMarche()
    {
        final Monde m = new Monde(64);
        for (int z = 0; z < L; z++)
        {
            for (int x = C; x < L; x++)
            {
                m.met(x, z, 76);
            }
        }
        for (int k = 0; k < 4; k++)
        {
            m.tenir(Brosse.Mode.LISSER, 1, C, C, 15, 30);
        }
        for (int x = C - 4; x < C + 4; x++)
        {
            assertTrue(Math.abs(m.en(x, C) - m.en(x + 1, C)) <= 4, "marche de " + Math.abs(m.en(x, C) - m.en(x + 1, C)));
        }
    }

    @Test
    void lInterditEstAnnonceAvecSaRaisonEtRienDAutre()
    {
        final Monde m = new Monde(64);
        m.met(C + 1, C, 80);
        m.drapeaux[m.i(C + 1, C)] = Sol.INTOUCHABLE | Brosse.Raison.BATIMENT.drapeau();
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
        final Brosse.Apercu a = g.apercu(m::lire, C, C, 7);
        for (final Brosse.Case c : a.masque())
        {
            final boolean mur = c.x() == C + 1 && c.z() == C;
            assertEquals(mur ? Brosse.Raison.BATIMENT : Brosse.Raison.AUCUNE, c.raison());
        }
        final Brosse.Passe p = m.passe(g, C, C, 7);
        assertFalse(p.bloquee());
        assertEquals(1, p.interdites().size());

        disque(20, (x, z) -> m.drapeaux[m.i(x, z)] = Sol.INTOUCHABLE | Brosse.Raison.AUTRE_VILLE.drapeau());
        final Brosse.Passe rien = m.passe(new Brosse.Geste(Brosse.Mode.APLANIR, 1), C, C, 7);
        assertTrue(rien.bloquee());
        assertEquals(Brosse.Raison.AUTRE_VILLE, rien.raison());
    }

    @Test
    void aucuneColonneSeuleApresDesGestesQuelconques()
    {
        final Random r = new Random(3);
        for (int essai = 0; essai < 30; essai++)
        {
            final Monde m = new Monde(64);
            for (int k = 0; k < L * L; k++)
            {
                m.met(k % L, k / L, 64 + (k % L) / 5 + (k / L) / 7);
            }
            for (int geste = 0; geste < 12; geste++)
            {
                m.tenir(Brosse.Mode.values()[r.nextInt(3)], r.nextInt(4) == 0 ? -1 : 1, C - 12 + r.nextInt(24), C - 12 + r.nextInt(24), 3 + 2 * r.nextInt(7),
                  1 + r.nextInt(20));
            }
            for (int z = 1; z < L - 1; z++)
            {
                for (int x = 1; x < L - 1; x++)
                {
                    final int max = Math.max(Math.max(m.en(x - 1, z), m.en(x + 1, z)), Math.max(m.en(x, z - 1), m.en(x, z + 1)));
                    assertTrue(m.en(x, z) <= max + 1, "essai " + essai + " : colonne seule en " + x + " " + z + ", + " + (m.en(x, z) - max));
                }
            }
        }
    }

    /** L'aperçu ne ment pas : ce qu'il montre avant le clic est ce que la première passe fait. */
    @Test
    void lApercuEstLaPremierePasse()
    {
        final Random r = new Random(9);
        for (int essai = 0; essai < 60; essai++)
        {
            final Monde m = new Monde(64);
            for (int k = 0; k < L * L; k++)
            {
                m.met(k % L, k / L, 60 + r.nextInt(12));
                if (r.nextInt(12) == 0)
                {
                    m.eau(k % L, k / L, 66, 58);
                }
                if (r.nextInt(20) == 0)
                {
                    m.drapeaux[k] |= Sol.INTOUCHABLE;
                }
            }
            final Brosse.Mode mode = Brosse.Mode.values()[essai % 3];
            final Brosse.Geste g = new Brosse.Geste(mode, essai % 2 == 0 ? 1 : -1);
            final Brosse.Apercu a = g.apercu(m::lire, C, C, 11);
            final Brosse.Passe p = g.passe(m::lire, C, C, 11);
            final java.util.Map<Long, Integer> faites = new java.util.HashMap<>();
            p.cibles().forEach(c -> faites.put((long) c.x() * L + c.z(), c.cible()));
            for (final Brosse.Case c : a.masque())
            {
                assertEquals(c.cible(), faites.getOrDefault((long) c.x() * L + c.z(), c.sol()), mode + " en " + c.x() + " " + c.z());
            }
            assertEquals(a.visee(), g.visee());
        }
    }

    /** Contre-visite 5 : appuyer à côté du trou puis glisser dedans poussait un pic. */
    @Test
    void eleverQuiGlisseDansUnTrouLeBouche()
    {
        final Monde m = new Monde(64);
        disque(8, (x, z) -> m.met(x, z, 52));
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1);
        m.passe(g, C - 12, C, 5);
        for (int k = 0; k < 40; k++)
        {
            m.passe(g, C, C, 21);
        }
        disque(6, (x, z) -> assertEquals(64, m.en(x, z), "le trou n'est pas à fleur"));
    }

    /** Contre-visite 5 : aplanir depuis un talus enterrait le bâtiment d'à côté jusqu'au toit. */
    @Test
    void aplanirNEnterrePasLeBatimentVoisin()
    {
        final Monde m = new Monde(64);
        for (int z = 0; z < L; z++)
        {
            for (int x = 0; x < C - 8; x++)
            {
                m.met(x, z, 70);
            }
        }
        final List<RegleBrosse.Batiment> maison = List.of(new RegleBrosse.Batiment(new net.minecraft.world.level.levelgen.structure.BoundingBox(C, 60, C - 5, C + 10, 80, C + 5), false, 64, null));
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.APLANIR, 1);
        for (int x = C - 14; x <= C; x++)
        {
            for (final Sol.Cible c : g.passe(Brosse.Lecture.pres(m::lire, maison), x, C, 13).cibles())
            {
                m.met(c.x(), c.z(), c.cible());
            }
        }
        for (int d = 1; d <= 6; d++)
        {
            assertTrue(m.en(C - d, C) <= 64 + d - 1, "à " + d + " du mur : " + m.en(C - d, C));
        }
        assertEquals(70, m.en(C - 12, C), "loin du mur, le geste garde sa hauteur");
    }
}
