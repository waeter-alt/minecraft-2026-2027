package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.client.build.GestesVue.Appui;
import fr.kodistan.interregne.client.build.GestesVue.Etat;
import fr.kodistan.interregne.client.build.GestesVue.Geste;
import fr.kodistan.interregne.client.build.GestesVue.Ligne;
import fr.kodistan.interregne.client.build.GestesVue.NomsTouches;
import fr.kodistan.interregne.client.build.GestesVue.SuiviTouches;
import fr.kodistan.interregne.client.build.GestesVue.Vue;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Une seule table de gestes pour les quatre vues aériennes, et Ctrl+Z / Ctrl+Y lus par la lettre de la touche.
 */
class GestesVueTest
{
    private static final int CTRL = GLFW.GLFW_MOD_CONTROL;
    /** Les places Z, W et Y d'un clavier QWERTY, qui est le nom que GLFW leur donne partout. */
    private static final int PLACE_Z = GLFW.GLFW_KEY_Z;
    private static final int PLACE_W = GLFW.GLFW_KEY_W;
    private static final int PLACE_Y = GLFW.GLFW_KEY_Y;

    private static final NomsTouches QWERTY = noms(Map.of(PLACE_Z, "z", PLACE_W, "w", PLACE_Y, "y", GLFW.GLFW_KEY_R, "r"));
    private static final NomsTouches AZERTY = noms(Map.of(PLACE_Z, "w", PLACE_W, "z", PLACE_Y, "y", GLFW.GLFW_KEY_R, "r"));

    private static NomsTouches noms(final Map<Integer, String> noms)
    {
        return (keyCode, scanCode) -> noms.get(keyCode);
    }

    // --- La table ---

    @Test
    void chaqueGesteAUnEffetOuEstDeclareSansObjetDansChaqueEtat()
    {
        for (final Etat etat : Etat.values())
        {
            for (final Geste geste : Geste.values())
            {
                final List<Ligne> lignes = GestesVue.declare(etat, geste);
                assertNotNull(lignes, geste + " n'est ni expliqué ni déclaré sans objet en " + etat);
                for (final Ligne ligne : lignes)
                {
                    assertFalse(ligne.effet().isBlank(), geste + " sans effet écrit en " + etat);
                    assertEquals(geste == Geste.CAMERA, ligne.touches().isBlank(), geste + " en " + etat);
                }
            }
        }
    }

    @Test
    void lesGestesCommunsAgissentDansChaqueVue()
    {
        for (final Vue vue : Vue.values())
        {
            for (final Geste geste : List.of(Geste.CLIC_GAUCHE, Geste.CLIC_DROIT, Geste.ANNULER, Geste.RETABLIR, Geste.CATALOGUE, Geste.ECHAP))
            {
                boolean agit = false;
                for (final Etat etat : Etat.values())
                {
                    agit |= etat.vue == vue && GestesVue.agit(etat, geste);
                }
                assertTrue(agit, geste + " ne sert nulle part en " + vue);
            }
        }
    }

    @Test
    void uneToucheNeFaitQuUneChoseParEtat()
    {
        for (final Etat etat : Etat.values())
        {
            final Set<String> vues = new HashSet<>();
            for (final Ligne ligne : GestesVue.lignes(etat, 3, "ZQSD"))
            {
                for (final String touche : ligne.touches().split(", "))
                {
                    assertTrue(vues.add(touche), touche + " est dit deux fois en " + etat);
                }
            }
        }
    }

    /** Relecture des textes du 26/12 : la carte disait trois fois « Reprendre en main ». */
    @Test
    void unEffetNEstDitQuUneFoisParEtat()
    {
        for (final Etat etat : Etat.values())
        {
            final Set<String> effets = new HashSet<>();
            for (final Ligne ligne : GestesVue.lignes(etat, 3, "ZQSD"))
            {
                assertTrue(effets.add(ligne.effet()), ligne.effet() + " est dit deux fois en " + etat);
            }
        }
    }

    /** Les mots de la ligne du bas (BuildModeScreen.keysLine) sont ceux de la carte, dans toutes les vues. */
    @Test
    void unSeulMotParGesteDeCamera()
    {
        final String ligne = BuildModeScreen.keysLine("ZQSD", true).toLowerCase(java.util.Locale.ROOT);
        for (final Etat etat : Etat.values())
        {
            for (final Geste geste : List.of(Geste.CAMERA, Geste.ORBITER, Geste.ZOOM))
            {
                final Ligne dite = GestesVue.declare(etat, geste).getFirst();
                assertTrue(ligne.contains((dite.touches() + " " + dite.effet()).trim().toLowerCase(java.util.Locale.ROOT)), dite + " en " + etat);
            }
        }
    }

