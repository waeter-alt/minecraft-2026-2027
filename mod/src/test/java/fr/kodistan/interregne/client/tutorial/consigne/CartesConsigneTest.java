package fr.kodistan.interregne.client.tutorial.consigne;

import fr.kodistan.interregne.client.dev.MaquetteCarte;
import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mesure;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mise;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Place;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Style;
import fr.kodistan.interregne.tutorial.Parcours;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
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
 * The task the HUD writes for each state of the course (tuto-interface, table {@code consignes.md}): one line of the table,
 * one case here. Pure: no Minecraft. Also: every one of these tasks holds on the card at every screen.
 */
class CartesConsigneTest
{
    private static final class E
    {
        final Map<String, List<Integer>> batiments = new HashMap<>();
        final Set<String> actions = new HashSet<>();
        final Set<String> ouverts = new HashSet<>();
        final Set<String> payes = new HashSet<>();
        final Map<String, String> faits = new HashMap<>();
        String dernier;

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

        E paye(final String... ids)
        {
            payes.addAll(List.of(ids));
            return this;
        }

        E fait(final String cle, final String valeur)
        {
            faits.put(cle, valeur);
            return this;
        }

        E suit(final String id)
        {
            dernier = id;
            return this;
        }

        Contexte ctx(final boolean ville)
        {
            return Contexte.de(new Parcours.Etat(batiments, actions, ouverts, payes, Set.of(), false, false), dernier, ville).avecFaits(faits);
        }

        Consigne consigne()
        {
            return consigne(true);
        }

        Consigne consigne(final boolean ville)
        {
            return Cartes.consigne(ctx(ville), CartesConsigneTest::categorie, t -> new Consigne.Icone(null, "FUNDAMENTALS"));
        }
    }

    private static Cartes.Categorie categorie(final String type)
    {
        return switch (type)
        {
            case "chickenherder", "farmer" -> new Cartes.Categorie("Nourriture et cultures", "FOOD");
            case "barracks", "combatacademy", "guardtower" -> new Cartes.Categorie("Armée", "ARMY");
            case "lumberjack" -> new Cartes.Categorie("Bois et pierre", "WOOD");
            case "tavern" -> new Cartes.Categorie("Citoyens et services", "CITIZENS");
            default -> new Cartes.Categorie("Fondamentaux", "FUNDAMENTALS");
        };
    }

    /** Hall opened, warehouse built and opened. */
    private static E acte2()
    {
        return new E().bati("townhall", 1).ouvert("townhall").bati("warehouse", 1).ouvert("warehouse").paye(Parcours.FONDER, Parcours.DIRIGER, Parcours.STOCK);
    }

