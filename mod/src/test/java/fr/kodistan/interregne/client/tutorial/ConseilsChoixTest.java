package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.tutorial.conseils.Acte1;
import fr.kodistan.interregne.client.tutorial.conseils.Batiments;
import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.client.tutorial.conseils.Monde;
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
        // The button says « Choisir ce style »: the frame alone, the veil kept
        assertNull(valider.texte());
        assertTrue(valider.voile());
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
        assertNull(c2.texte(), "la carte encadrée porte son nom");
        assertTrue(c2.voile());
        final Conseil c3 = Acte1.catalogue(avec(ctx, "categorie", "FUNDAMENTALS", "selection", "townhall", "categorieCible", "FUNDAMENTALS"));
        assertEquals(Anchors.CATALOGUE_PLACE, c3.ancre());
        assertNull(c3.texte(), "le bouton s'appelle « Placer »");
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
        final Contexte ctx = acte2().bati("residence", 0).ctx(Parcours.LOGER);
        assertEquals(Parcours.LOGER, ctx.suivi().id());
        assertNull(Acte1.catalogue(avec(ctx, "categorie", "", "selection", "", "categorieCible", "FUNDAMENTALS")));
        final Conseil s = Acte1.catalogue(avec(ctx, "categorie", "FUNDAMENTALS", "selection", "", "categorieCible", "FUNDAMENTALS").cale(true));
        assertEquals(Anchors.card("residence"), s.ancre());
        assertEquals(Acte1.ETOILES, s.texte());
    }

    @Test
    void secondJoueurPasDeBulleDePremiereOuvertureAuCatalogue()
    {
        // His town did everything to the warehouse; he never opened the catalogue: categories and cards speak for themselves
        assertNull(Acte1.catalogue(avec(toutBati().ctx(true), "categorie", "", "selection", "")));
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
        final Conseil valider = Acte1.construction(visibles(avec(ctx, "pose", "oui", "batiment", "townhall"), Anchors.BUILD_CONFIRM));
        assertEquals(Anchors.BUILD_DOCK, valider.ancre(), "les deux boutons du dock");
        assertEquals("Bien placé ? Construis.", valider.texte());
        assertNull(Acte1.construction(avec(ctx, "pose", "oui", "batiment", "townhall")), "endroit refusé : rien ne pousse à construire");
        assertNull(Acte1.construction(avec(ctx, "pose", "non", "refuse", "oui", "batiment", "townhall")), "endroit en rouge sous la souris");
    }

    @Test
    void maisonsSansBulle()
    {
        // The dock and the sheet say it: a bubble covered the ghost being placed (naif-3, 074)
        final Contexte ctx = acte2().bati("residence", 0, 0).ctx(Parcours.LOGER);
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
        final Conseil fonder = Acte1.nom(avec(ctx, "vide", "non", "refus", "non"));
        assertEquals(Anchors.TOWN_NAME_CONFIRM, fonder.ancre());
        assertNull(fonder.texte(), "le bouton dit « Fonder la ville »");
        assertNull(Acte1.nom(avec(ctx, "vide", "oui", "refus", "oui")), "le refus parle de lui-même");
    }

    // --- Town hall and buildings ---

    @Test
    void hubSansBulleTantQueLeNiveau2NEstPasPossible()
    {
        final Contexte vu = new E().bati("townhall", 1).ouvert("townhall").ctx(Parcours.STOCK);
        // The card says « Construis un entrepôt » once the window closes: no bubble over the hub (G5)
        assertNull(Batiments.hub(visibles(avec(vu, "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_UPGRADE, Anchors.HUB_UPGRADE_BUTTON)));
        // The crates are there (8.7): frame on Améliorer, without sentence
        final Conseil ameliorer = Batiments.hub(visibles(avec(vu, "chantier", "non", "peutAmeliorer", "oui"), Anchors.HUB_UPGRADE, Anchors.HUB_UPGRADE_BUTTON));
        assertEquals(Anchors.HUB_UPGRADE_BUTTON, ameliorer.ancre());
        assertNull(ameliorer.texte());
    }

    /** A wait asks nothing: no « Ouvrir », not even the pale one (T2). */
    @Test
    void aucunGesteOuvrirPendantUneAttente()
    {
        final Contexte ctx = acte2().ctx(true);
        assertNotNull(fr.kodistan.interregne.client.tutorial.conseils.Monde.geste(avec(ctx, "vise", "townhall", "cible", "townhall")));
        assertNull(fr.kodistan.interregne.client.tutorial.conseils.Monde.geste(avec(ctx, "vise", "townhall", "attente", "oui")));
    }

    @Test
    void entrepotJamaisDeLoin()
    {
        final Contexte ctx = new E().bati("townhall", 1).ouvert("townhall").bati("warehouse", 1).ctx(Parcours.STOCK);
        final Conseil pres = Batiments.hutte(visibles(avec(ctx, "hutte", "warehouse", "loin", "non"), Anchors.WAREHOUSE_LIST));
        assertEquals(Batiments.ENTREPOT, pres.texte());
        assertNull(pres.petit());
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
        final Conseil jouer = Batiments.hutte(visibles(avec(pret, "hutte", "mine_couronnes"), Anchors.MINE_PLAY));
        assertEquals(Anchors.MINE_PLAY, jouer.ancre());
        assertEquals(Batiments.JEU_MINE, jouer.texte());
        final Conseil cash = Batiments.hutte(visibles(avec(pret, "hutte", "mine_couronnes"), Anchors.MINE_CASH));
        assertEquals(Anchors.MINE_CASH, cash.ancre());
        assertNull(cash.texte());
    }

    @Test
    void recolteEtRecrutement()
    {
        final Contexte depot = acte2().bati("townhall", 2).bati("depot_regional", 1).ctx(Parcours.CAISSES);
        final Conseil recolter = Batiments.hutte(visibles(avec(depot, "hutte", "depot_regional"), Anchors.DEPOT_HARVEST));
        assertEquals(Anchors.DEPOT_HARVEST, recolter.ancre());
        assertEquals(Batiments.JEU_DEPOT, recolter.texte());
        assertNull(recolter.petit());
        final Contexte academie = acte2().bati("townhall", 2).bati("barracks", 1).bati("combatacademy", 1).ctx(Parcours.GARNISON);
        final Conseil recruter = Batiments.hutte(visibles(avec(academie, "hutte", "combatacademy"), Anchors.GARRISON_RECRUIT));
        assertEquals(Anchors.GARRISON_RECRUIT, recruter.ancre());
        assertNull(recruter.texte());
        // In the nuggets' game (no « Ramasser » on screen): nothing over it
        final Contexte mine = acte2().bati("banque_regionale", 1).bati("mine_couronnes", 1).ctx(Parcours.OR);
        assertNull(Batiments.hutte(visibles(avec(mine, "hutte", "mine_couronnes", "niveau", "1"), Anchors.HUT_LEVEL)));
        // Just recruited: no first-opening sentence repeating it
        final Contexte recrute = acte2().bati("townhall", 2).bati("barracks", 1).bati("combatacademy", 1).action(Parcours.RECRUTEMENT).ctx(true);
        assertNull(Batiments.hutte(visibles(avec(recrute, "hutte", "combatacademy"), Anchors.GARRISON_RECRUIT)));
    }

    @Test
    void premieresOuverturesUneBulleUneFois()
    {
        final Contexte ctx = acte2().bati("barracks", 1).ctx(true);
        final Conseil caserne = Batiments.hutte(visibles(avec(ctx, "hutte", "barracks", "niveau", "1"), Anchors.HUT_BODY));
        assertEquals("premiere.barracks", caserne.id());
        assertEquals("Recrute tes légionnaires à l'académie.", caserne.texte());
        assertTrue(caserne.unique());
        final Contexte vu = acte2().bati("barracks", 1).vu("premiere.barracks").ctx(true);
        assertNull(Batiments.hutte(visibles(avec(vu, "hutte", "barracks", "niveau", "1"), Anchors.HUT_BODY)));
        // The bank shows its Trésor, the visit said what it pays: no bubble
        assertNull(Batiments.hutte(visibles(avec(acte2().bati("banque_regionale", 1).ctx(true), "hutte", "banque_regionale", "niveau", "1"), Anchors.BANQUE_TRESOR)));
        // Any other built building: its « Passer au niveau N » says it, no bubble
        assertNull(Batiments.hutte(visibles(avec(ctx, "hutte", "lumberjack", "niveau", "1", "achetable", "oui"), Anchors.HUT_LEVEL)));
    }

    // --- The card ---

    @Test
    void sansVillePersonneNePresseDePrendreLaBaguette()
    {
        assertNull(Monde.geste(avec(neuf().ctx(false), "baguette", "3")));
        assertNull(Monde.geste(avec(neuf().ctx(false), "baguette", "3", "caleMonde", "oui")));
        // The warehouse's step keeps its gesture
        assertEquals(Monde.PRENDRE, Monde.geste(avec(new E().bati("townhall", 1).ctx(Parcours.STOCK), "baguette", "3")).texte());
        assertNull(Monde.geste(avec(new E().bati("townhall", 1).ctx(Parcours.STOCK), "baguette", "3", "loin", "oui")), "à 245 blocs de chez soi");
    }

    @Test
    void hubOuvertSurUneAutrePageEclaireLaPage()
    {
        final Contexte ctx = new E().bati("townhall", 1).ouvert("townhall").ctx(Parcours.STOCK);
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
        final Contexte deja = acte2().bati("chickenherder", 0).ctx(Parcours.NOURRIR);
        assertNull(Acte1.catalogue(avec(deja, "categorie", "", "selection", "", "categorieCible", "FOOD")));
    }

    @Test
    void catalogueCadreOuvrirSurLaCarteDuBatiment()
    {
        final Contexte ctx = acte2().bati("residence", 1, 1, 1, 1, 1).bati("banque_regionale", 1).bati("mine_couronnes", 1).ctx(Parcours.OR);
        // The task is not a building to place: no frame in the catalogue (naif-3, 078), the star and « Ouvrir » are enough
        assertNull(Acte1.catalogue(avec(ctx, "categorie", "", "selection", "mine_couronnes", "ouvrirCible", "mine_couronnes")));
        assertNull(Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "", "ouvrirCible", "mine_couronnes", "categorieOuvrir", "ECONOMY")));
        // Stuck: « Ouvrir », or before the card is chosen its category, then the card itself
        final Contexte cale = ctx.cale(true);
        final Conseil c = Acte1.catalogue(avec(cale, "categorie", "", "selection", "mine_couronnes", "ouvrirCible", "mine_couronnes"));
        assertEquals(Anchors.CATALOGUE_OPEN, c.ancre());
        assertNull(c.texte());
        assertEquals(Anchors.card("mine_couronnes"), Acte1.catalogue(avec(cale, "categorie", "", "selection", "cook", "ouvrirCible", "mine_couronnes")).ancre());
        assertEquals(Anchors.card("mine_couronnes"),
          Acte1.catalogue(avec(cale, "categorie", "ECONOMY", "selection", "", "ouvrirCible", "mine_couronnes", "categorieOuvrir", "ECONOMY")).ancre());
        // Stuck: the category's frame says where
        assertEquals("La mine, à ouvrir dans « Économie ».", Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "", "ouvrirCible", "mine_couronnes",
          "categorieOuvrir", "ECONOMY", "nomCible", "La mine", "nomCategorie", "Économie").cale(true)).texte());
    }

    // --- Bloc B: binôme, path, wall, decoration ---

    private static E niveau2()
    {
        return acte2().bati("residence", 2, 1, 1, 1, 1).bati("banque_regionale", 1).bati("mine_couronnes", 1).action(Parcours.FILONS)
          .action(Parcours.TERRASSEMENT).action(Parcours.CHEMIN).bati("chickenherder", 1).bati("cook", 1).bati("townhall", 2);
    }

    private static E toutBati()
    {
        return finAtteinte().bati("farmer", 1).bati("lumberjack", 1).bati("guardtower", 1).bati("tavern", 1).bati("relais_commercial", 1);
    }

    private static E finAtteinte()
    {
        return guerre().action(Parcours.REPOUSSE).action(Parcours.GUERRE).action(Parcours.ASSAUT).action(Parcours.CONQUETE);
    }

    /** The town knows how to defend itself: the war act opens (tuto n°2). */
    private static E guerre()
    {
        return niveau2().bati("depot_regional", 1).action(Parcours.RECOLTE).bati("barracks", 1).bati("combatacademy", 1).action(Parcours.RECRUTEMENT)
          .action(Parcours.SOIN).action(Parcours.MURAILLE).action(Parcours.DECORE);
    }

    @Test
    void guerreDiplomatieGuerreEtAssaut()
    {
        final String phase = fr.kodistan.interregne.client.tutorial.conseils.Cartes.RIVALE_PHASE;
        // Lost: the town rises by itself, nothing to click
        final Contexte perdu = avec(guerre().ctx(true), phase, Integer.toString(fr.kodistan.interregne.network.RivaleSyncPayload.RECONSTRUIRE), "page", "CITIZENS");
        assertNull(Batiments.hub(visibles(perdu, Anchors.HUB_REBUILD, Anchors.hubPage("OVERVIEW"))));
        // Its assault on the way: nothing in the hub
        assertNull(Batiments.hub(visibles(avec(guerre().ctx(true), phase, "1", "page", "OVERVIEW"), Anchors.HUB_REBUILD, Anchors.hubPage("DIPLOMACY"))));

        final E repousse = guerre().action(Parcours.REPOUSSE);
        final Contexte declarer = avec(repousse.ctx(true), phase, "4", "page", "OVERVIEW");
        assertEquals(Anchors.hubPage("DIPLOMACY"), Batiments.hub(visibles(declarer, Anchors.hubPage("DIPLOMACY"))).ancre());
        final Contexte surLaPage = avec(repousse.ctx(true), phase, "4", "page", "DIPLOMACY");
        assertEquals(Anchors.DIPLO_WAR, Batiments.hub(visibles(surLaPage, Anchors.DIPLO_WAR, Anchors.hubPage("DIPLOMACY"))).ancre());
        // On its own page, its tab is never framed again
        assertNull(Batiments.hub(visibles(surLaPage, Anchors.hubPage("DIPLOMACY"))));

        final Contexte lancer = avec(repousse.action(Parcours.GUERRE).ctx(true), phase, "4", "page", "DIPLOMACY");
        assertEquals(Anchors.DIPLO_ASSAULT, Batiments.hub(visibles(lancer, Anchors.DIPLO_ASSAULT)).ancre());
        // Troops out: no frame; fallen without the town hall taken: « Lancer l'assaut » again
        final E prendre = repousse.action(Parcours.ASSAUT);
        assertNull(Batiments.hub(visibles(avec(prendre.ctx(true), phase, "4", "page", "DIPLOMACY", "relancer", "non"), Anchors.DIPLO_ASSAULT)));
        assertEquals(Anchors.DIPLO_ASSAULT,
          Batiments.hub(visibles(avec(prendre.ctx(true), phase, "4", "page", "DIPLOMACY", "relancer", "oui"), Anchors.DIPLO_ASSAULT)).ancre());
    }

    @Test
    void binomeHubPuisBulleAvecJeJoueSeul()
    {
        final Contexte ctx = acte2().ctx(true);
        final Conseil hub = Batiments.hub(visibles(avec(ctx, "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_TOOL_MEMBERS, Anchors.HUB_UPGRADE));
        assertEquals(Anchors.HUB_TOOL_MEMBERS, hub.ancre());
        assertNull(hub.texte());
        assertEquals(Batiments.MEMBRES_ICI,
          Batiments.hub(visibles(avec(ctx, "chantier", "non", "peutAmeliorer", "non"), Anchors.HUB_TOOL_MEMBERS).cale(true)).texte());
        final Conseil bulle = Batiments.membres(visibles(ctx, Anchors.MEMBERS_INVITE));
        assertEquals(Anchors.MEMBERS_INVITE, bulle.ancre());
        assertEquals(Batiments.INVITER, bulle.texte());
        assertEquals("", bulle.choix().titre(), "sur la page Membres de sa ville, le titre n'apprenait rien");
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
        assertEquals("Ensuite : construis 5 habitations.", suite.texte());
        assertTrue(suite.compris());
        assertNull(Batiments.membres(avec(invite.ctx(true), "envoyee", "non")));
        assertNull(Batiments.membres(avec(invite.vu(Batiments.ID_MEMBRES_SUITE).ctx(true), "envoyee", "oui")));
    }

    @Test
    void doleancePageIntendancePuisPayer()
    {
        final Contexte ctx = niveau2().ctx(true);
        assertEquals(Parcours.DOLEANCES, ctx.suivi().id());
        // Told first, framed after (T1)
        final Conseil dite = Batiments.hub(visibles(avec(ctx, "chantier", "non", "peutAmeliorer", "non"), Anchors.hubPage("INTENDANCE"), Anchors.HUB_GRIEVANCES_PAY));
        assertEquals(Batiments.DOLEANCE, dite.texte());
        assertNull(dite.cible());
        final Contexte hub = avec(niveau2().vu(fr.kodistan.interregne.tutorial.Tutorial.DOLEANCE_DITE).ctx(true), "chantier", "non", "peutAmeliorer", "non");
        assertEquals(Anchors.hubPage("INTENDANCE"), Batiments.hub(visibles(hub, Anchors.hubPage("INTENDANCE"))).ancre());
        final Conseil payer = Batiments.hub(visibles(hub, Anchors.hubPage("INTENDANCE"), Anchors.HUB_GRIEVANCES_PAY));
        assertEquals(Anchors.HUB_GRIEVANCES_PAY, payer.ancre());
        assertNull(payer.texte());
    }

    /** « Améliore une habitation »: the button's frame alone, on a habitation, once it can be clicked. */
    @Test
    void habitationCadreSurAmeliorer()
    {
        final Contexte ctx = niveau2().bati("residence", 1, 1, 1, 1, 1).ctx(true);
        assertEquals(Parcours.AMELIORER, ctx.suivi().id());
        final Conseil c = Batiments.hutte(visibles(avec(ctx, "hutte", "residence", "achetable", "oui"), Anchors.HUT_UPGRADE));
        assertEquals(Anchors.HUT_UPGRADE, c.ancre());
        assertNull(c.texte());
        assertNull(Batiments.hutte(visibles(avec(ctx, "hutte", "residence", "achetable", "non"), Anchors.HUT_UPGRADE)));
    }

    @Test
    void cheminCategoriePuisCartePuisValider()
    {
        final Contexte ctx = acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1).action(Parcours.TERRASSEMENT).ctx(true);
        assertEquals(Parcours.CHEMINS, ctx.suivi().id());
        final Conseil categorie = Acte1.catalogue(avec(ctx, "categorie", "", "selection", ""));
        assertEquals(Anchors.category("GROUNDS"), categorie.ancre());
        assertNull(categorie.texte());
        assertEquals("Le chemin : dans « Aménagements ».", Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "").cale(true)).texte());
        assertEquals(Anchors.CATALOGUE_PATH, Acte1.catalogue(visibles(avec(ctx, "categorie", "GROUNDS", "selection", ""), Anchors.CATALOGUE_PATH)).ancre());
        // Build mode: the dock's steps, then its « Valider »
        assertNull(Acte1.construction(visibles(avec(ctx, "pose", "non", "batiment", ""), Anchors.BUILD_PATH_HINT)), "la ligne du dock dit chaque clic");
        final Conseil valider = Acte1.construction(visibles(avec(ctx, "pose", "non", "batiment", ""), Anchors.BUILD_PATH_CONFIRM));
        assertEquals(Anchors.BUILD_PATH_CONFIRM, valider.ancre());
        assertNull(valider.texte());
        // Launched, the mode stays open for the next stretch: said once, in the screen where it was done only
        final Contexte fait = acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1).action(Parcours.TERRASSEMENT).action(Parcours.CHEMIN).ctx(true);
        final Conseil lance = Acte1.construction(visibles(avec(fait, "pose", "non", "batiment", "", "ici", Parcours.CHEMIN), Anchors.BUILD_PATH_HINT));
        assertEquals(Acte1.CHEMIN_LANCE, lance.texte());
        assertTrue(lance.compris());
        assertNull(lance.cible());
        final Conseil plusTard = Acte1.construction(visibles(avec(fait, "pose", "non", "batiment", "", "ici", ""), Anchors.BUILD_PATH_HINT));
        assertTrue(plusTard == null || !Acte1.CHEMIN_LANCE.equals(plusTard.texte()));
    }

    /** « Aplanis une zone », just before the path: Aménagements, the tool's card, then in the build mode the held gesture and the end. */
    @Test
    void terraformationCategorieCartePuisOutil()
    {
        final E apresMaisons = acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1);
        final Contexte ctx = apresMaisons.ctx(true);
        assertEquals(Parcours.TERRAFORMATION, ctx.suivi().id());
        final Conseil categorie = Acte1.catalogue(avec(ctx, "categorie", "", "selection", ""));
        assertEquals(Anchors.category("GROUNDS"), categorie.ancre());
        assertNull(categorie.texte());
        assertEquals("La terraformation : dans « Aménagements ».", Acte1.catalogue(avec(ctx, "categorie", "FOOD", "selection", "").cale(true)).texte());
        final Conseil carte = Acte1.catalogue(visibles(avec(ctx, "categorie", "GROUNDS", "selection", ""), Anchors.CATALOGUE_TERRA));
        assertEquals(Anchors.CATALOGUE_TERRA, carte.ancre());
        assertNull(carte.texte());
        // The tool: the held gesture in one sentence, and nothing to validate (no frame, no second step)
        final Contexte outil = avec(ctx, "pose", "non", "batiment", "", "terra", "oui", "ici", "");
        final Conseil poser = Acte1.construction(outil);
        assertEquals("Maintiens le clic et glisse sur le sol.", poser.texte());
        assertNull(poser.cible());
        assertNull(poser.ancre());
        assertFalse(poser.compris());
        // Done at the first pass: the mode stays open, and the path is what the card follows next
        final E apresGeste = apresMaisons.action(Parcours.TERRASSEMENT);
        final Contexte fait = apresGeste.ctx(true);
        assertEquals(Parcours.CHEMINS, fait.suivi().id());
        final Conseil fin = Acte1.construction(avec(fait, "pose", "non", "batiment", "", "terra", "oui", "ici", Parcours.TERRASSEMENT));
        assertEquals(Acte1.TERRA_FAIT, fin.texte());
        assertTrue(fin.compris());
        // Later, or before the step is open: the tool is left alone
        assertNull(Acte1.construction(avec(fait, "pose", "non", "batiment", "", "terra", "oui", "ici", "")));
        assertNull(Acte1.construction(avec(acte2().ctx(true), "pose", "non", "batiment", "", "terra", "oui", "ici", "")));
    }

    @Test
    void murailleCategorieTracerPuisPlanificateur()
    {
        final Contexte ctx = niveau2().action(Parcours.SOIN).bati("barracks", 1).bati("combatacademy", 1).action(Parcours.RECRUTEMENT).ctx(true);
        assertEquals(Parcours.MURAILLES, ctx.suivi().id());
        assertEquals(Anchors.category("WALLS"), Acte1.catalogue(avec(ctx, "categorie", "", "selection", "")).ancre());
        assertEquals(Anchors.CATALOGUE_WALL_TRACE, Acte1.catalogue(visibles(avec(ctx, "categorie", "WALLS", "selection", ""), Anchors.CATALOGUE_WALL_TRACE)).ancre());
        // The planner's own line says each step of the trace: no bubble repeats it
        assertNull(Acte1.muraille(avec(ctx, "etape", "points")));
        assertNull(Acte1.muraille(avec(ctx, "etape", "finir")));
        assertNull(Acte1.muraille(avec(ctx, "etape", "porte")));
        assertEquals(Anchors.WALL_PLAN_BUILD, Acte1.muraille(visibles(avec(ctx, "etape", "pret"), Anchors.WALL_PLAN_BUILD)).ancre());
        // Not followed: the planner is left alone
        assertNull(Acte1.muraille(avec(niveau2().ctx(true), "etape", "points")));
    }

    @Test
    void routeImperialeCadreSurSonBouton()
    {
        final Contexte ctx = finAtteinte().bati("farmer", 1).bati("lumberjack", 1).bati("guardtower", 1).bati("tavern", 1).bati("relais_commercial", 1)
          .action(Parcours.LUE).ctx(true);
        assertEquals(Parcours.ROUTE_IMPERIALE, ctx.suivi().id());
        assertEquals(Anchors.RELAIS_ROUTE, relais(ctx, Anchors.RELAIS_ROUTE, Anchors.RELAIS_ONGLET_VENTES));
        assertEquals(Anchors.RELAIS_ONGLET_EMPIRE, relais(ctx, Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_ONGLET_VENTES));
        // The works under way, too far, or the purse too thin: no button to click
        assertNull(relais(ctx, Anchors.RELAIS_ONGLET_VENTES));
        assertNull(relais(niveau2().ctx(true), Anchors.RELAIS_ROUTE, Anchors.RELAIS_ONGLET_EMPIRE));
    }

    /** A Relais built as soon as the catalogue allows it, long before the card asks: its window guides all the same. */
    @Test
    void relaisBatiTotGuideDansSaFenetre()
    {
        final Contexte tot = niveau2().bati("relais_commercial", 1).ctx(true);
        assertNull(Parcours.ou(tot.suivi().id()), "la carte est ailleurs");
        assertEquals(Anchors.RELAIS_ONGLET_EMPIRE, relais(tot, Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_ONGLET_VENTES));
        assertEquals(Anchors.RELAIS_ROUTE, relais(tot, Anchors.RELAIS_ROUTE, Anchors.RELAIS_ONGLET_VENTES));
        final Contexte route = niveau2().bati("relais_commercial", 1).action(Parcours.ROUTE).ctx(true);
        assertEquals(Anchors.RELAIS_CAISSE, relais(route, Anchors.RELAIS_VOLET_VENDRE, Anchors.RELAIS_CAISSE, Anchors.RELAIS_ENVOYER));
        final Contexte achat = niveau2().bati("relais_commercial", 1).action(Parcours.ROUTE).action(Parcours.ACHAT_CAISSE).ctx(true);
        assertEquals(Anchors.RELAIS_VOLET_VENDRE, relais(achat, Anchors.RELAIS_VOLET_VENDRE, Anchors.RELAIS_CAISSE));
    }

    private static final String OUVERTE = "relais.ouverte";

    /** The one frame of the Relais' window for these targets marked. */
    private static String relais(final Contexte ctx, final String... ancres)
    {
        final Conseil c = Acte1.relais(visibles(ctx, ancres));
        if (c == null)
        {
            return null;
        }
        assertNull(c.texte(), "chaque bouton dit ce qu'il fait");
        assertTrue(List.of(ancres).contains(c.ancre()), "jamais de cadre sur ce que la fenêtre n'a pas marqué");
        return c.ancre();
    }

    /** The Relais, the road and these trades done: the next one followed. */
    private static E commerce(final String... faites)
    {
        final E e = finAtteinte().bati("relais_commercial", 1).action(Parcours.LUE).action(Parcours.ROUTE);
        List.of(faites).forEach(e::action);
        return e;
    }

    @Test
    void acheteUneCaisseClicParClic()
    {
        final Contexte ctx = commerce().ctx(true);
        assertEquals(Parcours.ACHAT_CAISSE, ctx.suivi().id());
        assertEquals(Anchors.RELAIS_ONGLET_EMPIRE, relais(ctx, Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_ONGLET_VENTES));
        // From the Ventes page, its own targets are not this step's
        assertEquals(Anchors.RELAIS_ONGLET_EMPIRE, relais(ctx, Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_OBJET));
        assertEquals(OUVERTE, relais(ctx, OUVERTE, Anchors.RELAIS_ONGLET_VENTES));
        assertEquals(Anchors.RELAIS_VOLET_ACHETER, relais(ctx, Anchors.RELAIS_VOLET_ACHETER, Anchors.RELAIS_CAISSE, Anchors.RELAIS_ENVOYER));
        assertEquals(Anchors.RELAIS_CAISSE, relais(ctx, Anchors.RELAIS_VOLET_VENDRE, Anchors.RELAIS_CAISSE, Anchors.RELAIS_ENVOYER));
        assertEquals(Anchors.RELAIS_ENVOYER, relais(ctx, Anchors.RELAIS_VOLET_VENDRE, Anchors.RELAIS_ENVOYER));
        // Greyed: its reason is written, no frame
        assertNull(relais(ctx, Anchors.RELAIS_VOLET_VENDRE));
        assertNull(relais(ctx, Anchors.RELAIS_VOLET_VENDRE, Anchors.RELAIS_CAISSE));
    }

    @Test
    void vendsUneCaisseClicParClic()
    {
        final Contexte ctx = commerce(Parcours.ACHAT_CAISSE).ctx(true);
        assertEquals(Parcours.VENTE_CAISSE, ctx.suivi().id());
        assertEquals(Anchors.RELAIS_ONGLET_EMPIRE, relais(ctx, Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_ONGLET_VENTES));
        // A second member who has not seen the road open yet
        assertEquals(OUVERTE, relais(ctx, OUVERTE));
        assertEquals(Anchors.RELAIS_VOLET_VENDRE, relais(ctx, Anchors.RELAIS_VOLET_VENDRE, Anchors.RELAIS_CAISSE, Anchors.RELAIS_ENVOYER));
        assertEquals(Anchors.RELAIS_CAISSE, relais(ctx, Anchors.RELAIS_VOLET_ACHETER, Anchors.RELAIS_CAISSE, Anchors.RELAIS_ENVOYER));
        assertEquals(Anchors.RELAIS_ENVOYER, relais(ctx, Anchors.RELAIS_VOLET_ACHETER, Anchors.RELAIS_ENVOYER));
        // Contracts full, or not a crate in stock
        assertNull(relais(ctx, Anchors.RELAIS_VOLET_ACHETER, Anchors.RELAIS_CAISSE));
        assertNull(relais(ctx, Anchors.RELAIS_VOLET_ACHETER));
    }

    @Test
    void vendsUnObjetClicParClic()
    {
        final Contexte ctx = commerce(Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE).ctx(true);
        assertEquals(Parcours.VENTE_OBJET, ctx.suivi().id());
        assertEquals(Anchors.RELAIS_ONGLET_VENTES, relais(ctx, Anchors.RELAIS_ONGLET_VENTES, Anchors.RELAIS_CAISSE, Anchors.RELAIS_ENVOYER));
        assertEquals(Anchors.RELAIS_OBJET, relais(ctx, Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_OBJET));
        assertEquals(Anchors.RELAIS_CARGAISON, relais(ctx, Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_CARGAISON));
        // An empty warehouse, or a load too heavy: the page says it
        assertNull(relais(ctx, Anchors.RELAIS_ONGLET_EMPIRE));
        // The three trades done, the window has no more frame
        assertNull(relais(commerce(Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE, Parcours.VENTE_OBJET).ctx(true), Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_OBJET));
    }

    @Test
    void cuisineLePlatPuisActiverJusquAuPremierPlat()
    {
        final E e = niveau2().bati("kitchen", 1);
        assertEquals(Anchors.CUISINE_PLAT, Acte1.cuisine(visibles(e.ctx(true), Anchors.CUISINE_PLAT)).ancre());
        // Chosen, its tile is still marked: the button only
        assertEquals(Anchors.CUISINE_ACTIVER, Acte1.cuisine(visibles(e.ctx(true), Anchors.CUISINE_PLAT, Anchors.CUISINE_ACTIVER)).ancre());
        assertNull(Acte1.cuisine(e.ctx(true)), "aucun plat visé : la page s'ouvre simplement");
        assertNull(Acte1.cuisine(visibles(e.action(Parcours.PLAT).ctx(true), Anchors.CUISINE_PLAT, Anchors.CUISINE_ACTIVER)));
    }

    @Test
    void depotVideSansCadreSurRecolterGrise()
    {
        final Contexte ctx = visibles(avec(niveau2().bati("depot_regional", 1).ctx(Parcours.CAISSES), "hutte", "depot_regional"), Anchors.DEPOT_HARVEST);
        assertEquals(Parcours.RECOLTE, ctx.tache().cle());
        assertEquals(Anchors.DEPOT_HARVEST, Batiments.hutte(avec(ctx, "recoltable", "oui")).ancre());
        assertNull(Batiments.hutte(avec(ctx, "recoltable", "non")));
    }

    /** What a step of the Relais misses is brought by the course's own task; a wall, a road or a farm is left as it is. */
    @Test
    void laTacheAfficheeApporteCeQuiManque()
    {
        final Parcours.Tache vendre = commerce(Parcours.ACHAT_CAISSE).ctx(true).tache();
        final Parcours.Etat complet = commerce(Parcours.ACHAT_CAISSE).etat();
        assertEquals(vendre, Cartes.tacheAffichee(vendre, complet, false));
        assertEquals(Parcours.RECOLTE, Cartes.tacheAffichee(vendre, complet, true).cle());
        final E sansDepot = commerce(Parcours.ACHAT_CAISSE);
        sansDepot.batiments.remove("depot_regional");
        assertEquals("depot_regional", Cartes.tacheAffichee(vendre, sansDepot.etat(), true).cle());
        final E sansEntrepot = commerce();
        sansEntrepot.batiments.remove("warehouse");
        assertEquals("warehouse", Cartes.tacheAffichee(commerce().ctx(true).tache(), sansEntrepot.etat(), false).cle());
        final E sansRelais = commerce();
        sansRelais.batiments.remove("relais_commercial");
        assertEquals("relais_commercial", Cartes.tacheAffichee(commerce().ctx(true).tache(), sansRelais.etat(), false).cle());
        final Parcours.Tache ferme = Parcours.byId(Parcours.FERME).taches().get(0);
        assertEquals(ferme, Cartes.tacheAffichee(ferme, sansRelais.etat(), true));
        assertNull(Cartes.tacheAffichee(null, complet, true));
    }

    /** The server's count reads zero far from the town, and every 5 s only: the card must not switch back and forth. */
    @Test
    void leManqueDeCaissesNOscillePas()
    {
        final fr.kodistan.interregne.client.tutorial.conseils.ManqueCaisses m = new fr.kodistan.interregne.client.tutorial.conseils.ManqueCaisses();
        assertFalse(m.lire(0, false, 1_000), "pas encore de compte du serveur");
        assertFalse(m.lire(0, false, 5_000));
        assertFalse(m.lire(3, false, 6_000));
        assertFalse(m.lire(0, true, 7_000));
        assertFalse(m.lire(0, true, 90_000), "loin de la ville, l'entrepôt n'est pas chargé");
        assertFalse(m.lire(0, false, 91_000), "de retour : le vrai compte n'est pas encore arrivé");
        assertFalse(m.lire(2, false, 94_000));
        assertFalse(m.lire(0, false, 100_000));
        assertTrue(m.lire(0, false, 106_000));
        assertTrue(m.lire(0, true, 107_000), "loin, la dernière réponse tient");
        assertFalse(m.lire(1, false, 108_000), "la caisse livrée rend l'étape aussitôt");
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
        assertNull(Monde.geste(avec(neuf().ctx(false), "baguette", "main", Cartes.SCEPTRE, Cartes.EN_MAIN)), "la carte dit déjà le clic droit");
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

    /** R33: the walls open with the wand only, so every step that sends into a building asks for it first. */
    @Test
    void sansLeSceptreEnMainLEtapeInviteALePrendre()
    {
        final Contexte ouvrir = new E().bati("townhall", 1).ctx(Parcours.DIRIGER);
        final Geste g = Monde.geste(avec(ouvrir, "cible", "townhall", "baguette", "3"));
        assertEquals(Monde.PRENDRE, g.texte());
        assertEquals("3", g.touche());
        for (final String cible : List.of("warehouse", "mine_couronnes", "combatacademy", "depot_regional"))
        {
            assertEquals(Monde.PRENDRE, Monde.geste(avec(ouvrir, "cible", cible, "baguette", "E")).texte(), cible);
        }
        // At its hut block, which opens whatever he holds
        assertEquals("Ouvrir l'hôtel de ville", Monde.geste(avec(ouvrir, "cible", "townhall", "vise", "townhall", "baguette", "3")).texte());
        // In hand and nothing aimed at: the arrow shows the way
        assertNull(Monde.geste(avec(ouvrir, "cible", "townhall", "baguette", "main")));
        // Lost, far from home, or nothing but to wait: silent
        assertNull(Monde.geste(avec(ouvrir, "cible", "townhall")));
        assertNull(Monde.geste(avec(ouvrir, "cible", "townhall", "baguette", "3", "loin", "oui")));
        assertNull(Monde.geste(avec(ouvrir, "cible", "townhall", "baguette", "3", "attente", "oui")));
        // Not a window of his own town
        assertNull(Monde.geste(avec(ouvrir, "cible", Cartes.MESSAGER, "baguette", "3")));
        assertNull(Monde.geste(avec(ouvrir, "cible", Cartes.RIVALE, "baguette", "3")));
    }

    /** The Relais is the arrow's target for its road and its trades: the wand first, then its own gesture. */
    @Test
    void laRouteImperialeInviteAuSceptrePuisAuRelais()
    {
        final Contexte ctx = finAtteinte().bati("farmer", 1).bati("lumberjack", 1).bati("guardtower", 1).bati("tavern", 1).bati("relais_commercial", 1)
          .action(Parcours.LUE).ctx(true);
        assertEquals(Monde.PRENDRE, Monde.geste(avec(ctx, "cible", "relais_commercial", "baguette", "3")).texte());
        final Geste relais = Monde.geste(avec(ctx, "cible", "relais_commercial", "baguette", "main", "vise", "relais_commercial"));
        assertEquals("Ouvrir le relais commercial", relais.texte());
        assertFalse(relais.discret());
        assertTrue(Monde.geste(avec(ctx, "cible", "relais_commercial", "baguette", "main", "vise", "townhall")).discret());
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