    @Test
    void leTerrainGardeSesTouches()
    {
        assertEquals(List.of(
          new Ligne("Clic maintenu", "Façonner"),
          new Ligne("Clic droit, Tab", "Catalogue"),
          new Ligne("Maj clic", "Lisser"),
          new Ligne("1 2", "Mode"),
          new Ligne("Ctrl molette, ↑↓", "Taille"),
          new Ligne("Ctrl Z, Ctrl Y", "Annuler, rétablir"),
          new Ligne("P", "Tracer un chemin"),
          new Ligne("H", "Replier la carte"),
          new Ligne("ZQSD", "Bouger"),
          new Ligne("Clic molette", "Pivoter"),
          new Ligne("Molette", "Zoomer"),
          new Ligne("Échap", "Quitter")), GestesVue.lignes(Etat.APLANIR, 0, "ZQSD"));
        assertFalse(GestesVue.agit(Etat.LISSER, Geste.MAJ_CLIC));
    }

    @Test
    void lesTouchesPropresAuTerrainNeSontPasAilleurs()
    {
        for (final Etat etat : Etat.values())
        {
            if (etat.vue != Vue.TERRAIN)
            {
                assertFalse(GestesVue.agit(etat, Geste.CHEMIN), "P en " + etat);
                assertFalse(GestesVue.agit(etat, Geste.REPLIER), "H en " + etat);
            }
        }
    }

    @Test
    void leClicDroitEstDitCommeIlAgit()
    {
        final Ligne catalogue = new Ligne("Clic droit, Tab", "Catalogue");
        for (final Etat etat : List.of(Etat.BATIMENT_EN_MAIN, Etat.MAINS_VIDES, Etat.BATIMENT_MONTE, Etat.CHEMIN_VIDE, Etat.MURAILLE_VIDE,
          Etat.MURAILLE_EN_CHANTIER, Etat.APLANIR, Etat.LISSER))
        {
            assertEquals(List.of(catalogue), GestesVue.declare(etat, Geste.CLIC_DROIT), "" + etat);
        }
        for (final Etat etat : List.of(Etat.BATIMENT_POSE, Etat.PREMIER_SEGMENT, Etat.SEGMENT_OUVERT, Etat.SEGMENTS_POSES, Etat.TRACE, Etat.PORTES,
          Etat.MURAILLE_PRETE))
        {
            assertTrue(GestesVue.agit(etat, Geste.CLIC_DROIT) && !GestesVue.declare(etat, Geste.CLIC_DROIT).contains(catalogue), "" + etat);
        }
        assertFalse(GestesVue.agit(Etat.CAMP_EN_MAIN, Geste.CLIC_DROIT), "le camp et le navire n'ont pas de catalogue");
    }

    @Test
    void lePremierSegmentNAnnoncePasValider()
    {
        assertFalse(touches(Etat.PREMIER_SEGMENT, 0).contains(GestesVue.ENTREE));
        assertTrue(touches(Etat.SEGMENT_OUVERT, 0).contains(GestesVue.ENTREE));
    }

    @Test
    void uneTourChoisieSurUnTraceFiniGardeLesEtapesEtBatir()
    {
        assertTrue(touches(Etat.TOUR_CHOISIE_RETOUCHE, 0).containsAll(List.of("1 2 3", GestesVue.ENTREE)));
        assertFalse(GestesVue.agit(Etat.TOUR_CHOISIE, Geste.CHIFFRES), "le tracé n'est pas fini : pas d'étape à rejoindre");
        assertFalse(GestesVue.agit(Etat.TOUR_CHOISIE, Geste.VALIDER));
    }

    @Test
    void echapNEffacePasUneMurailleDebout()
    {
        for (final Etat etat : List.of(Etat.TRACE_BATIE, Etat.RETOUCHE_BATIE))
        {
            assertEquals(List.of(new Ligne("Échap", "Quitter")), GestesVue.declare(etat, Geste.ECHAP));
        }
        for (final Etat etat : List.of(Etat.TRACE, Etat.RETOUCHE))
        {
            assertEquals(List.of(new Ligne("Échap", "Tout effacer")), GestesVue.declare(etat, Geste.ECHAP));
        }
    }

