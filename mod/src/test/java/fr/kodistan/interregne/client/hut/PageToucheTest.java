package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.tutorial.Parcours;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PageToucheTest
{
    private static PageTouche page(final String id, final boolean guerre, final boolean autreVille)
    {
        final Parcours.Objectif o = Parcours.byId(id);
        return PageTouche.de(o, o.taches().isEmpty() ? null : o.taches().get(0), guerre, autreVille);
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

    @Test
    void horsTutoLaDiplomatieSaufSansAutreVille()
    {
        assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(null, null, false, true));
        assertEquals(PageTouche.ENSEMBLE, PageTouche.de(null, null, false, false));
        assertEquals(PageTouche.DIPLOMATIE, page(Parcours.FIN, false, true));
        assertEquals(PageTouche.ENSEMBLE, page(Parcours.RELAIS, false, false));
    }

    @Test
    void enGuerreToujoursLaDiplomatie()
    {
        assertEquals(PageTouche.DIPLOMATIE, page(Parcours.STOCK, true, true));
        assertEquals(PageTouche.DIPLOMATIE, PageTouche.de(null, null, true, false));
    }
}
