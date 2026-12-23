package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * La brosse de terraformation : forme du pinceau, un bloc au premier clic, Aplanir à la hauteur du début, lissage qui
 * s'arrête, limite ±12, et deux propriétés tenues sur 200 terrains tirés d'une graine (aucune marche créée de plus
 * d'un bloc, aucune colonne qui recule pendant un geste).
 */
class BrosseTest
{
    private static final int L = 96;
    private static final Brosse.Origine SOL = (x, z, sol) -> sol;

    /** Un monde de test : la brosse le lit colonne par colonne (une seule fois chacune) et on y écrit ses cibles. */
    private static final class Monde
    {
        final int[] sol = new int[L * L];
        final int[] lit = new int[L * L];
        final int[] drapeaux = new int[L * L];
        final Set<Long> lues = new HashSet<>();

        Monde(final IntBinaryOperator hauteur)
        {
            for (int z = 0; z < L; z++)
            {
                for (int x = 0; x < L; x++)
                {
                    sol[x + L * z] = hauteur.applyAsInt(x, z);
                    lit[x + L * z] = sol[x + L * z];
                }
            }
        }

        boolean dedans(final int x, final int z)
        {
            return x >= 0 && z >= 0 && x < L && z < L;
        }

        Sol.Colonne en(final int x, final int z)
        {
            return dedans(x, z) ? new Sol.Colonne(sol[x + L * z], lit[x + L * z], drapeaux[x + L * z]) : Sol.Colonne.HORS;
        }

        /** Lecture qui échoue si le geste relit une colonne. */
        Brosse.Lecture uneFois()
        {
            return (x, z) ->
            {
                assertTrue(lues.add(((long) x << 32) | (z & 0xFFFFFFFFL)), "colonne " + x + "," + z + " lue deux fois");
                return en(x, z);
            };
        }

        Sol.Carte carte()
        {
            final Sol.Colonne[] c = new Sol.Colonne[L * L];
            for (int z = 0; z < L; z++)
            {
                for (int x = 0; x < L; x++)
                {
                    c[x + L * z] = en(x, z);
                }
            }
            return new Sol.Carte(0, 0, L, L, c);
        }

        void ecrire(final List<Sol.Cible> cibles)
        {
            for (final Sol.Cible c : cibles)
            {
                final int i = c.x() + L * c.z();
                assertEquals(sol[i], c.sol(), "le geste connaît le sol actuel de " + c.x() + "," + c.z());
                sol[i] = c.cible();
                lit[i] = c.cible();
                drapeaux[i] &= ~(Sol.EAU | Sol.ARBRE);
            }
        }

        int sol(final int x, final int z)
        {
            return sol[x + L * z];
        }
    }

    private static int masque(final int cx, final int cz, final int d)
    {
        int n = 0;
        for (int z = cz - 15; z <= cz + 15; z++)
        {
            for (int x = cx - 15; x <= cx + 15; x++)
            {
                if (Brosse.poids(cx, cz, x, z, d) > 0)
                {
                    n++;
                }
            }
        }
        return n;
    }

    // ---- Forme ----

    @Test
    void formeRondeCoeurPleinBordDegrade()
    {
        final int cx = 1000, cz = -340, d = 21;
        final double r = d / 2.0;
        boolean degrade = false;
        for (int z = cz - 14; z <= cz + 14; z++)
        {
            for (int x = cx - 14; x <= cx + 14; x++)
            {
                final double w = Brosse.poids(cx, cz, x, z, d);
                final double dist = Math.hypot(x - cx, z - cz);
                assertTrue(w >= 0 && w <= 1, "poids dans [0, 1]");
                if (dist > r * 1.12 || Math.abs(x - cx) > 10 || Math.abs(z - cz) > 10)
                {
                    assertEquals(0, w, 0, "rien hors du disque élargi de 12 % ni hors du carré de 21");
                }
                if (dist < r * 0.88 && Math.abs(x - cx) <= 10 && Math.abs(z - cz) <= 10)
                {
                    assertTrue(w > 0, "tout le disque réduit de 12 % est dans le masque");
                }
                if (dist <= r * 0.88 * 2 / 3)
                {
                    assertEquals(1, w, 0, "cœur plein");
                }
                degrade |= w > 0.05 && w < 0.95;
            }
        }
        assertTrue(degrade, "le bord est dégradé");
        assertEquals(1, Brosse.poids(cx, cz, cx, cz, d), 0);
    }

    @Test
    void bordIrregulierEtAncreAuMonde()
    {
        // Irrégulier : sur l'anneau du bord, des colonnes à la même distance du centre sont tantôt dedans, tantôt dehors.
        final int d = 21;
        final Map<Integer, Boolean> parDistance = new HashMap<>();
        boolean irregulier = false;
        final Set<Long> formeA = new HashSet<>(), formeB = new HashSet<>();
        for (int dz = -10; dz <= 10; dz++)
        {
            for (int dx = -10; dx <= 10; dx++)
            {
                final boolean a = Brosse.poids(0, 0, dx, dz, d) > 0;
                final Boolean vu = parDistance.put(dx * dx + dz * dz, a);
                irregulier |= vu != null && vu != a;
                if (a)
                {
                    formeA.add(dx * 100L + dz);
                }
                if (Brosse.poids(517, 233, 517 + dx, 233 + dz, d) > 0)
                {
                    formeB.add(dx * 100L + dz);
                }
                // Stable : même appel, même valeur.
                assertEquals(Brosse.poids(0, 0, dx, dz, d), Brosse.poids(0, 0, dx, dz, d), 0);
            }
        }
        assertTrue(irregulier, "le bord n'est pas un cercle parfait");
        assertNotEquals(formeA, formeB, "le bord dépend de l'endroit du monde, pas du pinceau");
        // Ancré : le bruit d'une colonne ne dépend que d'elle. Quand le pinceau glisse d'une colonne, une colonne loin
        // du bord (dans le disque réduit des deux centres) reste dedans.
        for (int x = -6; x <= 6; x++)
        {
            assertTrue(Brosse.poids(0, 0, x, 0, d) > 0 && Brosse.poids(1, 0, x, 0, d) > 0);
        }
    }

    @Test
    void taillesDeTroisAVingtEtUn()
    {
        int avant = 0;
        for (int d = 3; d <= 21; d += 2)
        {
            assertEquals(d, Brosse.diametre(d));
            final int n = masque(40, 40, d);
            assertTrue(n > avant, "le masque grandit avec la taille (" + d + ")");
            avant = n;
            final double disque = Math.PI * d * d / 4.0;
            assertTrue(n >= disque * 0.7 && n <= d * d, "taille " + d + " : " + n + " colonnes pour un disque de " + disque);
            assertEquals(0, Brosse.poids(40, 40, 40 + d / 2 + 1, 40, d), 0, "rien hors du carré de côté " + d);
            assertEquals(1, Brosse.poids(40, 40, 40, 40, d), 0);
        }
        assertEquals(3, Brosse.diametre(1));
        assertEquals(5, Brosse.diametre(4));
        assertEquals(21, Brosse.diametre(40));
        // Diamètre 3 : pas de bruit, la croix du centre pèse 1 partout dans le monde.
        for (final int[] c : new int[][]{{0, 0}, {913, -77}, {-4000, 4001}})
        {
            assertEquals(9, masque(c[0], c[1], 3));
            assertEquals(1, Brosse.poids(c[0], c[1], c[0] + 1, c[1], 3), 1e-9);
            assertTrue(Brosse.poids(c[0], c[1], c[0] + 1, c[1] + 1, 3) < 0.2);
        }
    }

    // ---- Élever / Creuser ----

    @Test
    void unBlocAuPremierClic()
    {
        for (final int d : new int[]{3, 9, 21})
        {
            for (final int sens : new int[]{1, -1})
            {
                final Monde m = new Monde((x, z) -> 64);
                final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, sens, Brosse.LIMITE, SOL);
                final Brosse.Passe p = g.passe(m.uneFois(), 48, 48, d);
                assertFalse(p.cibles().isEmpty());
                for (final Sol.Cible c : p.cibles())
                {
                    assertEquals(64 + sens, c.cible(), "un clic bref déplace un bloc, jamais deux");
                    assertEquals(1, Brosse.poids(48, 48, c.x(), c.z(), d), 1e-9, "seul le cœur bouge au premier clic");
                }
                m.ecrire(p.cibles());
                assertEquals(64 + sens, m.sol(48, 48), "le centre a bougé d'un bloc");
                assertTrue(p.bloquees().isEmpty() && p.interdites().isEmpty());
            }
        }
    }

    @Test
    void tenirContinueDoucement()
    {
        final Monde m = new Monde((x, z) -> 64);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1, Brosse.LIMITE, SOL);
        m.ecrire(g.passe(m.uneFois(), 48, 48, 9).cibles());
        for (int k = 0; k < 3; k++)
        {
            m.ecrire(g.passe(m.uneFois(), 48, 48, 9).cibles());
            assertEquals(65, m.sol(48, 48), "trois passes tenues ne font pas encore un bloc");
        }
        m.ecrire(g.passe(m.uneFois(), 48, 48, 9).cibles());
        assertEquals(66, m.sol(48, 48), "la quatrième passe tenue fait le bloc suivant");
    }

    @Test
    void pinceauTroisTenuAtteintLaLimite()
    {
        for (final int sens : new int[]{1, -1})
        {
            final Monde m = new Monde((x, z) -> 64);
            final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, sens, Brosse.LIMITE, SOL);
            Brosse.Passe derniere = null;
            for (int k = 0; k < 120; k++)
            {
                derniere = g.passe(m.uneFois(), 48, 48, 3);
                m.ecrire(derniere.cibles());
                sansMarche(m, 0);
            }
            assertEquals(64 + sens * 12, m.sol(48, 48), "le plus petit pinceau tenu atteint la limite");
            for (int z = 0; z < L; z++)
            {
                for (int x = 0; x < L; x++)
                {
                    assertTrue(Math.abs(m.sol(x, z) - 64) <= 12, "jamais au-delà de ±12");
                }
            }
            // À la limite, plus rien ne bouge, et la passe le dit.
            for (int k = 0; k < 8; k++)
            {
                derniere = g.passe(m.uneFois(), 48, 48, 3);
                assertTrue(derniere.cibles().isEmpty());
            }
            boolean dite = false;
            for (int k = 0; k < 8 && !dite; k++)
            {
                dite = g.passe(m.uneFois(), 48, 48, 3).bloquee();
            }
            assertTrue(dite, "la passe arrêtée par la limite est rendue bloquée");
            // Une colline, pas une tour : son pied est large.
            assertNotEquals(64, m.sol(48 + 8, 48));
        }
    }

    @Test
    void limiteAutourDeLOrigineFournie()
    {
        // Le sol a déjà été monté de 9 : il ne reste que 3 blocs vers le haut.
        final Monde m = new Monde((x, z) -> 64);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1, 12, (x, z, sol) -> sol - 9);
        for (int k = 0; k < 80; k++)
        {
            m.ecrire(g.passe(m.uneFois(), 48, 48, 5).cibles());
        }
        assertEquals(67, m.sol(48, 48));
    }

    // ---- Aplanir ----

    @Test
    void aplanirALaHauteurDuDebut()
    {
        final Monde m = new Monde((x, z) -> 64 + (x * 7 + z * 13) % 4);
        final int h = m.sol(40, 40);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.APLANIR, 1, Brosse.LIMITE, SOL);
        assertEquals(Brosse.SANS_VISEE, g.visee());
        for (int k = 0; k < 12; k++)
        {
            m.ecrire(g.passe(m.uneFois(), 40, 40, 11).cibles());
            assertEquals(h, g.visee(), "la hauteur visée est celle du premier clic");
        }
        for (int z = 30; z <= 50; z++)
        {
            for (int x = 30; x <= 50; x++)
            {
                if (Brosse.poids(40, 40, x, z, 11) == 1)
                {
                    assertEquals(h, m.sol(x, z), "le cœur est à la hauteur du début");
                }
            }
        }
        assertTrue(g.passe(m.uneFois(), 40, 40, 11).cibles().isEmpty(), "repasser au même endroit ne change rien");
        // En glissant, la hauteur visée ne change pas, même si le sol sous le curseur est autre.
        for (int k = 1; k <= 20; k++)
        {
            for (int n = 0; n < 4; n++)
            {
                m.ecrire(g.passe(m.uneFois(), 40 + k, 40, 11).cibles());
            }
        }
        assertEquals(h, g.visee());
        for (int x = 40; x <= 60; x++)
        {
            assertEquals(h, m.sol(x, 40), "la bande peinte est plate");
        }
    }

    @Test
    void aplanirDeuxBlocsParPasseEtTalusAutour()
    {
        // Une butte de 6 : le cœur descend de 2 par passe, et le bord se raccorde sans marche.
        final Monde m = new Monde((x, z) -> Math.hypot(x - 48, z - 40) < 9 ? 70 : 64);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.APLANIR, 1, Brosse.LIMITE, SOL);
        // Clic au pied de la butte (64), puis on glisse dessus.
        m.ecrire(g.passe(m.uneFois(), 48, 60, 9).cibles());
        assertEquals(64, g.visee());
        final Brosse.Passe p = g.passe(m.uneFois(), 48, 40, 9);
        for (final Sol.Cible c : p.cibles())
        {
            assertTrue(c.sol() - c.cible() >= 1 && c.sol() - c.cible() <= 2, "2 blocs par passe au plus dans le masque");
        }
        m.ecrire(p.cibles());
        assertEquals(68, m.sol(48, 40));
        for (int k = 0; k < 10; k++)
        {
            m.ecrire(g.passe(m.uneFois(), 48, 40, 9).cibles());
        }
        assertEquals(64, m.sol(48, 40));
    }

    @Test
    void aplanirComblesLeCreuxDUnBlocEffleureParLeBord()
    {
        // Partie j2 : sur une place déjà à la hauteur visée, une colonne d'un bloc plus bas que ses voisines, que seul le
        // bord dégradé du pinceau touche (poids sous 0,5), restait un creux carré de terre au milieu de l'herbe.
        int px = -1;
        int pz = -1;
        for (int z = 34; z <= 46 && px < 0; z++)
        {
            for (int x = 34; x <= 46 && px < 0; x++)
            {
                final double w = Brosse.poids(40, 40, x, z, 11);
                if (w > 0 && w < 0.5)
                {
                    px = x;
                    pz = z;
                }
            }
        }
        assertTrue(px > 0, "une colonne du bord pèse moins d'un demi");
        final int cx = px;
        final int cz = pz;
        final Monde m = new Monde((x, z) -> x == cx && z == cz ? 63 : 64);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.APLANIR, 1, Brosse.LIMITE, SOL);
        for (int k = 0; k < 4; k++)
        {
            m.ecrire(g.passe(m.uneFois(), 40, 40, 11).cibles());
        }
        assertEquals(64, g.visee());
        assertEquals(64, m.sol(cx, cz), "le creux entouré de la place est comblé");
    }

    // ---- Lisser ----

    @Test
    void lissageConvergeSansOsciller()
    {
        final Random r = new Random(7);
        final Monde m = new Monde((x, z) -> 64 + r.nextInt(4));
        final int avant = rugosite(m, 48, 48, 4);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.LISSER, 1, Brosse.LIMITE, SOL);
        int vides = 0, passes = 0;
        while (vides < 40 && passes < 600)
        {
            final Brosse.Passe p = g.passe(m.uneFois(), 48, 48, 13);
            for (final Sol.Cible c : p.cibles())
            {
                assertEquals(1, Math.abs(c.cible() - c.sol()), "un bloc par passe au plus");
            }
            m.ecrire(p.cibles());
            vides = p.cibles().isEmpty() ? vides + 1 : 0;
            passes++;
        }
        assertTrue(passes < 600, "le lissage s'arrête de lui-même (" + passes + " passes)");
        assertTrue(rugosite(m, 48, 48, 4) * 2 < avant, "le terrain est plus lisse : " + rugosite(m, 48, 48, 4) + " contre " + avant);
        // Un nouveau geste au même endroit ne trouve plus rien à faire dans le cœur.
        final Brosse.Geste g2 = new Brosse.Geste(Brosse.Mode.LISSER, 1, Brosse.LIMITE, SOL);
        final Brosse.Lecture relue = new Monde((x, z) -> m.sol(x, z)).uneFois();
        for (final Sol.Cible c : g2.passe(relue, 48, 48, 13).cibles())
        {
            assertTrue(Brosse.poids(48, 48, c.x(), c.z(), 13) < 1, "stable au deuxième passage");
        }
    }

    @Test
    void lisserLaisseUnePenteReguliere()
    {
        final Monde m = new Monde((x, z) -> 64 + x / 2);
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.LISSER, 1, Brosse.LIMITE, SOL);
        for (int k = 0; k < 20; k++)
        {
            assertTrue(g.passe(m.uneFois(), 48, 48, 11).cibles().isEmpty(), "une pente douce ne bouge pas");
        }
    }

    private static int rugosite(final Monde m, final int cx, final int cz, final int rayon)
    {
        int n = 0;
        for (int z = cz - rayon; z <= cz + rayon; z++)
        {
            for (int x = cx - rayon; x <= cx + rayon; x++)
            {
                n += Math.abs(m.sol(x, z) - m.sol(x + 1, z)) + Math.abs(m.sol(x, z) - m.sol(x, z + 1));
            }
        }
        return n;
    }

    // ---- Colonnes laissées ----

    @Test
    void colonnesInterditesLaissees()
    {
        final Monde m = new Monde((x, z) -> 64);
        m.drapeaux[47 + L * 48] = Sol.BATI;
        m.drapeaux[49 + L * 48] = Sol.INTOUCHABLE;
        m.drapeaux[48 + L * 47] = Sol.EAU;
        m.lit[48 + L * 47] = 60;
        m.drapeaux[48 + L * 49] = Sol.LAVE;
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1, Brosse.LIMITE, SOL);
        Brosse.Passe p = g.passe(m.uneFois(), 48, 48, 3);
        assertEquals(4, p.interdites().size(), "bâtie, intouchable, eau profonde, lave");
        for (int k = 0; k < 60; k++)
        {
            m.ecrire(p.cibles());
            p = g.passe(m.uneFois(), 48, 48, 3);
            for (final Sol.Cible c : p.cibles())
            {
                assertEquals(0, m.drapeaux[c.x() + L * c.z()] & ~Sol.ARBRE, "une colonne interdite n'est jamais rendue");
            }
        }
        // Contre une colonne bâtie le centre ne peut pas faire de marche : il s'arrête à un bloc.
        assertEquals(65, m.sol(48, 48));
        assertEquals(64, m.sol(47, 48));
    }

    @Test
    void pinceauDansLaCourDUnBatimentDitQuIlNePeutRien()
    {
        // La cour de l'hôtel de ville = son emprise au niveau max (36..60), élargie d'un bloc par la règle commune.
        final SondeSol.Intouchable regle = RegleSol.intouchable(null,
          List.of(new net.minecraft.world.level.levelgen.structure.BoundingBox(36, 60, 36, 60, 80, 60)));
        assertTrue(regle.test(35, 48) && regle.test(61, 61), "la boîte élargie d'un bloc");
        assertFalse(regle.test(34, 48) || regle.test(62, 48), "pas au-delà");
        for (final Brosse.Mode mode : Brosse.Mode.values())
        {
            final Monde m = new Monde((x, z) -> 64);
            for (int z = 0; z < L; z++)
            {
                for (int x = 0; x < L; x++)
                {
                    if (regle.test(x, z))
                    {
                        m.drapeaux[x + L * z] = Sol.INTOUCHABLE;
                    }
                }
            }
            final Brosse.Geste g = new Brosse.Geste(mode, 1, Brosse.LIMITE, SOL);
            final Brosse.Apercu a = g.apercu(m::en, 48, 48, 7);
            assertTrue(a.masque().stream().allMatch(k -> k.etat() == Brosse.Etat.INTERDITE), mode + " : l'aperçu montre tout interdit");
            final Brosse.Passe p = g.passe(m.uneFois(), 48, 48, 7);
            assertTrue(p.cibles().isEmpty(), mode + " : rien ne change");
            assertTrue(p.bloquee(), mode + " : la passe est rendue bloquée (contour rouge)");
            // Au bord de la cour, une partie du pinceau agit : pas bloquée.
            final Brosse.Geste bord = new Brosse.Geste(Brosse.Mode.ELEVER, 1, Brosse.LIMITE, SOL);
            final Brosse.Passe q = bord.passe(m::en, 33, 48, 7);
            assertFalse(q.cibles().isEmpty() || q.bloquee(), mode + " : au bord de la cour la brosse agit");
        }
    }

    @Test
    void bergeDeLacProfondDeLaveEtBordInconnuSansMarche()
    {
        // Une berge à 64 contre un lac profond (surface 63, fond 56), une mare de lave à 64, et le bord de la carte.
        final Monde m = new Monde((x, z) -> 64);
        for (int z = 0; z < L; z++)
        {
            for (int x = 50; x < L; x++)
            {
                m.drapeaux[x + L * z] = Sol.EAU;
                m.sol[x + L * z] = 63;
                m.lit[x + L * z] = 56;
            }
        }
        for (int z = 30; z <= 34; z++)
        {
            for (int x = 40; x <= 44; x++)
            {
                m.drapeaux[x + L * z] = Sol.LAVE;
            }
        }
        final int[] debut = m.sol.clone();
        for (final int[] centre : new int[][]{{49, 48}, {45, 32}, {1, 48}})
        {
            final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1, Brosse.LIMITE, SOL);
            final Brosse.Lecture lecture = m.carte()::en;
            for (int k = 0; k < 120; k++)
            {
                final Brosse.Passe p = g.passe(lecture, centre[0], centre[1], 5);
                for (final Sol.Cible c : p.cibles())
                {
                    assertEquals(0, m.drapeaux[c.x() + L * c.z()] & (Sol.EAU | Sol.LAVE), "eau profonde ou lave rendue");
                }
                m.ecrire(p.cibles());
                sansMarche(m, 0);
            }
        }
        assertEquals(64, m.sol(49, 48), "la berge reste à un bloc de l'eau");
        assertEquals(65, m.sol(45, 32), "contre la lave (à 64), un bloc au plus");
        assertEquals(64, m.sol(0, 48), "rien ne bouge à côté d'une colonne inconnue");
        assertTrue(m.sol(46, 48) > 64, "le pinceau monte quand même en s'éloignant de l'eau");
        for (int i = 0; i < L * L; i++)
        {
            if ((m.drapeaux[i] & (Sol.EAU | Sol.LAVE)) != 0)
            {
                assertEquals(debut[i], m.sol[i], "eau profonde et lave intactes");
            }
        }
    }

    @Test
    void eauPeuProfondeCombleeJamaisCreusee()
    {
        final Monde m = new Monde((x, z) -> 64);
        for (int z = 46; z <= 50; z++)
        {
            for (int x = 46; x <= 50; x++)
            {
                m.drapeaux[x + L * z] = Sol.EAU;
                m.sol[x + L * z] = 63;
                m.lit[x + L * z] = 61;
            }
        }
        final Brosse.Geste creuse = new Brosse.Geste(Brosse.Mode.ELEVER, -1, Brosse.LIMITE, SOL);
        for (int k = 0; k < 20; k++)
        {
            final Brosse.Passe p = creuse.passe(m.uneFois(), 48, 48, 3);
            assertTrue(p.cibles().isEmpty(), "on ne creuse pas dans l'eau");
        }
        // Creuser la berge : jamais sous la surface de l'eau voisine.
        final Monde m2 = new Monde((x, z) -> 66);
        m2.drapeaux[50 + L * 48] = Sol.EAU;
        m2.sol[50 + L * 48] = 65;
        m2.lit[50 + L * 48] = 64;
        final Brosse.Geste berge = new Brosse.Geste(Brosse.Mode.ELEVER, -1, Brosse.LIMITE, SOL);
        for (int k = 0; k < 60; k++)
        {
            m2.ecrire(berge.passe(m2.uneFois(), 48, 48, 3).cibles());
        }
        assertEquals(65, m2.sol(49, 48), "la berge reste au niveau de l'eau");
        // Élever comble l'eau peu profonde.
        final Brosse.Geste eleve = new Brosse.Geste(Brosse.Mode.ELEVER, 1, Brosse.LIMITE, SOL);
        final Brosse.Passe p = eleve.passe(m.carte()::en, 48, 48, 3);
        boolean comblee = false;
        for (final Sol.Cible c : p.cibles())
        {
            comblee |= c.x() == 48 && c.z() == 48 && c.sol() == 63 && c.cible() == 64;
        }
        assertTrue(comblee);
    }

    @Test
    void arbreAbattuUneSeuleFois()
    {
        final Monde m = new Monde((x, z) -> 64);
        m.drapeaux[48 + L * 48] = Sol.ARBRE;
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1, Brosse.LIMITE, SOL);
        int abattages = 0;
        for (int k = 0; k < 12; k++)
        {
            for (final Sol.Cible c : g.passe(m.carte()::en, 48, 48, 3).cibles())
            {
                abattages += c.abattage() ? 1 : 0;
            }
        }
        assertEquals(1, abattages);
    }

    // ---- Aperçu ----

    @Test
    void apercuMontreMasqueEtFrangeSansToucherAuGeste()
    {
        final Monde m = new Monde((x, z) -> 64 + (x > 50 ? 3 : 0));
        final Sol.Carte carte = m.carte();
        final Brosse.Apercu a = Brosse.apercu(carte, Brosse.Mode.ELEVER, 1, 48, 48, 9, Brosse.LIMITE, SOL);
        assertEquals(masque(48, 48, 9), a.masque().size(), "toutes les colonnes du masque");
        assertEquals(Brosse.SANS_VISEE, a.visee());
        // L'aperçu d'un geste neuf = sa première passe.
        final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, 1, Brosse.LIMITE, SOL);
        final Brosse.Apercu avant = g.apercu(carte::en, 48, 48, 9);
        assertEquals(0, g.passes(), "l'aperçu ne joue pas de passe");
        assertEquals(0, g.colonnes(), "l'aperçu ne lit rien dans le geste");
        final Brosse.Passe p = g.passe(carte::en, 48, 48, 9);
        int changees = avant.frange().size();
        for (final Brosse.Case c : avant.masque())
        {
            changees += c.cible() != c.sol() ? 1 : 0;
            assertEquals(Brosse.Etat.LIBRE, c.etat());
        }
        assertEquals(p.cibles().size(), changees);
        // Pendant un geste tenu, le contour montre toujours un bloc qui bouge (force d'un clic) et sa frange de talus.
        for (int k = 0; k < 9; k++)
        {
            g.passe(carte::en, 48, 48, 9);
        }
        final Brosse.Apercu pendant = g.apercu(carte::en, 48, 48, 9);
        assertFalse(pendant.frange().isEmpty(), "la frange de talus fait partie du contour");
        for (final Sol.Cible c : pendant.frange())
        {
            assertEquals(Sol.Nature.TALUS, c.nature());
            assertEquals(0, Brosse.poids(48, 48, c.x(), c.z(), 9), 0, "la frange est hors du masque");
        }
        // Aplanir : la hauteur visée est rendue ; une colonne bâtie est interdite.
        final Monde b = new Monde((x, z) -> 64 + (x + z) % 2);
        b.drapeaux[47 + L * 48] = Sol.BATI;
        final Brosse.Apercu plat = Brosse.apercu(b.carte(), Brosse.Mode.APLANIR, 1, 48, 48, 5, Brosse.LIMITE, SOL);
        assertEquals(b.sol(48, 48), plat.visee());
        int interdites = 0;
        for (final Brosse.Case c : plat.masque())
        {
            interdites += c.etat() == Brosse.Etat.INTERDITE ? 1 : 0;
        }
        assertEquals(1, interdites);
    }

    // ---- Propriétés ----

    /** Aucune marche de plus de {@code max(1, tolerance)} entre deux colonnes sèches voisines du monde. */
    private static void sansMarche(final Monde m, final int tolerance)
    {
        for (int z = 0; z < L; z++)
        {
            for (int x = 0; x < L - 1; x++)
            {
                assertTrue(Math.abs(m.sol(x, z) - m.sol(x + 1, z)) <= Math.max(1, tolerance), "marche en " + x + "," + z);
                assertTrue(Math.abs(m.sol(z, x) - m.sol(z, x + 1)) <= Math.max(1, tolerance), "marche en " + z + "," + x);
            }
        }
    }

    // ---- Versants raides : le pinceau agit, il ne reste pas bloqué par son propre talus ----

    private static int[] grain(final int valeurs)
    {
        final Random r = new Random(5);
        final int[] g = new int[L * L];
        for (int i = 0; i < L * L; i++)
        {
            g[i] = r.nextInt(valeurs);
        }
        return g;
    }

    private static Map<String, IntBinaryOperator> versants()
    {
        final int[] b2 = grain(2), b3 = grain(3);
        final Map<String, IntBinaryOperator> v = new java.util.LinkedHashMap<>();
        v.put("pente 3/4 bruitée", (x, z) -> 28 + 3 * x / 4 + b2[x + L * z]);
        v.put("versant à 45° haut de 40", (x, z) -> 64 + Math.max(0, Math.min(40, x - 28)));
        v.put("versant à 45° haut de 40, bruité", (x, z) -> 64 + Math.max(0, Math.min(40, x - 28)) + b2[x + L * z]);
        v.put("flanc de colline à 45° haute de 30", (x, z) -> 64 + (int) Math.max(0, 30 - Math.hypot(x - 48, z - 70)) + b2[x + L * z]);
        v.put("relief vallonné", (x, z) -> 64 + (int) Math.round(8 * Math.sin(x / 9.0) + 6 * Math.cos(z / 7.0)) + b3[x + L * z]);
        return v;
    }

    @Test
    void aplanirFaitSaPlaceSurUnVersantRaide()
    {
        for (final Map.Entry<String, IntBinaryOperator> versant : versants().entrySet())
        {
            for (final int d : new int[]{5, 11, 21})
            {
                final Monde m = new Monde(versant.getValue());
                final int[] debut = m.sol.clone();
                final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.APLANIR, 1, Brosse.LIMITE, SOL);
                final Brosse.Lecture lecture = m.uneFois();
                final String ou = versant.getKey() + ", pinceau " + d + " : ";
                for (int k = 0; k < 80; k++)
                {
                    final int[] avant = m.sol.clone();
                    final Brosse.Passe p = g.passe(lecture, 48, 48, d);
                    assertFalse(p.bloquee(), ou + "passe " + k + " bloquée");
                    m.ecrire(p.cibles());
                    for (final Sol.Cible c : p.cibles())
                    {
                        for (final int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                        {
                            final int i = c.x() + L * c.z(), j = c.x() + v[0] + L * (c.z() + v[1]);
                            if (m.dedans(c.x() + v[0], c.z() + v[1]))
                            {
                                assertTrue(Math.abs(m.sol[i] - m.sol[j]) <= Math.max(1, Math.abs(avant[i] - avant[j])), ou + "marche créée");
                            }
                        }
                    }
                }
                int coeur = 0;
                for (int z = 38; z <= 58; z++)
                {
                    for (int x = 38; x <= 58; x++)
                    {
                        // Le cœur du pinceau, là où la hauteur visée est dans la limite : tout doit y être arrivé.
                        if (Brosse.poids(48, 48, x, z, d) == 1 && Math.abs(debut[x + L * z] - g.visee()) <= Brosse.LIMITE)
                        {
                            coeur++;
                            assertEquals(g.visee(), m.sol(x, z), ou + "colonne " + x + "," + z + " pas à la hauteur visée");
                        }
                    }
                }
                assertTrue(coeur >= 9, ou + "le cœur du pinceau est mesuré");
            }
        }
    }

    @Test
    void eleverEtCreuserAvancentSurUnVersantRaideCommeSurLePlat()
    {
        final int[] b2 = grain(2);
        final Map<String, IntBinaryOperator> pentes = new java.util.LinkedHashMap<>();
        pentes.put("pente à 45° haute de 24", (x, z) -> 64 + Math.max(0, Math.min(24, x - 36)));
        pentes.put("pente à 45° haute de 40", (x, z) -> 64 + Math.max(0, Math.min(40, x - 28)));
        pentes.put("pente 3/4 bruitée", (x, z) -> 28 + 3 * x / 4 + b2[x + L * z]);
        for (final Map.Entry<String, IntBinaryOperator> pente : pentes.entrySet())
        {
            for (final int d : new int[]{5, 21})
            {
                for (final int sens : new int[]{1, -1})
                {
                    final Monde m = new Monde(pente.getValue());
                    final int centre = m.sol(48, 48);
                    final Brosse.Geste g = new Brosse.Geste(Brosse.Mode.ELEVER, sens, Brosse.LIMITE, SOL);
                    final Brosse.Lecture lecture = m.uneFois();
                    final String ou = pente.getKey() + ", pinceau " + d + ", sens " + sens + " : ";
                    for (int k = 0; k < 40; k++)
                    {
                        final Brosse.Passe p = g.passe(lecture, 48, 48, d);
                        assertFalse(p.bloquee(), ou + "passe " + k + " bloquée");
                        m.ecrire(p.cibles());
                    }
                    // Sur le plat, 40 passes tenues déplacent le centre de 10 blocs.
                    assertTrue(sens * (m.sol(48, 48) - centre) >= 10, ou + "centre déplacé de " + (m.sol(48, 48) - centre) + " seulement");
                }
            }
        }
    }

    private static Monde terrain(final Random r)
    {
        final double a = r.nextDouble() * 10, b = r.nextDouble() * 10;
        final double pa = 4 + r.nextDouble() * 20, pb = 4 + r.nextDouble() * 20;
        final int grain = new int[]{1, 1, 2, 3, 5}[r.nextInt(5)];
        final int falaise = r.nextInt(3) == 0 ? 3 + r.nextInt(8) : 0;
        final int ligne = 30 + r.nextInt(36);
        final Monde m = new Monde((x, z) -> 64 + (int) Math.round(a * Math.sin(x / pa) + b * Math.cos(z / pb))
          + r.nextInt(grain) + (x + z / 3 > ligne ? falaise : 0));
        // Mare (peu profonde ou non), parcelle intouchable, blocs de joueur, lave, arbres.
        if (r.nextBoolean())
        {
            final int ex = 20 + r.nextInt(56), ez = 20 + r.nextInt(56), rayon = 2 + r.nextInt(5), fond = 1 + r.nextInt(4);
            int surface = Integer.MAX_VALUE;
            for (int z = ez - rayon; z <= ez + rayon; z++)
            {
                for (int x = ex - rayon; x <= ex + rayon; x++)
                {
                    surface = Math.min(surface, m.sol(x, z));
                }
            }
            for (int z = ez - rayon; z <= ez + rayon; z++)
            {
                for (int x = ex - rayon; x <= ex + rayon; x++)
                {
                    if (Math.hypot(x - ex, z - ez) <= rayon)
                    {
                        m.sol[x + L * z] = surface;
                        m.lit[x + L * z] = surface - fond;
                        m.drapeaux[x + L * z] = Sol.EAU;
                    }
                }
            }
        }
        if (r.nextBoolean())
        {
            final int px = 10 + r.nextInt(60), pz = 10 + r.nextInt(60);
            for (int z = pz; z < pz + 8 + r.nextInt(10); z++)
            {
                for (int x = px; x < px + 8 + r.nextInt(10); x++)
                {
                    m.drapeaux[x + L * z] = Sol.INTOUCHABLE;
                }
            }
        }
        final int bati = r.nextInt(4) == 0 ? 40 : 0;
        for (int i = 0; i < L * L; i++)
        {
            final int tirage = r.nextInt(1000);
            if (tirage < bati)
            {
                m.drapeaux[i] = Sol.BATI;
            }
            else if (tirage < bati + 2)
            {
                m.drapeaux[i] = Sol.LAVE;
            }
            else if (tirage < bati + 40 && m.drapeaux[i] == 0)
            {
                m.drapeaux[i] = Sol.ARBRE;
            }
        }
        return m;
    }

    @Test
    void deuxCentsTerrainsAucuneMarcheCreeeAucuneColonneQuiRecule()
    {
        int gestesUtiles = 0;
        for (int graine = 0; graine < 200; graine++)
        {
            final Random r = new Random(20261222L * 31 + graine);
            final Monde m = terrain(r);
            final int[] origine = m.sol.clone();
            final int decalage = r.nextInt(4) == 0 ? r.nextInt(9) - 4 : 0;
            final Brosse.Mode mode = Brosse.Mode.values()[graine % 3];
            final int sens = r.nextBoolean() ? 1 : -1;
            final int d = 3 + 2 * r.nextInt(10);
            final Brosse.Geste g = new Brosse.Geste(mode, sens, Brosse.LIMITE, (x, z, sol) -> sol + decalage);
            final Brosse.Lecture lecture = m.uneFois();
            final int[] dir = new int[L * L];
            int cx = 6 + r.nextInt(L - 12), cz = 6 + r.nextInt(L - 12);
            final int passes = 12 + r.nextInt(30);
            final String ou = "graine " + graine + " (" + mode + ", pinceau " + d + ") ";
            boolean change = false;
            for (int k = 0; k < passes; k++)
            {
                if (r.nextInt(3) != 0)
                {
                    cx = Math.max(0, Math.min(L - 1, cx + r.nextInt(7) - 3));
                    cz = Math.max(0, Math.min(L - 1, cz + r.nextInt(7) - 3));
                }
                final int[] avant = m.sol.clone();
                final Brosse.Passe p = g.passe(lecture, cx, cz, d);
                final Set<Integer> vues = new HashSet<>();
                for (final Sol.Cible c : p.cibles())
                {
                    final int i = c.x() + L * c.z();
                    assertTrue(m.dedans(c.x(), c.z()) && vues.add(i), ou + "colonne rendue une fois, dans la carte");
                    assertNotEquals(c.sol(), c.cible(), ou + "une cible change quelque chose");
                    assertEquals(0, m.drapeaux[i] & (Sol.BATI | Sol.INTOUCHABLE | Sol.LAVE | Sol.INCONNU), ou + "colonne interdite rendue");
                    if ((m.drapeaux[i] & Sol.EAU) != 0)
                    {
                        assertTrue(c.cible() > c.sol() && m.sol[i] - m.lit[i] <= Brosse.EAU_MAX, ou + "eau creusée ou eau profonde comblée");
                    }
                    assertEquals((m.drapeaux[i] & Sol.ARBRE) != 0, c.abattage(), ou + "abattage");
                    final int o = origine[i] + decalage;
                    assertTrue(Math.abs(c.cible() - o) <= Brosse.LIMITE || Math.abs(c.cible() - o) < Math.abs(c.sol() - o),
                      ou + "limite dépassée en " + c.x() + "," + c.z());
                    // Aucune colonne ne recule : son sens est le même pendant tout le geste.
                    final int s = Integer.signum(c.cible() - c.sol());
                    assertTrue(mode == Brosse.Mode.LISSER || dir[i] == 0 || dir[i] == s, ou + "la colonne " + c.x() + "," + c.z() + " recule à la passe " + k);
                    dir[i] = s;
                    if (mode == Brosse.Mode.ELEVER)
                    {
                        assertEquals(sens, s, ou + "Élever / Creuser ne va que dans son sens");
                    }
                }
                m.ecrire(p.cibles());
                change |= !p.cibles().isEmpty();
                // Aucune marche créée : autour de chaque colonne changée, l'écart ne dépasse pas max(1, écart d'avant).
                for (final Sol.Cible c : p.cibles())
                {
                    for (final int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                    {
                        final int vx = c.x() + v[0], vz = c.z() + v[1];
                        if (!m.dedans(vx, vz))
                        {
                            continue;
                        }
                        // Eau et lave comptent à leur surface : une berge ne monte pas en mur au-dessus d'un lac.
                        final int i = c.x() + L * c.z(), j = vx + L * vz;
                        final int ecartAvant = Math.abs(avant[i] - avant[j]);
                        final int ecart = Math.abs(m.sol[i] - m.sol[j]);
                        assertTrue(ecart <= Math.max(1, ecartAvant), ou + "marche de " + ecart + " (avant : " + ecartAvant + ") entre "
                          + c.x() + "," + c.z() + " et " + vx + "," + vz + " à la passe " + k);
                    }
                }
            }
            gestesUtiles += change ? 1 : 0;
        }
        // La propriété ne tient pas à vide : la plupart des gestes changent vraiment le terrain.
        if (gestesUtiles < 120)
        {
            fail("seulement " + gestesUtiles + " gestes sur 200 ont changé le terrain");
        }
    }
}
