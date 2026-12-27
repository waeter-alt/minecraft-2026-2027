package fr.kodistan.interregne.client.tutorial.consigne;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When the change of task plays (tuto-interface P5, P6, 8.2, 8.7): paid or not, after the banners, never over a window, one
 * sequence for several payments, success → visit → task for the gold.
 */
class ConsigneSuiteTest
{
    private static Consigne c(final String texte, final boolean attente)
    {
        return new Consigne(texte, "Une raison.", null, null, null, List.of(), null, null, null, "Vers le niveau 2", 0, 7, attente, false);
    }

    private static final Consigne ENTREPOT = c("Construis un entrepôt", false);
    private static final Consigne CHANTIER = c("Entrepôt en chantier…", true);
    private static final Consigne OUVRIR = c("Ouvre ton entrepôt", false);
    private static final Consigne BINOME = c("Invite ton binôme", false);

    private static ConsigneSuite posee(final Consigne c)
    {
        final ConsigneSuite s = new ConsigneSuite();
        s.poser();
        assertEquals(c, s.image(0, c, true, false, "or").carte());
        return s;
    }

    @Test
    void laMemeConsigneResteSurLaCarteCompteurOuRaisonChanges()
    {
        final ConsigneSuite s = posee(ENTREPOT);
        final Consigne sansRaison = new Consigne("Construis un entrepôt", null, null, null, new Consigne.Compteur(1, 2), List.of(), null, null, null, "x", 0, 7, false, false);
        final ConsigneSuite.Vue vue = s.image(100, sansRaison, true, false, "or");
        assertEquals(sansRaison, vue.carte());
        assertNull(vue.sequence());
        assertTrue(vue.sons().isEmpty());
        assertFalse(s.occupe());
    }

    /** « Tutoriel terminé » on the big banner, then again on the plate (verif3, 436-437). */
    @Test
    void laCarteDeFinNEstPasAnnoncee()
    {
        final Consigne fin = new Consigne("Tutoriel terminé", null, null, null, null, List.of(new Consigne.Pas("Vise le niveau 3", Consigne.Etat.IDEE)), null, null, null, "", 0, 0,
          false, false);
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("vengeance", "Prends son hôtel de ville", "");
        // The big banner first
        final ConsigneSuite.Vue attente = s.image(1000, fin, false, false, "or");
        assertNull(attente.carte());
        assertNull(attente.sequence());
        final ConsigneSuite.Vue succes = s.image(5000, fin, true, false, "or");
        assertEquals("Prends son hôtel de ville", succes.sequence().reussite());
        assertNull(succes.sequence().nouvelle());
        assertEquals(fin, s.image(5000 + Changement.duree(succes.sequence()), fin, true, false, "or").carte());
        // Without a success to tell: hidden under the banner, then the card at its place
        final ConsigneSuite seule = posee(OUVRIR);
        assertNull(seule.image(1000, fin, false, false, "or").carte());
        final ConsigneSuite.Vue posee = seule.image(5000, fin, true, false, "or");
        assertEquals(fin, posee.carte());
        assertNull(posee.sequence());
    }

    @Test
    void uneLigneDAttentePrendLaPlaceSansEntree()
    {
        final ConsigneSuite s = posee(ENTREPOT);
        assertEquals(CHANTIER, s.image(100, CHANTIER, true, false, "or").carte());
        // The building done: the next task enters at the centre, nothing paid
        final ConsigneSuite.Vue entree = s.image(200, OUVRIR, true, false, "or");
        assertNotNull(entree.sequence());
        assertNull(entree.sequence().reussite());
        assertEquals(OUVRIR, entree.sequence().nouvelle());
        assertEquals(List.of(ConsigneSuite.Son.NOUVELLE), entree.sons());
        assertTrue(s.occupe());
        // Its time over, the card
        final long fin = 200 + Changement.duree(entree.sequence());
        assertNotNull(s.image(fin - 1, OUVRIR, true, false, "or").sequence());
        assertEquals(OUVRIR, s.image(fin, OUVRIR, true, false, "or").carte());
        assertFalse(s.occupe());
    }