    @Test
    void lesChiffresNeSontMontresQueSiUneVarianteLesAttend()
    {
        assertFalse(touches(Etat.BATIMENT_EN_MAIN, 1).contains("1 2"));
        assertFalse(touches(Etat.BATIMENT_EN_MAIN, 1).contains("1 2 3"));
        assertTrue(touches(Etat.BATIMENT_EN_MAIN, 2).contains("1 2"));
        assertTrue(touches(Etat.BATIMENT_EN_MAIN, 5).contains("1 2 3"));
        assertTrue(touches(Etat.PORTES, 0).contains("1 2 3"), "les étapes de la muraille ne sont pas des variantes");
    }

    private static List<String> touches(final Etat etat, final int variantes)
    {
        return GestesVue.lignes(etat, variantes, "ZQSD").stream().map(Ligne::touches).toList();
    }

    // --- Ctrl+Z et Ctrl+Y ---

    @Test
    void annulerEtRetablirParLaLettreEnQwertyEtEnAzerty()
    {
        assertEquals(Appui.ANNULER, new SuiviTouches(QWERTY).appui(PLACE_Z, 0, CTRL));
        assertEquals(Appui.RETABLIR, new SuiviTouches(QWERTY).appui(PLACE_Y, 0, CTRL));
        assertEquals(Appui.ANNULER, new SuiviTouches(AZERTY).appui(PLACE_W, 0, CTRL));
        assertEquals(Appui.RETABLIR, new SuiviTouches(AZERTY).appui(PLACE_Y, 0, CTRL));
        assertEquals(Appui.RETABLIR, new SuiviTouches(AZERTY).appui(PLACE_W, 0, CTRL | GLFW.GLFW_MOD_SHIFT));
    }

    @Test
    void ctrlWNAnnulePas()
    {
        final SuiviTouches qwerty = new SuiviTouches(QWERTY);
        assertEquals(Appui.AUTRE, qwerty.appui(PLACE_W, 0, CTRL));
        assertFalse(qwerty.consommee(PLACE_W), "la caméra garde sa touche");
        assertEquals(Appui.AUTRE, new SuiviTouches(AZERTY).appui(PLACE_Z, 0, CTRL));
    }

    @Test
    void sansNomDeToucheLaPlaceQwertySert()
    {
        assertEquals(Appui.ANNULER, new SuiviTouches(noms(Map.of())).appui(PLACE_Z, 0, CTRL));
        assertEquals(Appui.AUTRE, new SuiviTouches(noms(Map.of())).appui(PLACE_W, 0, CTRL));
    }

    @Test
    void ctrlPuisZAnnuleSansBougerLaVue()
    {
        final SuiviTouches suivi = new SuiviTouches(AZERTY);
        assertEquals(Appui.AUTRE, suivi.appui(GLFW.GLFW_KEY_LEFT_CONTROL, 0, CTRL));
        assertEquals(Appui.ANNULER, suivi.appui(PLACE_W, 0, CTRL));
        assertTrue(suivi.consommee(PLACE_W));
        suivi.relacher(GLFW.GLFW_KEY_LEFT_CONTROL);
        assertTrue(suivi.consommee(PLACE_W), "Ctrl relâché en premier : Z encore tenu ne fait pas avancer");
        suivi.relacher(PLACE_W);
        assertFalse(suivi.consommee(PLACE_W));
        assertEquals(Appui.AUTRE, suivi.appui(PLACE_W, 0, 0), "Z seul avance de nouveau");
        assertFalse(suivi.consommee(PLACE_W));
    }

    @Test
    void zPuisCtrlNAnnuleRien()
    {
        final SuiviTouches suivi = new SuiviTouches(AZERTY);
        assertEquals(Appui.AUTRE, suivi.appui(PLACE_W, 0, 0));
        assertEquals(Appui.AUTRE, suivi.appui(GLFW.GLFW_KEY_LEFT_CONTROL, 0, CTRL));
        assertEquals(Appui.TENUE, suivi.appui(PLACE_W, 0, CTRL), "la répétition de Z sous Ctrl n'annule pas");
        assertFalse(suivi.consommee(PLACE_W), "la caméra avance vite, comme avant");
    }

