package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.tutorial.conseils.Acte1;
import fr.kodistan.interregne.client.tutorial.conseils.Batiments;
import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.client.tutorial.conseils.Monde;
import fr.kodistan.interregne.client.tutorial.conseils.Premieres;
import fr.kodistan.interregne.tutorial.Parcours;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The tip is deduced from the state, never from a remembered sequence (conception tuto-refonte 3): for each state of the
 * course, the right tip on each screen, the card's words, the gesture, the Secours. Pure: no Minecraft.
 */
class ConseilsChoixTest
{
    // --- States ---

    private static final class E
    {
        final Map<String, List<Integer>> batiments = new HashMap<>();
        final Set<String> actions = new HashSet<>();
        final Set<String> ouverts = new HashSet<>();
        final Set<String> payes = new HashSet<>();
        final Set<String> vus = new HashSet<>();

        E bati(final String type, final Integer... levels)
        {
            batiments.put(type, List.of(levels));
            return this;
        }

        E ouvert(final String type)
        {
            ouverts.add(type);
            return this;
        }

        E action(final String id)
        {
            actions.add(id);
            return this;
        }

        E vu(final String id)
        {
            vus.add(id);
            return this;
        }

        Parcours.Etat etat()
        {
            return new Parcours.Etat(batiments, actions, ouverts, payes, vus, false, false);
        }

        Contexte ctx(final boolean ville)
        {
            return Contexte.de(etat(), null, ville);
        }

        Contexte ctx(final String dernier)
        {
            return Contexte.de(etat(), dernier, true);
        }
    }

    private static E neuf()
    {
        return new E();
    }

    /** Town founded, hall opened, warehouse built and opened: act 2's four objectives open. */
    private static E acte2()
    {
        return new E().bati("townhall", 1).ouvert("townhall").bati("warehouse", 1).ouvert("warehouse");
    }

