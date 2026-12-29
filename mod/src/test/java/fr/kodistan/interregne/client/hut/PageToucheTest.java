package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import fr.kodistan.interregne.tutorial.Parcours;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PageToucheTest
{
    private static PageTouche page(final String id, final boolean guerre, final boolean autreVille)
    {
        final Parcours.Objectif o = Parcours.byId(id);
        return PageTouche.de(o, o.taches().isEmpty() ? null : o.taches().get(0), null, guerre, false, autreVille);
    }

    @Test
    void laPageDeLEtape()
    {
        assertEquals(PageTouche.MEMBRES, page(Parcours.BINOME, false, true));
        assertEquals(PageTouche.INTENDANCE, page(Parcours.DOLEANCES, false, true));
        assertEquals(PageTouche.DIPLOMATIE, page(Parcours.DEFENSE, false, false));
        assertEquals(PageTouche.DIPLOMATIE, page(Parcours.VENGEANCE, false, false));
        assertEquals(PageTouche.ENSEMBLE, page(Parcours.DIRIGER, false, true));
        assertEquals(PageTouche.ENSEMBLE, page(Parcours.STOCK, false, false));
    }

    /** « Recrute 3 soldats » opened the hub, where nothing speaks of soldiers (G12); the messenger may ask for one too. */
    @Test
    void lesSoldatsSontALAcademie()
    {
        final Parcours.Objectif garnison = Parcours.byId(Parcours.GARNISON);
        assertEquals(PageTouche.BATIMENT, PageTouche.de(garnison, garnison.taches().get(garnison.taches().size() - 1), "combatacademy", false, false, false));
        final Parcours.Objectif defense = Parcours.byId(Parcours.DEFENSE);
        assertEquals(PageTouche.BATIMENT, PageTouche.de(defense, defense.taches().get(0), "combatacademy", false, false, false));
        assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(garnison, garnison.taches().get(0), "combatacademy", true, false, false));
    }

    /** « Récolte les caisses » opened the town hall (verif3, 180). */
    @Test
    void lesCaissesSontAuDepot()
    {
        final Parcours.Objectif caisses = Parcours.byId(Parcours.CAISSES);
        assertEquals(PageTouche.BATIMENT, PageTouche.de(caisses, caisses.taches().get(1), "depot_regional", false, false, false));
        final Parcours.Objectif defense = Parcours.byId(Parcours.DEFENSE);
        for (final String pasUnBatiment : new String[] {"townhall", Cartes.MESSAGER, Cartes.RIVALE})
        {
            assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(defense, defense.taches().get(0), pasUnBatiment, false, false, false), pasUnBatiment);
        }
    }

    @Test
    void horsTutoLaDiplomatieSaufSansAutreVille()
    {
        assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(null, null, null, false, false, true));
        assertEquals(PageTouche.ENSEMBLE, PageTouche.de(null, null, null, false, false, false));
        assertEquals(PageTouche.DIPLOMATIE, page(Parcours.FIN, false, true));
        assertEquals(PageTouche.ENSEMBLE, page(Parcours.RELAIS, false, false));
    }

    @Test
    void enGuerreToujoursLaDiplomatie()
    {
        assertEquals(PageTouche.DIPLOMATIE, page(Parcours.STOCK, true, true));
        assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(null, null, null, true, false, false));
    }

    /** « Appuie sur G pour le soigner. »: the key keeps the banner's word, tutorial or not; a war comes first. */
    @Test
    void uneDemandePasseAvantLaPageDuTuto()
    {
        final Parcours.Objectif binome = Parcours.byId(Parcours.BINOME);
        assertEquals(PageTouche.INTENDANCE, PageTouche.de(binome, binome.taches().get(0), null, false, true, true));
        final Parcours.Objectif garnison = Parcours.byId(Parcours.GARNISON);
        assertEquals(PageTouche.INTENDANCE, PageTouche.de(garnison, garnison.taches().get(0), "combatacademy", false, true, false));
        assertEquals(PageTouche.INTENDANCE, PageTouche.de(null, null, null, false, true, true));
        assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(null, null, null, true, true, true));
        assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(binome, binome.taches().get(0), null, true, true, true));
    }

    @Test
    void laGuerreDuTutoGardeSesPages()
    {
        final Parcours.Objectif defense = Parcours.byId(Parcours.DEFENSE);
        assertEquals(PageTouche.BATIMENT, PageTouche.de(defense, defense.taches().get(0), "combatacademy", false, true, false));
        assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(defense, defense.taches().get(0), null, false, true, false));
    }
}