    /** Everything before the gold done: binôme, houses, path, terraforming when the course has it. */
    private static E avantOr()
    {
        return acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1).action(Parcours.CHEMIN).action("terrassement")
          .paye(Parcours.BINOME, Parcours.LOGER, Parcours.CHEMINS, "terraformation");
    }

    private static E niveau2()
    {
        return avantAmeliorer().bati("residence", 2, 1, 1, 1, 1).paye(Parcours.AMELIORER);
    }

    /** Level 2 just reached: a habitation to upgrade. */
    private static E avantAmeliorer()
    {
        return avantOr().bati("townhall", 2).bati("banque_regionale", 1).bati("mine_couronnes", 1).action(Parcours.FILONS).bati("chickenherder", 1).bati("cook", 1)
          .paye(Parcours.OR, Parcours.NOURRIR, Parcours.NIVEAU2, Parcours.CARTE).ouvert(Parcours.CARTE);
    }

    private static String ou(final Consigne c)
    {
        return c.ou() == null ? null : c.ou().texte();
    }

    private static String compteur(final Consigne c)
    {
        final Consigne.Compteur compteur = c.compteur() != null ? c.compteur() : c.compteurDePas();
        return compteur == null ? null : compteur.texte();
    }

    // --- Before the town ---

    @Test
    void sansVilleLaBaguetteEstDiteDansLaRaison()
    {
        final Consigne c = new E().consigne(false);
        assertEquals("Trouve où fonder ta ville", c.texte());
        assertEquals("Puis utilise le sceptre de bâtisseur de ton inventaire.", c.raison());
        assertEquals("L'endroit te plaît ? Sceptre en main, clic droit.", c.texteLong());
        assertEquals(Cartes.AMI, c.note());
        assertEquals(Cartes.CHAPITRE1, c.chapitre());
        assertEquals(2, c.total());
        assertEquals(0, c.faites());
        assertNull(c.ou());
    }

    /** R56: the moment to found, words of the validated mock-up; before it the card keeps leading him. */
    @Test
    void auMomentDeFonderPrendsTonSceptre()
    {
        final Consigne prendre = new E().fait(Cartes.SCEPTRE, Cartes.DANS_LA_BARRE).fait(Cartes.TERRAIN, "non").consigne(false);
        assertEquals("Fonde ta ville", prendre.texte());
        assertEquals("Prends ton sceptre.", prendre.raison());
        assertEquals("", prendre.chapitre());
        final Consigne enMain = new E().fait(Cartes.SCEPTRE, Cartes.EN_MAIN).consigne(false);
        assertEquals("Fonde ta ville", enMain.texte());
        assertEquals("Clic droit : le catalogue", enMain.raison());
        assertEquals("Sors de la cité", new E().fait(Cartes.SCEPTRE, Cartes.DANS_LA_BARRE).fait(Cartes.SORTIE, "480").fait("dansLesMurs", "oui").consigne(false).texte());
        assertEquals("Trouve où fonder ta ville", new E().fait(Cartes.SCEPTRE, Cartes.DANS_LA_BARRE).fait(Cartes.TERRAIN, "oui").consigne(false).texte());
        assertEquals("Nomme ta ville", new E().fait(Cartes.SCEPTRE, Cartes.EN_MAIN).fait("vise", "nom").consigne(false).texte());
    }

    @Test
    void chevalEnTroisPas()
    {
        final Consigne parler = new E().fait(Cartes.CHEVAL, "1").consigne(false);
        assertEquals("Parle au marchand", parler.texte());
        assertEquals("1/3", compteur(parler));
        assertEquals("Il te portera loin de la cité.", parler.raison());
        final Consigne choisir = new E().fait(Cartes.CHEVAL, "2").consigne(false);
        assertEquals("Choisis ton cheval", choisir.texte());
        assertEquals("2/3", compteur(choisir));
        final Consigne monter = new E().fait(Cartes.CHEVAL, "3").fait("sifflet", "P").consigne(false);
        assertEquals("Monte en selle", monter.texte());
        assertEquals("Siffle-le : touche P.", monter.raison());
        assertEquals("Clic droit sur ton cheval.", monter.texteLong());
    }

    @Test
    void sortieDeLaCiteDansLesMursPuisDansLAnneau()
    {
        final Consigne murs = new E().fait(Cartes.SORTIE, "480").fait("dansLesMurs", "oui").consigne(false);
        assertEquals("Sors de la cité", murs.texte());
        assertEquals(Cartes.SORTIE_RAISON, murs.raison());
        assertEquals("Sors par le pont-levis, au sud.", murs.texteLong());
        assertNull(murs.compteur());
        final Consigne anneau = new E().fait(Cartes.SORTIE, "120").fait("dansLesMurs", "non").consigne(false);
        assertEquals("Éloigne-toi de la cité", anneau.texte());
        assertEquals("120 blocs", compteur(anneau));
        assertEquals("Toutes les directions conviennent.", anneau.texteLong());
        assertEquals("Suis la flèche jusqu'au terrain dégagé.",
          new E().fait(Cartes.SORTIE, "120").fait("dansLesMurs", "non").fait(Cartes.TERRAIN, "oui").consigne(false).texteLong());
        // The arrow writes its own distance: « 3 blocs » beside « 135 blocs » (G3)
        assertNull(new E().fait(Cartes.SORTIE, "3").fait(Cartes.TERRAIN, "oui").consigne(false).compteur());
        assertEquals("Suis la flèche, ou fonde ici : sceptre en main, clic droit.", new E().fait(Cartes.TERRAIN, "oui").consigne(false).texteLong());
        assertEquals("1 bloc", compteur(new E().fait(Cartes.SORTIE, "1").consigne(false)));
    }

    /** He left his town: until the wait is over, the card neither sends him away nor points at the ground (verif11). */
    @Test
    void apresUnAbandonLaCarteDitDAttendre()
    {
        final Consigne c = new E().fait(Cartes.ATTENTE, "23 h 59").fait(Cartes.VOISINE, "640").fait(Cartes.TERRAIN, "oui").consigne(false);
        assertEquals("Attends avant de refonder", c.texte());
        assertEquals("Encore 23 h 59, car tu as quitté ta ville.", c.raison());
        assertNull(c.compteur());
    }

    /** Two players start at the same time: the second one's town must stand 900 blocks from the first one's. */
    @Test
    void presDUneAutreVilleLaCarteDitDeSEloigner()
    {
        final Consigne c = new E().fait(Cartes.VOISINE, "640").consigne(false);
        assertEquals("Éloigne-toi de la ville", c.texte());
        assertEquals("640 blocs", compteur(c));
        assertEquals("Trouve où fonder ta ville", new E().fait(Cartes.VOISINE, "20").fait(Cartes.TERRAIN, "oui").consigne(false).texte());
    }

    @Test
    void auFondDUnRavinDAbordRemonter()
    {
        final Consigne c = acte2().fait(Cartes.ENFONCE, "oui").consigne();
        assertEquals("Invite ton binôme", c.texte());
        assertEquals("Remonte d'abord : creuse un escalier.", c.raison());
        assertNull(c.texteLong());
    }

    @Test
    void horsEmpireEtNomDeLaVille()
    {
        final Consigne hors = new E().fait("horsEmpire", "oui").consigne(false);
        assertEquals("Reviens dans l'Empire", hors.texte());
        assertEquals("Tu ne peux pas fonder de ville ici.", hors.raison());
        final Consigne nom = new E().fait("vise", "nom").consigne(false);
        assertEquals("Nomme ta ville", nom.texte());
        assertEquals("Clic droit sur le bloc posé.", nom.texteLong());
    }

    // --- Act 1 ---

    @Test
    void hotelDeVilleEnChantierPuisAOuvrir()
    {
        final Consigne chantier = new E().bati("townhall", 0).consigne();
        assertEquals("Hôtel de ville en chantier…", chantier.texte());
        assertTrue(chantier.attente());
        assertNull(chantier.raison());
        final Consigne ouvrir = new E().bati("townhall", 1).paye(Parcours.FONDER).suit(Parcours.DIRIGER).fait("cible", "townhall").fait("distanceCible", "12").consigne();
        assertEquals("Ouvre ton hôtel de ville", ouvrir.texte());
        assertNull(ouvrir.raison());
        assertEquals("Sceptre en main, clic droit sur un mur.", ouvrir.texteLong());
        assertNull(ouvrir.ou());
        assertEquals("Hôtel de ville · 12 blocs", ouvrir.cible().texte());
        assertEquals(1, ouvrir.faites());
    }

    // --- Act 2 ---

    @Test
    void entrepotPosePuisChantierPuisOuvrir()
    {
        final E debut = new E().bati("townhall", 1).ouvert("townhall").paye(Parcours.FONDER, Parcours.DIRIGER);
        final Consigne poser = debut.consigne();
        assertEquals("Construis un entrepôt", poser.texte());
        assertEquals("1/2", compteur(poser));
        assertNull(poser.raison());
        assertEquals("Catalogue › Fondamentaux", ou(poser));
        assertEquals("Utilise le sceptre : clic droit.", poser.texteLong());
        assertEquals(Cartes.CHAPITRE2, poser.chapitre());
        assertFalse(poser.attente());

        final Consigne chantier = debut.bati("warehouse", 0).consigne();
        assertEquals("Entrepôt en chantier…", chantier.texte());
        assertTrue(chantier.attente());
        assertEquals("1/2", compteur(chantier));
        assertNull(chantier.raison());
        assertNull(chantier.ou());

        final Consigne ouvrir = debut.bati("warehouse", 1).fait("cible", "warehouse").fait("distanceCible", "20").consigne();
        assertEquals("Ouvre ton entrepôt", ouvrir.texte());
        assertEquals("2/2", compteur(ouvrir));
        assertEquals("Un cadeau t'attend.", ouvrir.raison());
        assertNull(ouvrir.ou());
        assertEquals("Suis la flèche, ou ouvre-le avec le sceptre.", ouvrir.texteLong());
    }

    @Test
    void horsDeSaVilleLaCarteNeProposePasLaBaguette()
    {
        final E dehors = new E().bati("townhall", 1).ouvert("townhall").paye(Parcours.FONDER, Parcours.DIRIGER).fait("horsDeSaVille", "oui")
          .fait("cible", "townhall").fait("distanceCible", "300");
        for (final Consigne c : List.of(dehors.consigne(), dehors.bati("warehouse", 1).fait("cible", "warehouse").consigne()))
        {
            assertEquals("Suis la flèche.", c.raison());
            assertNull(c.texteLong());
            assertNull(c.ou());
        }
    }

    @Test
    void binomeGardeSonOuMalgreLaFleche()
    {
        final Consigne c = acte2().fait("cible", "townhall").fait("distanceCible", "9").consigne();
        assertEquals("Invite ton binôme", c.texte());
        assertEquals("À deux, vous dirigez la même ville.", c.raison());
        assertEquals(Cartes.MEMBRES, ou(c));
        assertEquals("Seul ? Dis-le sur la page Membres.", c.texteLong());
        assertNull(compteur(c));
    }

    @Test
    void habitationsLaRaisonPartAuPremierProgres()
    {
        final E e = acte2().action(Parcours.INVITATION).paye(Parcours.BINOME);
        final Consigne zero = e.consigne();
        assertEquals("Construis 5 habitations", zero.texte());
        assertEquals("0/5", compteur(zero));
        assertNull(zero.raison());
        final Consigne deux = e.bati("residence", 0, 0).consigne();
        assertEquals("2/5", compteur(deux));
        assertNull(deux.raison());
        assertEquals("Pose-les où tu veux, l'une après l'autre.", deux.texteLong());
    }

    @Test
    void terraformationPuisChemin()
    {
        final E e = acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1).paye(Parcours.BINOME, Parcours.LOGER);
        final Consigne terra = e.consigne();
        assertEquals("Aplanis une zone", terra.texte());
        assertEquals("Carte « Terraformation ».", terra.raison());
        assertEquals("Catalogue › Aménagements", ou(terra));
        final Consigne chemin = e.action(Parcours.TERRASSEMENT).paye(Parcours.TERRAFORMATION).consigne();
        assertEquals("Trace un chemin", chemin.texte());
        assertEquals("Même court, il compte.", chemin.raison());
        assertEquals("Catalogue › Aménagements", ou(chemin));
        assertEquals("Deux clics au sol suffisent.", chemin.texteLong());
    }

    @Test
    void orBanqueMineChantierPuisRamasser()
    {
        final Consigne banque = avantOr().consigne();
        assertEquals("Construis la banque", banque.texte());
        assertEquals("1/3", compteur(banque));
        assertNull(banque.raison());
        assertEquals("Catalogue › Fondamentaux", ou(banque));

        final Consigne dabord = avantOr().bati("mine_couronnes", 0).consigne();
        assertEquals("Construis la banque", dabord.texte());
        assertEquals("Sans elle, impossible de ramasser les couronnes.", dabord.raison());

        final Consigne mine = avantOr().bati("banque_regionale", 1).consigne();
        assertEquals("Construis la mine", mine.texte());
        assertEquals("2/3", compteur(mine));
        assertNull(mine.raison());
        assertEquals("Catalogue › Fondamentaux", ou(mine));

        final Consigne chantier = avantOr().bati("banque_regionale", 1).bati("mine_couronnes", 0).consigne();
        assertEquals("Mine en chantier…", chantier.texte());
        assertTrue(chantier.attente());
        assertNull(compteur(chantier));
        assertEquals("Banque en chantier…", avantOr().bati("banque_regionale", 0).bati("mine_couronnes", 0).consigne().texte());

        final Consigne ramasser = avantOr().bati("banque_regionale", 1).bati("mine_couronnes", 1).fait("cible", "mine_couronnes").fait("distanceCible", "30").consigne();
        assertEquals("Ramasse les couronnes", ramasser.texte());
        assertEquals("3/3", compteur(ramasser));
        assertNull(ramasser.raison());
        assertEquals("Suis la flèche, ou ouvre-la avec le sceptre.", ramasser.texteLong());
        assertNull(ramasser.ou());
    }

    @Test
    void nourrirPoulaillerPuisRestaurant()
    {
        final E e = avantOr().bati("banque_regionale", 1).bati("mine_couronnes", 1).action(Parcours.FILONS).paye(Parcours.OR);
        final Consigne poulailler = e.consigne();
        assertEquals("Construis le poulailler", poulailler.texte());
        assertEquals("1/2", compteur(poulailler));
        assertNull(poulailler.raison());
        assertEquals("Catalogue › Nourriture et cultures", ou(poulailler));
        // Another placement does not wait for the first site
        final Consigne restaurant = e.bati("chickenherder", 0).consigne();
        assertEquals("Construis le restaurant", restaurant.texte());
        assertEquals("2/2", compteur(restaurant));
        assertNull(restaurant.raison());
        assertEquals("Catalogue › Fondamentaux", ou(restaurant));
        assertTrue(e.bati("cook", 0).consigne().texte().endsWith("en chantier…"));
    }

    @Test
    void ameliorerSeulementQuandBinomeCheminsEtOrSontFaits()
    {
        // Rich early: the binôme is still the task, and the chapter's last dot turns gold
        final Contexte riche = acte2().fait("peutAmeliorer", "oui").ctx(true);
        final Contexte suitNiveau2 = new Contexte(riche.etat(), Parcours.byId(Parcours.NIVEAU2), null, Set.of(), riche.faits(), false, true, Set.of());
        final Consigne c = Cartes.consigne(suitNiveau2, CartesConsigneTest::categorie, t -> null);
        assertEquals("Invite ton binôme", c.texte());
        assertTrue(c.pret());
        assertEquals(Parcours.BINOME, Cartes.suiviEffectif(Parcours.byId(Parcours.NIVEAU2), riche.etat()).id());

        // Binôme, paths and gold done: the upgrade, « Tu as tout ! » in its reason
        final E fait = avantOr().bati("banque_regionale", 1).bati("mine_couronnes", 1).action(Parcours.FILONS).paye(Parcours.OR).fait("peutAmeliorer", "oui");
        final Contexte pret = fait.ctx(true);
        final Contexte suit = new Contexte(pret.etat(), Parcours.byId(Parcours.NIVEAU2), null, Set.of(), pret.faits(), false, true, Set.of());
        final Consigne tout = Cartes.consigne(suit, CartesConsigneTest::categorie, t -> null);
        assertEquals("Améliore l'hôtel de ville", tout.texte());
        assertEquals("Tu as tout ! Débloque l'armée, le commerce, les murailles.", tout.raison());
        assertEquals(Cartes.AMELIORER, ou(tout));
        assertNull(tout.texteLong());
        assertFalse(tout.pret());

        final Consigne chantier = Cartes.consigne(suit.avecFait("chantierNiveau2", "oui"), CartesConsigneTest::categorie, t -> null);
        assertEquals("Niveau 2 en chantier…", chantier.texte());
        assertTrue(chantier.attente());
    }

    // --- Act 3 ---

    @Test
    void acte3CommenceParAmeliorerUneHabitation()
    {
        final E a = avantAmeliorer().fait("cible", "residence").fait("distanceCible", "20");
        final Consigne c = a.consigne();
        assertEquals("Améliore une habitation", c.texte());
        assertEquals("Un lit de plus !", c.raison());
        assertEquals("Suis la flèche, ou ouvre-la avec le sceptre.", c.texteLong());
        assertEquals("Habitation", c.cible().nom());
        assertNull(c.ou());
        assertEquals(Cartes.GRANDIR, c.chapitre());
        final Consigne chantier = avantAmeliorer().fait("chantierNiveau2", "oui").consigne();
        assertEquals("Niveau 2 en chantier…", chantier.texte());
        assertTrue(chantier.attente());
    }

    /** Right after level 2: the map, by the player's own key, or by the town hall alone when he left it none. */
    @Test
    void laCarteParSaToucheOuParLHotelDeVille()
    {
        final E e = avantOr().bati("townhall", 2).bati("banque_regionale", 1).bati("mine_couronnes", 1).action(Parcours.FILONS).bati("chickenherder", 1).bati("cook", 1)
          .paye(Parcours.OR, Parcours.NOURRIR, Parcours.NIVEAU2);
        final Consigne c = e.fait(Cartes.TOUCHE_CARTE, "M").consigne();
        assertEquals("Ouvre la carte", c.texte());
        assertEquals("[M] ou à l'hôtel de ville", ou(c));
        assertNull(c.raison());
    }

    @Test
    void acte3DoleanceGarnisonMuraillesCaissesDecoration()
    {
        final Consigne doleance = niveau2().consigne();
        assertEquals("Règle une doléance", doleance.texte());
        assertEquals("Un habitant est malade.", doleance.raison());
        assertEquals(Cartes.INTENDANCE, ou(doleance));
        assertEquals("Appuie sur G", ou(niveau2().fait(Cartes.TOUCHE_INTENDANCE, "G").consigne()));
        assertEquals(Cartes.GRANDIR, doleance.chapitre());
        assertEquals(7, doleance.total());

        final E g = niveau2().action(Parcours.SOIN).paye(Parcours.DOLEANCES);
        final Consigne caserne = g.consigne();
        assertEquals("Construis la caserne", caserne.texte());
        assertEquals("1/3", compteur(caserne));
        assertNull(caserne.raison());
        assertEquals("Catalogue › Armée", ou(caserne));
        final Consigne academie = g.bati("barracks", 1).consigne();
        assertEquals("Construis l'académie", academie.texte());
        assertNull(academie.raison());
        assertEquals("Catalogue › Armée", ou(academie));
        final Consigne recruter = g.bati("combatacademy", 1).fait("cible", "combatacademy").fait("distanceCible", "13").consigne();
        assertEquals("Recrute 3 soldats", recruter.texte());
        assertEquals("0/3", compteur(recruter));
        assertEquals("Les deux derniers sont offerts.", recruter.raison());
        assertEquals("Suis la flèche, ou ouvre-la avec le sceptre.", recruter.texteLong());
        final Consigne encore = g.action(Parcours.recrue(1)).consigne();
        assertEquals("1/3", compteur(encore));
        assertNull(encore.raison());

        final E m = g.action(Parcours.RECRUTEMENT).paye(Parcours.GARNISON);
        final Consigne muraille = m.consigne();
        assertEquals("Trace une muraille", muraille.texte());
        assertEquals("Offerte, quelle que soit sa taille : entoure toute ta ville.", muraille.raison());
        assertEquals("Catalogue › Murailles", ou(muraille));
        assertEquals(4, muraille.faites());

        final E d = m.action(Parcours.MURAILLE).paye(Parcours.MURAILLES);
        final Consigne depot = d.consigne();
        assertEquals("Construis le dépôt", depot.texte());
        assertNull(depot.raison());
        assertEquals("Catalogue › Fondamentaux", ou(depot));
        final Consigne enChantier = d.bati("depot_regional", 0).consigne();
        assertEquals("Dépôt en chantier…", enChantier.texte());
        assertEquals("1/2", compteur(enChantier));
        final Consigne recolter = d.bati("depot_regional", 1).consigne();
        assertEquals("Récolte les caisses", recolter.texte());
        assertNull(recolter.raison());

        final Consigne decoration = d.action(Parcours.RECOLTE).paye(Parcours.CAISSES).consigne();
        assertEquals("Construis une décoration", decoration.texte());
        assertEquals("Choisis celle qui te plaît.", decoration.raison());
        assertEquals("Catalogue › Décoration", ou(decoration));
    }

    private static E finAtteinte()
    {
        return guerre().action(Parcours.REPOUSSE).action(Parcours.GUERRE).action(Parcours.ASSAUT).action(Parcours.CONQUETE).paye(Parcours.DEFENSE, Parcours.VENGEANCE);
    }

    /** The five of act 3 done: the war act opens (tuto n°2). */
    private static E guerre()
    {
        return niveau2().action(Parcours.SOIN).action(Parcours.RECRUTEMENT).action(Parcours.MURAILLE).action(Parcours.RECOLTE).action(Parcours.DECORE)
          .bati("barracks", 1).bati("combatacademy", 1).bati("depot_regional", 1)
          .paye(Parcours.DOLEANCES, Parcours.GARNISON, Parcours.MURAILLES, Parcours.CAISSES, Parcours.DECORATION);
    }

    /** Each state of the war act, in order: the card's tasks to check. */
    private static List<Consigne> guerres()
    {
        final List<Consigne> c = new ArrayList<>();
        c.add(guerre().consigne());
        for (final int phase : new int[] {1, 2, 3})
        {
            c.add(guerre().fait(Cartes.RIVALE_NOM, "Sombreval").fait(Cartes.RIVALE_PHASE, Integer.toString(phase)).fait("cible", "townhall").fait("distanceCible", "40")
              .consigne());
        }
        final E vengeance = guerre().action(Parcours.REPOUSSE).paye(Parcours.DEFENSE).fait(Cartes.RIVALE_NOM, "Sombreval").fait(Cartes.RIVALE_PHASE, "4");
        c.add(vengeance.consigne());
        c.add(vengeance.action(Parcours.GUERRE).consigne());
        c.add(vengeance.action(Parcours.ASSAUT).fait("cible", Cartes.RIVALE).fait("distanceCible", "305").fait(Cartes.RELANCER, "non").consigne());
        c.add(vengeance.fait(Cartes.RELANCER, "oui").consigne());
        c.add(vengeance.fait(Cartes.RELANCER, "non").fait(Cartes.ATTENDU, "oui").consigne());
        return c;
    }

    @Test
    void guerreRepousserPuisSeVenger()
    {
        final List<Consigne> c = guerres();
        assertEquals(Cartes.CHAPITRE_GUERRE, c.get(0).chapitre());
        assertEquals(2, c.get(0).total());
        assertEquals("Repousse l'assaut", c.get(0).texte());
        assertEquals("Rentre dans ta ville.", c.get(0).texteLong());
        assertEquals("Parle au messager", c.get(1).texte());
        assertEquals("Sombreval l'envoie.", c.get(1).raison());
        assertEquals("Hôtel de ville", c.get(1).cible().nom());
        // Under way: no arrow, the fight is at home
        assertEquals("Repousse l'assaut", c.get(2).texte());
        assertNull(c.get(2).cible());
        // Lost: the town rises by itself, nothing to do
        assertEquals("Ta ville se relève…", c.get(3).texte());
        assertTrue(c.get(3).attente());
        assertNull(c.get(3).cible());

        assertEquals("Déclare la guerre", c.get(4).texte());
        assertEquals("Venge-toi de Sombreval.", c.get(4).raison());
        assertEquals(Cartes.DIPLOMATIE, ou(c.get(4)));
        assertEquals("1/3", compteur(c.get(4)));
        assertEquals(1, c.get(4).faites());
        assertEquals("Lance l'assaut", c.get(5).texte());
        assertEquals(Cartes.DIPLOMATIE, ou(c.get(5)));
        assertEquals("Prends son hôtel de ville", c.get(6).texte());
        assertEquals("Sombreval · 305 blocs", c.get(6).cible().texte());
        assertNull(c.get(6).ou());
        assertEquals("Relance l'assaut", c.get(7).texte());
        assertEquals("Prends son hôtel de ville", c.get(8).texte());
        assertEquals("Tes troupes t'attendent devant Sombreval.", c.get(8).raison());

        // The world arrow: home for the hub, nothing during its assault, the rival's town hall to take it
        assertEquals(Cartes.MESSAGER, Cartes.cibleGuerre(Parcours.REPOUSSE, 1, false));
        assertNull(Cartes.cibleGuerre(Parcours.REPOUSSE, 3, false));
        assertNull(Cartes.cibleGuerre(Parcours.REPOUSSE, 7, false));
        assertEquals("combatacademy", Cartes.cibleGuerre(Parcours.REPOUSSE, 6, false));
        assertNull(Cartes.cibleGuerre(Parcours.REPOUSSE, 2, false));
        assertEquals("townhall", Cartes.cibleGuerre(Parcours.GUERRE, 4, false));
        assertEquals(Cartes.RIVALE, Cartes.cibleGuerre(Parcours.CONQUETE, 4, false));
        assertEquals("townhall", Cartes.cibleGuerre(Parcours.CONQUETE, 4, true));
        assertEquals("Construis un entrepôt", Cartes.reussite(Parcours.byId(Parcours.STOCK)));
        assertEquals("Prends son hôtel de ville", Cartes.reussite(Parcours.byId(Parcours.VENGEANCE)));
    }

    /** The end card's state: nothing else open, the « À découvrir » ones built. */
    private static E toutFait()
    {
        return finAtteinte().bati("farmer", 1).bati("lumberjack", 1).bati("guardtower", 1).bati("tavern", 1).bati("relais_commercial", 1)
          .action(Parcours.ROUTE).action(Parcours.ACHAT_CAISSE).action(Parcours.VENTE_CAISSE).action(Parcours.VENTE_OBJET).paye(Parcours.FERME, Parcours.BUCHERON, Parcours.TOUR, Parcours.TAVERNE, Parcours.RELAIS, Parcours.ROUTE_IMPERIALE);
    }

    @Test
    void carteDeFinLeTitreAuDessusDesIdees()
    {
        final Consigne c = toutFait().consigne();
        assertEquals("Tutoriel terminé", c.texte());
        assertEquals(2, c.pas().size(), "sans autre ville, pas d'alliés à trouver");
        assertTrue(c.pas().stream().noneMatch(p -> p.texte().contains("alliés")));
        assertTrue(c.pas().stream().allMatch(p -> p.etat() == Consigne.Etat.IDEE));
        assertEquals("Trouve des alliés : touche G.", toutFait().fait(Cartes.TOUCHE_DIPLOMATIE, "G").fait(Cartes.AUTRE_VILLE, "oui").consigne().pas().get(1).texte());
        assertTrue(ConsigneMise.calculer(POLICE, Style.A, c, new Place(388, 252, 0, 347), false).blocs().stream().noneMatch(b -> b.genre() == ConsigneMise.Genre.PIED));
        assertEquals(Cartes.FIN_NOTE, c.note());
        assertEquals("Vise le niveau 3 : la cuisine.", c.pas().get(0).texte());
        assertEquals(Cartes.CUISINE, toutFait().bati("townhall", 3).consigne().pas().get(0).texte(), "le niveau 3 est atteint");
        assertEquals(4, toutFait().fait("classe", "non").fait(Cartes.AUTRE_VILLE, "oui").consigne().pas().size());
        // Seven lines at Duncan's scale 4, the class line included: title, four ideas, the note on two
        final Consigne classe = toutFait().fait("classe", "non").fait(Cartes.AUTRE_VILLE, "oui").consigne();
        int lignes = 0;
        for (final ConsigneMise.Bloc b : ConsigneMise.calculer(POLICE, Style.A, classe, new Place(388, 252, 0, 347), false).blocs())
        {
            lignes += b.genre() == ConsigneMise.Genre.PIED ? 0 : b.lignes().size();
        }
        assertEquals(7, lignes);
        // The title is the card's first block, the ideas come under it
        final Mise mise = ConsigneMise.calculer(POLICE, Style.A, c, new Place(388, 252, 0, 340), false);
        assertEquals(ConsigneMise.Genre.CONSIGNE, mise.blocs().get(0).genre());
        assertTrue(mise.blocs().get(0).y() < mise.bloc(ConsigneMise.Genre.IDEE).y());
    }

    @Test
    void facultatifs()
    {
        // The victory first ends the course; once read, the optional ones, the Relais and its road before the others (T7)
        assertEquals("Tutoriel terminé", finAtteinte().consigne().texte());
        assertEquals(Cartes.COMMERCE, finAtteinte().consigne().pas().get(0).texte(), "le commerce n'est pas encore essayé");
        final E e = finAtteinte().paye(Parcours.FIN);
        final Consigne relais = e.consigne();
        assertEquals("Construis un relais", relais.texte());
        assertEquals("Facultatif", relais.chapitre());
        assertTrue(ConsigneMise.calculer(POLICE, Style.A, relais, new Place(388, 252, 0, 347), false).blocs().stream()
          .anyMatch(b -> b.genre() == ConsigneMise.Genre.PIED && b.lignes().contains("Facultatif")), "écrit sur la carte, pas seulement su");
        assertEquals("Catalogue › Fondamentaux", ou(relais));
        final Consigne route = e.bati("relais_commercial", 1).consigne();
        assertEquals("Ouvre la route impériale", route.texte());
        assertEquals("Relais commercial › Empire", ou(route));
        final Consigne ferme = e.action(Parcours.ROUTE).action(Parcours.ACHAT_CAISSE).action(Parcours.VENTE_CAISSE).action(Parcours.VENTE_OBJET).consigne();
        assertEquals("Construis une ferme", ferme.texte());
        assertEquals(Cartes.DECOUVRIR, ferme.chapitre());
        assertEquals(0, ferme.total());
        assertEquals("Catalogue › Nourriture et cultures", ou(ferme));
        final Consigne tour = e.bati("farmer", 1).bati("lumberjack", 1).consigne();
        assertEquals("Construis une tour", tour.texte());
        assertEquals("Catalogue › Armée", ou(tour));
        assertEquals("Construis une taverne", e.bati("guardtower", 1).consigne().texte());
    }

    private static E commerce(final String... faites)
    {
        final E e = finAtteinte().paye(Parcours.FIN).bati("relais_commercial", 1).bati("depot_regional", 1).action(Parcours.ROUTE);
        List.of(faites).forEach(e::action);
        return e;
    }

    /** The three trades word for word, as the mock-ups VUE-achete, VUE-vends-caisse and VUE-vends-objet write them. */
    @Test
    void lesTroisEtapesDuRelais()
    {
        final Consigne achat = commerce().consigne();
        assertEquals("Achète une caisse", achat.texte());
        assertEquals("L'Empire t'offre la première.", achat.raison());
        assertEquals("Relais commercial › Empire", ou(achat));
        assertEquals("Facultatif", achat.chapitre());
        final Consigne caisse = commerce(Parcours.ACHAT_CAISSE).consigne();
        assertEquals("Vends une caisse", caisse.texte());
        assertNull(caisse.raison());
        assertEquals("Relais commercial › Empire", ou(caisse));
        final Consigne objet = commerce(Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE).consigne();
        assertEquals("Vends un objet", objet.texte());
        assertEquals("Choisis dans ton entrepôt.", objet.raison());
        assertEquals("Relais commercial › Ventes", ou(objet));
        assertEquals("Relais commercial", commerce().fait("cible", "relais_commercial").fait("distanceCible", "40").consigne().cible().nom());
    }

    /** What the step misses is written instead of it; the objective followed does not move, so the step comes back alone. */
    @Test
    void sansCaisseLaCarteMontreCommentEnAvoir()
    {
        final E vente = commerce(Parcours.ACHAT_CAISSE).fait(Cartes.SANS_CAISSE, "oui");
        final Consigne recolte = vente.consigne();
        assertEquals("Récolte les caisses", recolte.texte());
        assertNull(recolte.raison());
        assertEquals(Parcours.VENTE_CAISSE, vente.ctx(true).suivi().id());
        assertEquals("Vends une caisse", vente.fait(Cartes.SANS_CAISSE, "non").consigne().texte());
        // Buying needs no crate
        assertEquals("Achète une caisse", commerce().fait(Cartes.SANS_CAISSE, "oui").consigne().texte());

        final E sansDepot = commerce(Parcours.ACHAT_CAISSE).fait(Cartes.SANS_CAISSE, "oui");
        sansDepot.batiments.remove("depot_regional");
        assertEquals("Construis le dépôt", sansDepot.consigne().texte());
        final Consigne chantier = sansDepot.bati("depot_regional", 0).consigne();
        assertTrue(chantier.attente(), "le dépôt monte : rien à poser de plus");

        final E sansEntrepot = commerce();
        sansEntrepot.batiments.remove("warehouse");
        final Consigne entrepot = sansEntrepot.consigne();
        assertEquals("Construis un entrepôt", entrepot.texte());
        assertNull(entrepot.raison(), "la raison de l'étape ne vaut pas pour ce qui la remplace");
        final E sansRelais = commerce(Parcours.ACHAT_CAISSE);
        sansRelais.batiments.remove("relais_commercial");
        assertEquals("Construis un relais", sansRelais.consigne().texte());
    }

    // --- Every task of the table holds on the card ---

    /** The game font's advances, close enough to the real ones; bold adds a pixel a character. */
    private static final Mesure POLICE = (texte, gras) -> {
        int w = 0;
        for (final char ch : texte.toCharArray())
        {
            w += ("i!,.:;'|·".indexOf(ch) >= 0 ? 2 : "l`".indexOf(ch) >= 0 ? 3 : "It[] \u00A0îï".indexOf(ch) >= 0 ? 4 : "fk\"()*<>{}›".indexOf(ch) >= 0 ? 5
                    : "@~…⚒".indexOf(ch) >= 0 ? 8 : 6) + (gras ? 1 : 0);
        }
        return w;
    };

    @Test
    void chaqueConsigneTientSurLaCarteEtResteCourte()
    {
        final List<Consigne> toutes = new ArrayList<>();
        toutes.add(new E().consigne(false));
        for (final String etape : new String[] {"1", "2", "3"})
        {
            toutes.add(new E().fait(Cartes.CHEVAL, etape).consigne(false));
        }
        toutes.add(new E().fait(Cartes.SORTIE, "480").fait("dansLesMurs", "oui").consigne(false));
        toutes.add(new E().fait(Cartes.SORTIE, "2480").fait("dansLesMurs", "non").consigne(false));
        toutes.add(new E().fait(Cartes.VOISINE, "640").consigne(false));
        toutes.add(new E().fait("horsEmpire", "oui").consigne(false));
        toutes.add(new E().bati("townhall", 0).consigne());
        toutes.add(new E().bati("townhall", 1).paye(Parcours.FONDER).consigne());
        toutes.add(acte2().consigne());
        toutes.add(acte2().action(Parcours.INVITATION).paye(Parcours.BINOME).bati("residence", 0, 0).consigne());
        toutes.add(acte2().action(Parcours.INVITATION).bati("residence", 1, 1, 1, 1, 1).action(Parcours.CHEMIN).paye(Parcours.BINOME, Parcours.LOGER, Parcours.CHEMINS)
          .consigne());
        toutes.add(avantOr().consigne());
        toutes.add(avantOr().bati("mine_couronnes", 0).consigne());
        toutes.add(avantOr().bati("banque_regionale", 1).consigne());
        toutes.add(avantAmeliorer().fait("cible", "residence").fait("distanceCible", "20").consigne());
        toutes.add(niveau2().consigne());
        toutes.add(niveau2().action(Parcours.SOIN).paye(Parcours.DOLEANCES).bati("barracks", 1).consigne());
        toutes.add(niveau2().action(Parcours.SOIN).action(Parcours.RECRUTEMENT).paye(Parcours.DOLEANCES, Parcours.GARNISON).consigne());
        toutes.add(toutFait().fait("classe", "non").consigne());
        toutes.add(toutFait().consigne());
        // The longest « où » and the facultative ones
        toutes.add(avantOr().bati("banque_regionale", 1).bati("mine_couronnes", 1).action(Parcours.FILONS).paye(Parcours.OR).consigne());
        toutes.add(niveau2().action(Parcours.SOIN).action(Parcours.RECRUTEMENT).action(Parcours.MURAILLE).paye(Parcours.DOLEANCES, Parcours.GARNISON, Parcours.MURAILLES)
          .consigne());
        toutes.addAll(guerres());
        toutes.add(acte2().fait(Cartes.ENFONCE, "oui").consigne());
        toutes.add(new E().fait(Cartes.SORTIE, "480").fait("dansLesMurs", "non").fait(Cartes.TERRAIN, "oui").consigne(false));
        toutes.add(new E().fait(Cartes.TERRAIN, "oui").consigne(false));
        final E apresFin = finAtteinte().paye(Parcours.FIN);
        toutes.add(apresFin.consigne());
        toutes.add(apresFin.bati("farmer", 1).bati("lumberjack", 1).consigne());
        toutes.add(apresFin.bati("guardtower", 1).bati("tavern", 1).consigne());
        for (final String cible : new String[] {null, "relais_commercial"})
        {
            for (final E e : List.of(commerce(), commerce(Parcours.ACHAT_CAISSE), commerce(Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE)))
            {
                toutes.add((cible == null ? e : e.fait("cible", cible).fait("distanceCible", "120")).consigne());
            }
        }
        toutes.add(commerce(Parcours.ACHAT_CAISSE).fait(Cartes.SANS_CAISSE, "oui").fait("cible", "depot_regional").fait("distanceCible", "120").consigne());
        final List<String> ecarts = new ArrayList<>();
        for (final Consigne c : toutes)
        {
            assertNotNull(c);
            // 25 characters, the table's ceiling; « … en chantier… » lines are not orders
            if (!c.attente() && c.texte().length() > 25)
            {
                ecarts.add("consigne de plus de 25 caractères : " + c.texte());
            }
            for (final int[] ecran : new int[][] {{388, 252, 4}, {426, 240, 3}, {427, 240, 2}, {517, 337, 3}, {776, 505, 2}})
            {
                for (final boolean relance : new boolean[] {false, true})
                {
                    final Place place = new Place(ecran[0], ecran[1], 0, ecran[0] - (164 + ecran[2] - 1) / ecran[2]);
                    final Mise mise = ConsigneMise.calculer(POLICE, Style.A, c, place, relance);
                    for (final String each : ConsigneMise.controler(POLICE, mise, place, MaquetteCarte.lignesMax(Style.A, c, relance)))
                    {
                        ecarts.add(c.texte() + " à " + ecran[0] + "×" + ecran[1] + (relance ? " (relance)" : "") + " : " + each + " "
                                   + mise.blocs().stream().map(ConsigneMise.Bloc::lignes).toList());
                    }
                }
            }
        }
        assertEquals(List.of(), ecarts);
    }
}