    @Test
    void objectifPayeReussitePuisNouvelleConsigne()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("stock", "Ouvre ton entrepôt", "+10 Couronnes, pain et outils à l'entrepôt");
        assertTrue(s.occupe());
        final ConsigneSuite.Vue debut = s.image(1000, BINOME, true, false, "or");
        assertEquals("Ouvre ton entrepôt", debut.sequence().reussite());
        assertEquals("+10 Couronnes, pain et outils à l'entrepôt", debut.sequence().recompense());
        assertEquals(BINOME, debut.sequence().nouvelle());
        assertEquals(List.of(ConsigneSuite.Son.REUSSITE), debut.sons());
        assertTrue(s.image(1000 + Changement.REUSSITE_MS - 1, BINOME, true, false, "or").sons().isEmpty());
        assertEquals(List.of(ConsigneSuite.Son.NOUVELLE), s.image(1000 + Changement.REUSSITE_MS, BINOME, true, false, "or").sons());
        assertTrue(s.image(1000 + Changement.REUSSITE_MS + 50, BINOME, true, false, "or").sons().isEmpty());
        assertEquals(BINOME, s.image(1000 + Changement.duree(debut.sequence()), BINOME, true, false, "or").carte());
    }

    @Test
    void plusieursPaiementsUneSeuleSequenceRecompensesAdditionnees()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("loger", "Construis 5 habitations", "+15 Couronnes, +1 caisse de bois");
        s.reussite("nourrir", "Construis le restaurant", "+15 Couronnes, +1 caisse de pierre");
        final ConsigneSuite.Vue vue = s.image(0, BINOME, true, false, "or");
        assertEquals("Construis le restaurant", vue.sequence().reussite());
        assertEquals("+30 Couronnes, +1 caisse de bois, +1 caisse de pierre", vue.sequence().recompense());
        assertEquals("+35 Couronnes, +3 caisses de bois, +2 caisses de pierre, pain et outils à l'entrepôt",
          ConsigneSuite.additionner(List.of("+15 Couronnes, +1 caisse de bois", "+20 Couronnes, +2 caisses de bois, +2 caisses de pierre", "pain et outils à l'entrepôt", "")));
        assertEquals("", ConsigneSuite.additionner(List.of("", "")));
    }

    @Test
    void attendLesBandeauxEtLaFermetureDeLaFenetre()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("stock", "Ouvre ton entrepôt", "+10 Couronnes");
        // A banner holds the top: nothing drawn, neither the old card
        final ConsigneSuite.Vue attente = s.image(0, BINOME, false, false, "or");
        assertNull(attente.carte());
        assertNull(attente.sequence());
        assertTrue(s.occupe());
        assertEquals(0, s.image(5000, BINOME, true, false, "or").t());
        assertEquals(700, s.image(5700, BINOME, true, false, "or").t());
        // A window opens over it before the success was seen: it starts again from the beginning once closed
        s.ecran();
        assertTrue(s.occupe());
        final ConsigneSuite.Vue reprise = s.image(60_000, BINOME, true, false, "or");
        assertEquals(0, reprise.t());
        assertEquals("Ouvre ton entrepôt", reprise.sequence().reussite());
    }

    /** naif-1b, 045, 052, 092, 100: each closing of a window played the success before last again, then the new one. */
    @Test
    void unSuccesDejaVuNEstJamaisRejoue()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("stock", "Ouvre ton entrepôt", "+10 Couronnes");
        s.image(0, BINOME, true, false, "or");
        s.image(ConsigneSuite.VUE_MS, BINOME, true, false, "or");
        // The wand opened during the success: seen, and the task not read yet
        s.ecran();
        assertFalse(s.occupe());
        // The next objective is paid in the window: its success alone at the closing, then the task of the moment
        s.reussite("loger", "Construis 5 habitations", "+15 Couronnes");
        final ConsigneSuite.Vue vue = s.image(60_000, ENTREPOT, true, false, "or");
        assertEquals("Construis 5 habitations", vue.sequence().reussite());
        assertEquals("+15 Couronnes", vue.sequence().recompense());
        assertEquals(ENTREPOT, vue.sequence().nouvelle());
        assertEquals(0, vue.t());
    }

    @Test
    void apresUneFenetreLaConsigneNonLueEntreSeuleLaLueSePose()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("stock", "Ouvre ton entrepôt", "+10 Couronnes");
        s.image(0, BINOME, true, false, "or");
        s.image(Changement.REUSSITE_MS + ConsigneSuite.LUE_MS - 1, BINOME, true, false, "or");
        s.ecran();
        // Not read: its entry alone, without the success
        final ConsigneSuite.Vue entree = s.image(60_000, BINOME, true, false, "or");
        assertNull(entree.sequence().reussite());
        assertEquals(BINOME, entree.sequence().nouvelle());
        s.image(60_000 + ConsigneSuite.LUE_MS, BINOME, true, false, "or");
        s.ecran();
        // Read: the card, no second entry
        final ConsigneSuite.Vue carte = s.image(120_000, BINOME, true, false, "or");
        assertNull(carte.sequence());
        assertEquals(BINOME, carte.carte());
    }

    @Test
    void unPaiementPendantLAnnoncePrendLaPlaqueToutDeSuite()
    {
        final ConsigneSuite s = posee(ENTREPOT);
        s.image(0, OUVRIR, true, false, "or");
        s.reussite("stock", "Ouvre ton entrepôt", "+10 Couronnes");
        final ConsigneSuite.Vue vue = s.image(500, BINOME, true, false, "or");
        assertEquals("Ouvre ton entrepôt", vue.sequence().reussite());
        assertEquals(BINOME, vue.sequence().nouvelle());
        assertEquals(0, vue.t());
    }

    @Test
    void orReussitePuisVisitePuisConsigne()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("or", "Ramasse l'or de la mine", "+15 Couronnes");
        final ConsigneSuite.Vue reussite = s.image(0, BINOME, true, true, "or");
        assertNull(reussite.sequence().nouvelle());
        final long fin = Changement.duree(reussite.sequence());
        // The success over: the top is free for the visit, nothing is drawn while it is awaited
        final ConsigneSuite.Vue apres = s.image(fin, BINOME, true, true, "or");
        // Never an empty screen while the visit is awaited: the card, without its entry
        assertEquals(BINOME, apres.carte());
        assertNull(apres.sequence());
        assertFalse(s.occupe());
        // The visit seen: the task enters at the centre
        final ConsigneSuite.Vue entree = s.image(fin + 20_000, BINOME, true, false, "or");
        assertEquals(BINOME, entree.sequence().nouvelle());
        assertNull(entree.sequence().reussite());
    }

    @Test
    void laVisiteQuiNeVientPasNeRetientPasLaConsigne()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("or", "Ramasse l'or de la mine", "+15 Couronnes");
        final long fin = Changement.duree(s.image(0, BINOME, true, true, "or").sequence());
        assertNull(s.image(fin, BINOME, true, true, "or").sequence());
        assertNotNull(s.image(fin + ConsigneSuite.VISITE_MS, BINOME, true, true, "or").sequence());
    }

    /** Only the pause of the objective paid is waited for, not another one still to come. */
    @Test
    void laPauseLueLibereLaConsigneMemeSiDAutresRestent()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("caisses", "Récolte les caisses", "+10 Couronnes");
        final long fin = Changement.duree(s.image(0, BINOME, true, java.util.Set.of("caisses", "ameliorer")).sequence());
        assertNull(s.image(fin, BINOME, true, java.util.Set.of("caisses", "ameliorer")).sequence());
        assertEquals(BINOME, s.image(fin + 100, BINOME, true, java.util.Set.of("ameliorer")).sequence().nouvelle());
        // An objective without a pause: success and new task in one go
        final ConsigneSuite autre = posee(OUVRIR);
        autre.reussite("nourrir", "Construis le restaurant", "+15 Couronnes");
        assertEquals(BINOME, autre.image(0, BINOME, true, java.util.Set.of("caisses", "ameliorer")).sequence().nouvelle());
    }

    /** A « … est malade » banner longer than the wait: the pause still comes first. */
    @Test
    void unBandeauQuiRetardeLaPauseRetientAussiLaConsigne()
    {
        final ConsigneSuite s = posee(OUVRIR);
        s.reussite("ameliorer", "Améliore une habitation", "+10 Couronnes");
        final java.util.Set<String> pauses = java.util.Set.of("ameliorer");
        final long fin = Changement.duree(s.image(0, BINOME, true, pauses).sequence());
        assertNull(s.image(fin, BINOME, true, pauses).sequence());
        final long bandeau = fin + ConsigneSuite.VISITE_MS + 2000;
        s.retenir(bandeau);
        assertNull(s.image(bandeau, BINOME, true, pauses).sequence());
        assertNull(s.image(bandeau + 1000, BINOME, true, pauses).sequence());
        // The pause read: the task is announced
        assertEquals(BINOME, s.image(bandeau + 1100, BINOME, true, java.util.Set.of()).sequence().nouvelle());
    }

    @Test
    void uneConsigneQuiChangePendantLAnnonceALaSienne()
    {
        final ConsigneSuite s = posee(ENTREPOT);
        s.image(0, OUVRIR, true, false, "or");
        final ConsigneSuite.Vue autre = s.image(1000, BINOME, true, false, "or");
        assertEquals(BINOME, autre.sequence().nouvelle());
        assertEquals(0, autre.t());
    }

    @Test
    void sequenceSeuleSansConsigne()
    {
        final Changement.Sequence seule = new Changement.Sequence("Ouvre ton entrepôt", "+10 Couronnes", null);
        assertEquals(Changement.REUSSITE_MS + Changement.GLISSE_MS, Changement.duree(seule));
        assertEquals(4, Changement.plaque((t, g) -> t.length() * 6, new ConsigneMise.Place(388, 252, 0, 340), seule).length);
    }
}