    @Test
    void zTenuALOuvertureNAnnuleRien()
    {
        final SuiviTouches suivi = new SuiviTouches(AZERTY);
        suivi.amorcer(touche -> touche == PLACE_W);
        assertEquals(Appui.TENUE, suivi.appui(PLACE_W, 0, CTRL));
        assertFalse(suivi.consommee(PLACE_W));
    }

    @Test
    void uneSeuleActionParAppui()
    {
        final SuiviTouches suivi = new SuiviTouches(AZERTY);
        assertEquals(Appui.ANNULER, suivi.appui(PLACE_W, 0, CTRL));
        for (int i = 0; i < 40; i++)
        {
            suivi.purger(touche -> touche == PLACE_W);
            assertEquals(Appui.TENUE, suivi.appui(PLACE_W, 0, CTRL));
        }
        suivi.relacher(PLACE_W);
        assertEquals(Appui.ANNULER, suivi.appui(PLACE_W, 0, CTRL), "un second appui annule encore");
    }

    @Test
    void lesAutresTouchesGardentLeurRepetition()
    {
        final SuiviTouches suivi = new SuiviTouches(AZERTY);
        for (int i = 0; i < 3; i++)
        {
            assertEquals(Appui.AUTRE, suivi.appui(GLFW.GLFW_KEY_R, 0, 0));
            assertEquals(Appui.AUTRE, suivi.appui(GLFW.GLFW_KEY_UP, 0, CTRL));
        }
    }

    @Test
    void unRelachementPerduNeBloqueRien()
    {
        final SuiviTouches suivi = new SuiviTouches(AZERTY);
        assertEquals(Appui.ANNULER, suivi.appui(PLACE_W, 0, CTRL));
        suivi.purger(touche -> false);
        assertFalse(suivi.consommee(PLACE_W), "« avancer » n'est pas restée morte");
        assertEquals(Appui.ANNULER, suivi.appui(PLACE_W, 0, CTRL), "et Ctrl+Z annule encore");
    }

    @Test
    void laToucheConsommeeLeResteQuandLaFenetreChangeDeTaille()
    {
        final SuiviTouches suivi = new SuiviTouches(AZERTY);
        suivi.appui(PLACE_W, 0, CTRL);
        suivi.amorcer(touche -> touche == PLACE_W);
        assertTrue(suivi.consommee(PLACE_W));
        suivi.vider();
        assertFalse(suivi.consommee(PLACE_W));
    }

    @Test
    void uneToucheInconnueEstLaisseeALaVue()
    {
        final SuiviTouches suivi = new SuiviTouches(noms(Map.of(GLFW.GLFW_KEY_UNKNOWN, "z")));
        assertEquals(Appui.AUTRE, suivi.appui(GLFW.GLFW_KEY_UNKNOWN, 0, CTRL));
        suivi.purger(touche -> {
            assertTrue(touche >= GLFW.GLFW_KEY_SPACE, "GLFW refuse cette touche");
            return true;
        });
    }

    @Test
    void entreeDitLeMotDuBoutonEtSeTaitQuandIlEstGris()
    {
        final List<Ligne> lignes = GestesVue.lignes(Etat.RETOUCHE_BATIE, 0, "ZQSD");
        assertTrue(GestesVue.valider(lignes, "Réparer").contains(new Ligne(GestesVue.ENTREE, "Réparer")));
        assertEquals(lignes.size(), GestesVue.valider(lignes, "Réparer").size());
        assertEquals(lignes.size() - 1, GestesVue.valider(lignes, null).size());
        assertFalse(GestesVue.valider(lignes, null).stream().anyMatch(ligne -> ligne.touches().equals(GestesVue.ENTREE)));
    }

    /** Chemin payé : plus rien à annuler, la ligne disparaît (joueur neuf 2, 27/12). */
    @Test
    void laLigneDAnnulationDitVrai()
    {
        final List<Ligne> lignes = GestesVue.lignes(Etat.CHEMIN_VIDE, 0, "ZQSD");
        assertEquals(lignes, GestesVue.annulation(lignes, true, true));
        assertEquals(lignes.size() - 1, GestesVue.annulation(lignes, false, false).size());
        assertTrue(GestesVue.annulation(lignes, true, false).contains(new Ligne("Ctrl Z", "Annuler")));
        assertTrue(GestesVue.annulation(lignes, false, true).contains(new Ligne("Ctrl Y", "Rétablir")));
    }
}