    private static Contexte avec(final Contexte ctx, final String... kv)
    {
        final Map<String, String> faits = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2)
        {
            faits.put(kv[i], kv[i + 1]);
        }
        return ctx.avecFaits(faits);
    }

    private static Contexte visibles(final Contexte ctx, final String... ancres)
    {
        return ctx.avecAncres(Set.of(ancres));
    }

    // --- Act 1: gallery, catalogue, build mode, name ---

    @Test
    void galerieDabordLesImagesPuisLeBouton()
    {
        final Contexte ctx = neuf().ctx(false);
        final Conseil images = Acte1.style(avec(ctx, "premier", "oui", "image", "non"));
        assertEquals(Anchors.STYLE_CARDS, images.ancre());
        assertFalse(images.fleche(), "la grille entière, sans flèche qui semble choisir un style");
        final Conseil valider = Acte1.style(avec(ctx, "premier", "oui", "image", "oui"));
        assertEquals(Anchors.STYLE_CHOOSE, valider.ancre());
        assertNotNull(valider.texte());
        // Opened from the catalogue's STYLE button later: nothing to say
        assertNull(Acte1.style(avec(ctx, "premier", "non", "image", "oui")));
    }

    @Test
    void catalogueGuideCategorieCartePlacer()
    {
        final Contexte ctx = neuf().ctx(false);
        final Conseil c1 = Acte1.catalogue(avec(ctx, "categorie", "", "selection", "", "categorieCible", "FUNDAMENTALS"));
        assertEquals(Anchors.category("FUNDAMENTALS"), c1.ancre());
        assertEquals(Acte1.HDV_CATEGORIE, c1.texte());
        assertTrue(c1.voile());
        // The player clicked another category: the frame stays on the right one, nothing refused
        final Conseil autre = Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "", "categorieCible", "FUNDAMENTALS"));
        assertEquals(Anchors.category("FUNDAMENTALS"), autre.ancre());
        final Conseil c2 = Acte1.catalogue(avec(ctx, "categorie", "FUNDAMENTALS", "selection", "", "categorieCible", "FUNDAMENTALS"));
        assertEquals(Anchors.card("townhall"), c2.ancre());
        // Another card selected (locked): still the town hall's card
        final Conseil c2b = Acte1.catalogue(avec(ctx, "categorie", "FUNDAMENTALS", "selection", "warehouse", "categorieCible", "FUNDAMENTALS"));
        assertEquals(Anchors.card("townhall"), c2b.ancre());
        final Conseil c3 = Acte1.catalogue(avec(ctx, "categorie", "FUNDAMENTALS", "selection", "townhall", "categorieCible", "FUNDAMENTALS"));
        assertEquals(Anchors.CATALOGUE_PLACE, c3.ancre());
    }

    @Test
    void catalogueAccompagnePourEntrepotCadreSansPhrase()
    {
        final Contexte ctx = new E().bati("townhall", 1).ctx(Parcours.STOCK);
        assertEquals(Parcours.STOCK, ctx.suivi().id());
        final Conseil c = Acte1.catalogue(avec(ctx, "categorie", "", "selection", "", "categorieCible", "FUNDAMENTALS"));
        assertEquals(Anchors.category("FUNDAMENTALS"), c.ancre());
        assertNull(c.texte(), "accompagné : cadre sans phrase");
        final Conseil carte = Acte1.catalogue(avec(ctx, "categorie", "FUNDAMENTALS", "selection", "", "categorieCible", "FUNDAMENTALS"));
        assertEquals(Anchors.card("warehouse"), carte.ancre());
        assertNull(carte.texte());
        // Placer without help
        assertNull(Acte1.catalogue(avec(ctx, "categorie", "FUNDAMENTALS", "selection", "warehouse", "categorieCible", "FUNDAMENTALS")));
        // Stuck: a sentence comes back
        final Conseil secours = Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "", "categorieCible", "FUNDAMENTALS", "nomCible", "Entrepôt",
          "nomCategorie", "Fondamentaux").cale(true));
        assertEquals(Anchors.category("FUNDAMENTALS"), secours.ancre());
        assertEquals("Entrepôt : dans « Fondamentaux ».", secours.texte());
    }

    @Test
    void catalogueAutonomeRienSaufSecours()
    {
        // A type already placed once: the stars alone (a new type gets its frames, T5)
        final Contexte ctx = acte2().bati("residence", 0).vu(Premieres.CATALOGUE).ctx(Parcours.LOGER);
        assertEquals(Parcours.LOGER, ctx.suivi().id());
        assertNull(Acte1.catalogue(avec(ctx, "categorie", "", "selection", "", "categorieCible", "FUNDAMENTALS")));
        final Conseil s = Acte1.catalogue(avec(ctx, "categorie", "FUNDAMENTALS", "selection", "", "categorieCible", "FUNDAMENTALS").cale(true));
        assertEquals(Anchors.card("residence"), s.ancre());
        assertEquals(Acte1.ETOILES, s.texte());
    }

    @Test
    void secondJoueurPremiereOuvertureDuCatalogueUneFois()
    {
        // His town did everything to the warehouse; he never opened the catalogue: one bubble, once
        final Contexte ctx = finAtteinte().ctx(true);
        final Conseil c = Acte1.catalogue(avec(ctx, "categorie", "", "selection", ""));
        assertNotNull(c);
        assertEquals(Premieres.CATALOGUE, c.id());
        assertTrue(c.unique());
        final Contexte vu = finAtteinte().vu(Premieres.CATALOGUE).ctx(true);
        assertNull(Acte1.catalogue(avec(vu, "categorie", "", "selection", "")));
    }

    @Test
    void constructionGuidee()
    {
        final Contexte ctx = neuf().ctx(false);
        final Conseil poser = Acte1.construction(avec(ctx, "pose", "non", "batiment", "townhall"));
        assertNull(poser.cible());
        assertEquals(Acte1.POSER, poser.texte());
        assertNull(poser.petit(), "les touches sont sur la fiche Raccourcis");
        assertFalse(poser.compris(), "poser est une action, pas une lecture");
        final Conseil valider = Acte1.construction(avec(ctx, "pose", "oui", "batiment", "townhall"));
        assertEquals(Anchors.BUILD_DOCK, valider.ancre(), "les deux boutons dont parle la phrase");
    }

    @Test
    void maisonsSansBulle()
    {
        // The dock and the sheet say it: a bubble covered the ghost being placed (naif-3, 074)
        final Contexte ctx = acte2().bati("residence", 0, 0).vu(Premieres.CONSTRUCTION).ctx(Parcours.LOGER);
        assertNull(Acte1.construction(avec(ctx, "pose", "non", "batiment", "residence", "maisons", "2")));
    }

    @Test
    void caserneDebordeEnRouge()
    {
        final Conseil c = Acte1.construction(avec(acte2().ctx(true), "pose", "non", "batiment", "barracks", "caserneDeborde", "oui"));
        assertTrue(c.alerte());
        assertEquals(Acte1.DEBORDE, c.texte());
    }

    @Test
    void nomDeLaVille()
    {
        final Contexte ctx = neuf().ctx(false);
        assertEquals(Anchors.TOWN_NAME_FIELD, Acte1.nom(avec(ctx, "vide", "oui", "refus", "non")).ancre());
        assertEquals(Anchors.TOWN_NAME_CONFIRM, Acte1.nom(avec(ctx, "vide", "non", "refus", "non")).ancre());
        assertNull(Acte1.nom(avec(ctx, "vide", "oui", "refus", "oui")), "le refus parle de lui-même");
    }

    // --- Town hall and buildings ---

    @Test
    void hubDitLaSuiteUneFoisPuisAmeliorer()
    {
        final Contexte ctx = new E().bati("townhall", 1).ouvert("townhall").ctx(Parcours.STOCK);
        final Conseil but = Batiments.hub(visibles(avec(ctx, "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_UPGRADE, Anchors.HUB_UPGRADE_BUTTON));
        assertEquals(Batiments.ID_BUT, but.id());
        assertTrue(but.compris());
        // The hub stays open once « diriger » is done: the next thing to do, not the far goal, and nothing lit (critique B3)
        assertEquals("Ferme, puis construis un entrepôt.", but.texte());
        assertNull(but.cible());
        assertFalse(but.texte().contains("niveau 2"));
        // Not before the server knows the hub was opened, nor while only the warehouse's site is awaited
        assertNull(Batiments.hub(visibles(avec(new E().bati("townhall", 1).ctx(true), "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_UPGRADE)));
        assertNull(Batiments.hub(visibles(avec(new E().bati("townhall", 1).ouvert("townhall").bati("warehouse", 0).ctx(Parcours.STOCK),
          "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_UPGRADE)));
        // The binôme is invited in the hub itself: never « Ferme » then (its tool not drawn, no frame either)
        assertNull(Batiments.hub(avec(acte2().ctx(true), "chantier", "non", "peutAmeliorer", "non")));
        final Contexte vu = new E().bati("townhall", 1).ouvert("townhall").vu(Batiments.ID_BUT).ctx(Parcours.STOCK);
        assertNull(Batiments.hub(visibles(avec(vu, "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_UPGRADE, Anchors.HUB_UPGRADE_BUTTON)));
        // The crates are there (8.7): frame on Améliorer, without sentence
        final Conseil ameliorer = Batiments.hub(visibles(avec(vu, "chantier", "non", "peutAmeliorer", "oui"), Anchors.HUB_UPGRADE, Anchors.HUB_UPGRADE_BUTTON));
        assertEquals(Anchors.HUB_UPGRADE_BUTTON, ameliorer.ancre());
        assertNull(ameliorer.texte());
    }

    @Test
    void entrepotJamaisDeLoin()
    {
        final Contexte ctx = new E().bati("townhall", 1).ouvert("townhall").bati("warehouse", 1).ctx(Parcours.STOCK);
        final Conseil pres = Batiments.hutte(visibles(avec(ctx, "hutte", "warehouse", "loin", "non"), Anchors.WAREHOUSE_LIST));
        assertEquals(Batiments.ENTREPOT, pres.texte());
        assertEquals(Batiments.RECHERCHE, pres.petit());
        assertTrue(pres.unique());
        assertNull(Batiments.hutte(visibles(avec(ctx, "hutte", "warehouse", "loin", "oui"), Anchors.WAREHOUSE_LIST)));
    }

    /** Opened, the warehouse stays open: once its own bubble is read, the next thing to do, once. */
    @Test
    void entrepotOuvertDitLaSuite()
    {
        final E ouvert = acte2().action(Parcours.INVITATION).vu(Batiments.ID_ENTREPOT);
        final Conseil suite = Batiments.hutte(visibles(avec(ouvert.ctx(true), "hutte", "warehouse", "loin", "non"), Anchors.WAREHOUSE_LIST));
        assertEquals(Batiments.ID_ENTREPOT_SUITE, suite.id());
        assertEquals("Ensuite : construis 5 habitations.", suite.texte());
        assertTrue(suite.compris());
        assertNull(suite.cible());
        // Its own bubble first
        assertEquals(Batiments.ENTREPOT,
          Batiments.hutte(visibles(avec(acte2().ctx(true), "hutte", "warehouse", "loin", "non"), Anchors.WAREHOUSE_LIST)).texte());
        // Opened from afar its own bubble is skipped, not the next step
        assertEquals("Ensuite : invite ton binôme.", Batiments.hutte(avec(acte2().ctx(true), "hutte", "warehouse", "loin", "oui")).texte());
        assertNull(Batiments.hutte(avec(ouvert.vu(Batiments.ID_ENTREPOT_SUITE).ctx(true), "hutte", "warehouse", "loin", "non")));
        // After level 2 the warehouse is left alone
        assertNull(Batiments.hutte(avec(niveau2().vu(Batiments.ID_ENTREPOT).ctx(true), "hutte", "warehouse", "loin", "non")));
    }

    @Test
    void laSuiteAttendUnChantierEtPasseALaPoseSuivante()
    {
        // The bank's site rises: the mine can be placed meanwhile; both placed, picking the gold waits for them
        final Contexte banque = acte2().action(Parcours.INVITATION).bati("banque_regionale", 0).ctx(Parcours.OR);
        assertEquals("Ensuite : construis la mine.", Batiments.hutte(avec(banque.avecFaits(Map.of()), "hutte", "warehouse", "loin", "oui")).texte());
        final Contexte lesDeux = acte2().action(Parcours.INVITATION).bati("banque_regionale", 0).bati("mine_couronnes", 0).ctx(Parcours.OR);
        assertNull(Batiments.hutte(avec(lesDeux, "hutte", "warehouse", "loin", "oui")));
    }

    @Test
    void mineBanqueDabordPuisPepitesPuisEncaisser()
    {
        final Contexte sansBanque = acte2().bati("mine_couronnes", 1).ctx(Parcours.OR);
        final Conseil alerte = Batiments.hutte(visibles(avec(sansBanque, "hutte", "mine_couronnes"), Anchors.MINE_PLAY));
        assertTrue(alerte.alerte());
        assertEquals(Batiments.BANQUE_DABORD, alerte.texte());
        final Contexte pret = acte2().bati("banque_regionale", 1).bati("mine_couronnes", 1).ctx(Parcours.OR);
        assertEquals(Parcours.FILONS, pret.tache().cle());
        assertEquals(Batiments.JOUER, Batiments.hutte(visibles(avec(pret, "hutte", "mine_couronnes"), Anchors.MINE_PLAY)).texte());
        final Conseil cash = Batiments.hutte(visibles(avec(pret, "hutte", "mine_couronnes"), Anchors.MINE_CASH));
        assertEquals(Anchors.MINE_CASH, cash.ancre());
        assertNull(cash.texte());
    }

    @Test
    void recolteEtRecrutement()
    {
        final Contexte depot = acte2().bati("townhall", 2).bati("depot_regional", 1).ctx(Parcours.CAISSES);
        assertEquals(Batiments.RECOLTE, Batiments.hutte(visibles(avec(depot, "hutte", "depot_regional"), Anchors.DEPOT_HARVEST)).texte());
        final Contexte academie = acte2().bati("townhall", 2).bati("barracks", 1).bati("combatacademy", 1).ctx(Parcours.GARNISON);
        assertEquals(Batiments.SOLDAT, Batiments.hutte(visibles(avec(academie, "hutte", "combatacademy"), Anchors.GARRISON_RECRUIT)).texte());
        // In the nuggets' game (no « Ramasser » on screen): nothing over it, not even « Améliore ce bâtiment ici. »
        final Contexte mine = acte2().bati("banque_regionale", 1).bati("mine_couronnes", 1).ctx(Parcours.OR);
        assertNull(Batiments.hutte(visibles(avec(mine, "hutte", "mine_couronnes", "niveau", "1"), Anchors.HUT_LEVEL)));
        // Just recruited: no first-opening sentence repeating it
        final Contexte recrute = acte2().bati("townhall", 2).bati("barracks", 1).bati("combatacademy", 1).action(Parcours.RECRUTEMENT).ctx(true);
        assertNull(Batiments.hutte(visibles(avec(recrute, "hutte", "combatacademy"), Anchors.GARRISON_RECRUIT)));
    }

    @Test
    void premieresOuverturesUneBulleUneFois()
    {
        final Contexte ctx = acte2().bati("banque_regionale", 1).ctx(true);
        final Conseil banque = Batiments.hutte(visibles(avec(ctx, "hutte", "banque_regionale", "niveau", "1"), Anchors.BANQUE_TRESOR));
        assertEquals("premiere.banque_regionale", banque.id());
        assertTrue(banque.unique());
        final Contexte vu = acte2().bati("banque_regionale", 1).vu("premiere.banque_regionale").ctx(true);
        assertNull(Batiments.hutte(visibles(avec(vu, "hutte", "banque_regionale", "niveau", "1"), Anchors.BANQUE_TRESOR)));
        // Any other built building: « Améliore ce bâtiment ici. » on its right column, once
        final Conseil autre = Batiments.hutte(visibles(avec(ctx, "hutte", "lumberjack", "niveau", "1", "achetable", "oui"), Anchors.HUT_LEVEL));
        assertEquals(Premieres.HUTTE, autre.id());
        assertEquals(Anchors.HUT_LEVEL, autre.ancre());
        // Only when its button can be pressed now (T7)
        assertNull(Batiments.hutte(visibles(avec(ctx, "hutte", "lumberjack", "niveau", "1", "achetable", "non"), Anchors.HUT_LEVEL)));
    }

    // --- The card ---

    @Test
    void sansVillePersonneNePresseDePrendreLaBaguette()
    {
        assertNull(Monde.geste(avec(neuf().ctx(false), "baguette", "3")));
        assertNull(Monde.geste(avec(neuf().ctx(false), "baguette", "3", "caleMonde", "oui")));
        // The warehouse's step keeps its gesture
        assertEquals(Monde.PRENDRE, Monde.geste(avec(new E().bati("townhall", 1).ctx(Parcours.STOCK), "baguette", "3")).texte());
    }

    // --- tour 5, point 1: the arrow's line only with an arrow drawn ---

    @Test
    void pendantLeChantierLaCarteResteSurConstruis()
    {
        // The warehouse's site rises: nothing to open yet, so neither the next task nor the arrow (naif-5b, 016)
        final Contexte ctx = new E().bati("townhall", 1).ouvert("townhall").bati("warehouse", 0).ctx(Parcours.STOCK);
        final Carte c = Cartes.carte(avec(ctx, "peutAmeliorer", "non"), t -> new Cartes.Categorie("Fondamentaux", "FUNDAMENTALS"));
        assertEquals(List.of("Construis un entrepôt"), c.detail().taches().stream().map(Carte.Ligne::texte).toList());
        assertEquals(Carte.Marque.SUIVI, c.detail().taches().get(0).marque());
        assertEquals(Cartes.CHANTIER, c.detail().ou());
        // Built: the task to open appears, with the arrow when one is drawn
        final Contexte fini = new E().bati("townhall", 1).ouvert("townhall").bati("warehouse", 1).ctx(Parcours.STOCK);
        final Carte apres = Cartes.carte(avec(fini, "peutAmeliorer", "non", "cible", "warehouse", "distanceCible", "10", "fleche", "oui"), t -> null);
        assertEquals(Carte.Marque.SUIVI, apres.detail().taches().get(1).marque());
        assertEquals(Cartes.FLECHE, apres.detail().ou());
    }

    @Test
    void pasDePhraseFlecheSansFlecheDessinee()
    {
        final Contexte ctx = new E().bati("townhall", 1).ouvert("townhall").bati("warehouse", 1).ctx(Parcours.STOCK);
        // The gesture « Ouvrir » shows, or the player stands by the wall: no arrow, the line says the click
        assertEquals(Cartes.CLIC, Cartes.carte(avec(ctx, "peutAmeliorer", "non", "cible", "warehouse", "distanceCible", "3", "fleche", "non"), t -> null).detail().ou());
        // From afar too: no « suis la flèche » while none is drawn
        assertEquals(Cartes.CLIC, Cartes.carte(avec(ctx, "peutAmeliorer", "non", "cible", "warehouse", "distanceCible", "50", "fleche", "non"), t -> null).detail().ou());
        // No target in the world at all: nothing
        assertNull(Cartes.carte(avec(ctx, "peutAmeliorer", "non"), t -> null).detail().ou());
    }

    @Test
    void uneAutrePoseIndependantePasseAuChantierSuivant()
    {
        // The henhouse rises, the restaurant is another placement: the card moves on (rule kept from naif-2, 083)
        final Contexte ctx = acte2().bati("chickenherder", 0).ctx(Parcours.NOURRIR);
        final Carte c = Cartes.carte(avec(ctx, "peutAmeliorer", "non"), t -> new Cartes.Categorie(t, t));
        assertEquals(2, c.detail().taches().size());
        assertEquals(Carte.Marque.SUIVI, c.detail().taches().get(1).marque());
        // Both rising: the card waits on the first site, without the arrow
        final Contexte deux = acte2().bati("chickenherder", 0).bati("cook", 0).ctx(Parcours.NOURRIR);
        assertEquals(Cartes.CHANTIER, Cartes.carte(avec(deux, "peutAmeliorer", "non"), t -> null).detail().ou());
    }

    @Test
    void hubOuvertSurUneAutrePageEclaireLaPage()
    {
        final Contexte ctx = new E().bati("townhall", 1).ouvert("townhall").vu(Batiments.ID_BUT).ctx(Parcours.STOCK);
        final Conseil page = Batiments.hub(visibles(avec(ctx, "chantier", "non", "peutAmeliorer", "oui"), Anchors.hubPage("OVERVIEW")));
        assertEquals(Anchors.hubPage("OVERVIEW"), page.ancre());
        assertNull(page.texte());
    }

    @Test
    void cataloguePourChaqueNouveauTypeDeLActe2()
    {
        final Contexte ctx = acte2().ctx(Parcours.NOURRIR);
        final Conseil c = Acte1.catalogue(avec(ctx, "categorie", "", "selection", "", "categorieCible", "FOOD"));
        assertEquals(Anchors.category("FOOD"), c.ancre());
        assertNull(c.texte());
        // A type already placed: the stars alone
        final Contexte deja = acte2().bati("chickenherder", 0).vu(Premieres.CATALOGUE).ctx(Parcours.NOURRIR);
        assertNull(Acte1.catalogue(avec(deja, "categorie", "", "selection", "", "categorieCible", "FOOD")));
    }

    @Test
    void catalogueCadreOuvrirSurLaCarteDuBatiment()
    {
        final Contexte ctx = acte2().bati("residence", 1, 1, 1, 1, 1).bati("banque_regionale", 1).bati("mine_couronnes", 1).vu(Premieres.CATALOGUE).ctx(Parcours.OR);
        final Conseil c = Acte1.catalogue(avec(ctx, "categorie", "", "selection", "mine_couronnes", "ouvrirCible", "mine_couronnes"));
        assertEquals(Anchors.CATALOGUE_OPEN, c.ancre());
        assertNull(c.texte());
        // Hesitation 3: before the card is chosen, its category, then the card itself
        assertEquals(Anchors.card("mine_couronnes"), Acte1.catalogue(avec(ctx, "categorie", "", "selection", "cook", "ouvrirCible", "mine_couronnes")).ancre());
        final Conseil categorie = Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "", "ouvrirCible", "mine_couronnes", "categorieOuvrir", "ECONOMY"));
        assertEquals(Anchors.category("ECONOMY"), categorie.ancre());
        assertNull(categorie.texte());
        assertEquals(Anchors.card("mine_couronnes"),
          Acte1.catalogue(avec(ctx, "categorie", "ECONOMY", "selection", "", "ouvrirCible", "mine_couronnes", "categorieOuvrir", "ECONOMY")).ancre());
        // Stuck: the category's frame says where
        assertEquals("La mine : dans « Économie ».", Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "", "ouvrirCible", "mine_couronnes",
          "categorieOuvrir", "ECONOMY", "nomCible", "La mine", "nomCategorie", "Économie").cale(true)).texte());
    }

    // --- Bloc B: binôme, path, wall, decoration ---

    private static E niveau2()
    {
        return acte2().bati("residence", 1, 1, 1, 1, 1).bati("banque_regionale", 1).bati("mine_couronnes", 1).action(Parcours.FILONS)
          .bati("chickenherder", 1).bati("cook", 1).bati("townhall", 2);
    }

    private static E finAtteinte()
    {
        return niveau2().bati("depot_regional", 1).action(Parcours.RECOLTE).bati("barracks", 1).bati("combatacademy", 1).action(Parcours.RECRUTEMENT)
          .action(Parcours.SOIN).action(Parcours.MURAILLE).action(Parcours.DECORE);
    }

    @Test
    void binomeHubPuisBulleAvecJeJoueSeul()
    {
        final Contexte ctx = acte2().vu(Batiments.ID_BUT).ctx(true);
        final Conseil hub = Batiments.hub(visibles(avec(ctx, "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_TOOL_MEMBERS, Anchors.HUB_UPGRADE));
        assertEquals(Anchors.HUB_TOOL_MEMBERS, hub.ancre());
        assertNull(hub.texte());
        assertEquals(Batiments.MEMBRES_ICI,
          Batiments.hub(visibles(avec(ctx, "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_TOOL_MEMBERS).cale(true)).texte());
        final Conseil bulle = Batiments.membres(visibles(ctx, Anchors.MEMBERS_INVITE));
        assertEquals(Anchors.MEMBERS_INVITE, bulle.ancre());
        assertEquals(Batiments.INVITER, bulle.texte());
        assertEquals("Ta ville", bulle.choix().titre());
        assertEquals("Je joue seul", bulle.choix().lien());
        assertEquals("Inviter", bulle.choix().bouton());
        assertFalse(bulle.compris());
        // Followed or not, while it is still to do; gone once done, or the town full (no button)
        assertNotNull(Batiments.membres(visibles(acte2().ctx(Parcours.LOGER), Anchors.MEMBERS_INVITE)));
        assertNull(Batiments.membres(visibles(acte2().action(Parcours.INVITATION).ctx(true), Anchors.MEMBERS_INVITE)));
        assertNull(Batiments.membres(ctx));
    }

    /** An invitation sent, the page stays open on « Envoyée »: the bubble says what comes next, once. « Je joue seul » closes it. */
    @Test
    void membresApresLInvitationDitLaSuite()
    {
        final E invite = acte2().action(Parcours.INVITATION);
        final Conseil suite = Batiments.membres(avec(invite.ctx(true), "envoyee", "oui"));
        assertEquals(Batiments.ID_MEMBRES_SUITE, suite.id());
        assertEquals("Invitation envoyée. Ensuite : construis 5 habitations.", suite.texte());
        assertTrue(suite.compris());
        assertNull(Batiments.membres(avec(invite.ctx(true), "envoyee", "non")));
        assertNull(Batiments.membres(avec(invite.vu(Batiments.ID_MEMBRES_SUITE).ctx(true), "envoyee", "oui")));
    }

    @Test
    void doleancePageIntendancePuisPayer()
    {
        final Contexte ctx = niveau2().ctx(true);
        assertEquals(Parcours.DOLEANCES, ctx.suivi().id());
        final Contexte hub = avec(ctx, "chantier", "non", "peutAmeliorer", "non");
        assertEquals(Anchors.hubPage("INTENDANCE"), Batiments.hub(visibles(hub, Anchors.hubPage("INTENDANCE"))).ancre());
        final Conseil payer = Batiments.hub(visibles(hub, Anchors.hubPage("INTENDANCE"), Anchors.HUB_GRIEVANCES_PAY));
        assertEquals(Anchors.HUB_GRIEVANCES_PAY, payer.ancre());
        assertEquals(Batiments.PAYER, payer.texte());
    }

    @Test
    void cheminCategoriePuisCartePuisValider()
    {
        final Contexte ctx = acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1).ctx(true);
        assertEquals(Parcours.CHEMINS, ctx.suivi().id());
        final Carte carte = Cartes.carte(avec(ctx, "peutAmeliorer", "non"), t -> null);
        assertEquals("Trace un chemin", carte.detail().taches().get(0).texte());
        assertEquals("Catalogue › Aménagements", carte.detail().ou());
        assertEquals("GROUNDS", carte.detail().icone());
        final Conseil categorie = Acte1.catalogue(avec(ctx, "categorie", "", "selection", ""));
        assertEquals(Anchors.category("GROUNDS"), categorie.ancre());
        assertNull(categorie.texte());
        assertEquals("Le chemin : dans « Aménagements ».", Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "").cale(true)).texte());
        assertEquals(Anchors.CATALOGUE_PATH, Acte1.catalogue(visibles(avec(ctx, "categorie", "GROUNDS", "selection", ""), Anchors.CATALOGUE_PATH)).ancre());
        // Build mode: the dock's steps, then its « Valider »
        assertEquals(Acte1.CHEMIN_POSE, Acte1.construction(visibles(avec(ctx, "pose", "non", "batiment", ""), Anchors.BUILD_PATH_HINT)).texte());
        final Conseil valider = Acte1.construction(visibles(avec(ctx, "pose", "non", "batiment", ""), Anchors.BUILD_PATH_CONFIRM));
        assertEquals(Anchors.BUILD_PATH_CONFIRM, valider.ancre());
        assertNull(valider.texte());
        // Launched, the mode stays open for the next stretch: said once, in the screen where it was done only
        final Contexte fait = acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1).action(Parcours.CHEMIN).ctx(true);
        final Conseil lance = Acte1.construction(visibles(avec(fait, "pose", "non", "batiment", "", "ici", Parcours.CHEMIN), Anchors.BUILD_PATH_HINT));
        assertEquals(Acte1.CHEMIN_LANCE, lance.texte());
        assertTrue(lance.compris());
        assertNull(lance.cible());
        final Conseil plusTard = Acte1.construction(visibles(avec(fait, "pose", "non", "batiment", "", "ici", ""), Anchors.BUILD_PATH_HINT));
        assertTrue(plusTard == null || !Acte1.CHEMIN_LANCE.equals(plusTard.texte()));
    }

    /** « Aplanis une zone »: Aménagements, the tool's card, then in the build mode the gesture, the frame, and the end. */
    @Test
    void terraformationCategorieCartePuisOutil()
    {
        final E apresChemin = acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1).action(Parcours.CHEMIN);
        final Contexte ctx = apresChemin.ctx(true);
        assertEquals(Parcours.TERRAFORMATION, ctx.suivi().id());
        final Conseil categorie = Acte1.catalogue(avec(ctx, "categorie", "", "selection", ""));
        assertEquals(Anchors.category("GROUNDS"), categorie.ancre());
        assertNull(categorie.texte());
        assertEquals("La terraformation : dans « Aménagements ».", Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "").cale(true)).texte());
        final Conseil carte = Acte1.catalogue(visibles(avec(ctx, "categorie", "GROUNDS", "selection", ""), Anchors.CATALOGUE_TERRA));
        assertEquals(Anchors.CATALOGUE_TERRA, carte.ancre());
        assertNull(carte.texte());
        // The tool: one sentence until a zone is set, then the frame on its validation (when the dock marks it)
        final Contexte outil = avec(ctx, "pose", "non", "batiment", "", "terra", "oui", "zones", "0", "rien", "non", "ici", "");
        final Conseil poser = Acte1.construction(outil);
        assertEquals(Acte1.TERRA_POSE, poser.texte());
        assertNull(poser.cible());
        assertFalse(poser.compris());
        final Contexte zone = avec(ctx, "pose", "non", "batiment", "", "terra", "oui", "zones", "1", "rien", "non", "ici", "");
        assertNull(Acte1.construction(zone));
        final Conseil valider = Acte1.construction(visibles(zone, Anchors.BUILD_TERRA_CONFIRM));
        assertEquals(Anchors.BUILD_TERRA_CONFIRM, valider.ancre());
        assertNull(valider.texte());
        // Flat ground: the grey button's reason, and what to try
        assertEquals(Acte1.TERRA_RIEN, Acte1.construction(visibles(avec(zone, "rien", "oui"), Anchors.BUILD_TERRA_CONFIRM)).texte());
        // Done: the mode stays open
        final Contexte fait = apresChemin.action(Parcours.TERRASSEMENT).ctx(true);
        final Conseil fin = Acte1.construction(avec(fait, "pose", "non", "batiment", "", "terra", "oui", "zones", "0", "rien", "non", "ici", Parcours.TERRASSEMENT));
        assertEquals(Acte1.TERRA_FAIT, fin.texte());
        assertTrue(fin.compris());
        // Later, or before the step is open: the tool is left alone
        assertNull(Acte1.construction(avec(fait, "pose", "non", "batiment", "", "terra", "oui", "zones", "0", "rien", "non", "ici", "")));
        assertNull(Acte1.construction(avec(acte2().ctx(true), "pose", "non", "batiment", "", "terra", "oui", "zones", "0", "rien", "non", "ici", "")));
    }

    @Test
    void murailleCategorieTracerPuisPlanificateur()
    {
        final Contexte ctx = niveau2().action(Parcours.SOIN).bati("barracks", 1).bati("combatacademy", 1).action(Parcours.RECRUTEMENT).ctx(true);
        assertEquals(Parcours.MURAILLES, ctx.suivi().id());
        assertEquals("Catalogue › Murailles", Cartes.carte(ctx, t -> null).detail().ou());
        assertEquals(Anchors.category("WALLS"), Acte1.catalogue(avec(ctx, "categorie", "", "selection", "")).ancre());
        assertEquals(Anchors.CATALOGUE_WALL_TRACE, Acte1.catalogue(visibles(avec(ctx, "categorie", "WALLS", "selection", ""), Anchors.CATALOGUE_WALL_TRACE)).ancre());
        // The planner's own line says each step of the trace: no bubble repeats it
        assertNull(Acte1.muraille(avec(ctx, "etape", "points")));
        assertNull(Acte1.muraille(avec(ctx, "etape", "finir")));
        assertNull(Acte1.muraille(avec(ctx, "etape", "porte")));
        assertNull(Premieres.ecran(avec(ctx, "murailles", "oui")));
        assertEquals(Anchors.WALL_PLAN_BUILD, Acte1.muraille(visibles(avec(ctx, "etape", "pret"), Anchors.WALL_PLAN_BUILD)).ancre());
        // Not followed: the planner is left alone
        assertNull(Acte1.muraille(avec(niveau2().ctx(true), "etape", "points")));
    }

    @Test
    void decorationCategorieGrillePuisPlacer()
    {
        final Contexte ctx = niveau2().action(Parcours.SOIN).bati("barracks", 1).bati("combatacademy", 1).action(Parcours.RECRUTEMENT)
          .action(Parcours.MURAILLE).bati("depot_regional", 1).action(Parcours.RECOLTE).ctx(true);
        assertEquals(Parcours.DECORATION, ctx.suivi().id());
        assertEquals(Anchors.category("DECORATION"), Acte1.catalogue(avec(ctx, "categorie", "GROUNDS", "selection", "")).ancre());
        final Conseil grille = Acte1.catalogue(avec(ctx, "categorie", "DECORATION", "selection", ""));
        assertEquals(Anchors.CATALOGUE_LIST, grille.ancre());
        assertFalse(grille.fleche());
        assertEquals(Anchors.CATALOGUE_PLACE, Acte1.catalogue(avec(ctx, "categorie", "DECORATION", "selection", "fontaine")).ancre());
        assertEquals(Anchors.BUILD_CONFIRM, Acte1.construction(visibles(avec(ctx, "pose", "oui", "batiment", ""), Anchors.BUILD_CONFIRM)).ancre());
    }

    @Test
    void caleLaBaguetteQuelleQueSoitLaDistance()
    {
        // Hesitation 2: fenced in by his town hall, stuck 40 s: the wand is offered even for « diriger », even close
        final Contexte ctx = new E().bati("townhall", 1).ctx(Parcours.DIRIGER);
        assertEquals("À 6 blocs : suis la flèche, ou ouvre-le depuis la baguette.",
          Cartes.carte(avec(ctx, "peutAmeliorer", "non", "cible", "townhall", "distanceCible", "6", "fleche", "oui", "caleMonde", "oui"), t -> null).detail().ou());
    }

    @Test
    void finDuTutoCadreLOutilTutoriel()
    {
        final Contexte ctx = finAtteinte().action(Parcours.LUE).ctx(true);
        final Conseil c = Batiments.hub(visibles(avec(ctx, "finIci", "oui", "chantier", "non"), Anchors.HUB_TOOL_TUTORIAL));
        assertEquals(Anchors.HUB_TOOL_TUTORIAL, c.ancre());
        assertNull(Batiments.hub(visibles(avec(ctx, "finIci", "non", "chantier", "non"), Anchors.HUB_TOOL_TUTORIAL)));
    }

    // --- The gesture ---

    @Test
    void gesteBaguetteGuideePuisSeulementEnSecours()
    {
        assertEquals(Monde.BAGUETTE, Monde.geste(avec(neuf().ctx(false), "baguette", "main")).texte());
        final Geste touche = Monde.geste(avec(new E().bati("townhall", 1).ctx(Parcours.STOCK), "baguette", "3"));
        assertEquals("3", touche.touche());
        // Autonomous: no gesture, unless stuck
        final Contexte loger = acte2().ctx(Parcours.LOGER);
        assertNull(Monde.geste(avec(loger, "baguette", "main", "caleMonde", "non")));
        assertEquals(Monde.BAGUETTE, Monde.geste(avec(loger, "baguette", "main", "caleMonde", "oui")).texte());
    }

    @Test
    void gesteOuvrirLeBatimentVise()
    {
        final Contexte ctx = new E().bati("townhall", 1).ctx(Parcours.DIRIGER);
        final Geste g = Monde.geste(avec(ctx, "cible", "townhall", "vise", "townhall", "baguette", "main"));
        assertEquals("Ouvrir l'hôtel de ville", g.texte());
        assertEquals(Geste.Souris.DROIT, g.souris());
        assertEquals(Monde.NOMMER, Monde.geste(avec(neuf().ctx(false), "vise", "nom")).texte());
        // Any building a click opens, not only the target (naif-3, 102)
        assertEquals("Ouvrir la banque", Monde.geste(avec(ctx, "cible", "townhall", "vise", "banque_regionale", "baguette", "main")).texte());
        // Loud only for the target (naif-4, 104-110)
        assertFalse(g.discret());
        assertTrue(Monde.geste(avec(ctx, "cible", "townhall", "vise", "banque_regionale")).discret());
        assertEquals("Ouvrir le poulailler", Monde.geste(avec(ctx, "vise", "chickenherder")).texte());
        assertEquals("Ouvrir Bibliothèque", Monde.geste(avec(ctx, "vise", "library", "viseNom", "Bibliothèque")).texte());
    }

    // --- Secours ---

    @Test
    void secoursSeuils()
    {
        assertFalse(Secours.cale(Secours.Ecran.CATALOGUE, 11_000, 2, false, false));
        assertTrue(Secours.cale(Secours.Ecran.CATALOGUE, 12_000, 0, false, false));
        assertTrue(Secours.cale(Secours.Ecran.CATALOGUE, 1_000, 3, false, false));
        assertFalse(Secours.cale(Secours.Ecran.CATALOGUE, 60_000, 5, true, false), "carte étoilée choisie : pas calé");
        assertTrue(Secours.cale(Secours.Ecran.CONSTRUCTION, 15_000, 0, false, false));
        assertFalse(Secours.cale(Secours.Ecran.CONSTRUCTION, 60_000, 0, false, true));
        assertTrue(Secours.caleMonde(true, 40_000));
        assertFalse(Secours.caleMonde(false, 400_000));
    }
}
