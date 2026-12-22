package fr.kodistan.interregne.zone;

import fr.kodistan.interregne.music.CityZone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DetecteurZoneTest
{
    private static final String DIM = "minecraft:overworld";
    /** City edge at x 100, domain's limit at x 400. */
    private static final CityZone CITE = CityZone.square(DIM, 0, 0, 100);
    private static final int EXCLUSION = 300;
    /** A horse at full gallop, blocks per tick. */
    private static final double GALOP = 0.7;

    private final DetecteurZone detecteur = new DetecteurZone();
    private double x;

    private ZoneImperiale a(final double versX)
    {
        x = versX;
        return detecteur.update(CITE, DIM, x, 0, EXCLUSION);
    }

    /** Rides there, a tick at a time, and counts the changes of zone on the way. */
    private int chevauche(final double versX)
    {
        int changements = 0;
        while (Math.abs(versX - x) > 1e-6)
        {
            final ZoneImperiale avant = detecteur.zone();
            a(x + Math.max(-GALOP, Math.min(GALOP, versX - x)));
            changements += detecteur.zone() == avant ? 0 : 1;
        }
        return changements;
    }

    private void attend(final int ticks)
    {
        for (int i = 0; i < ticks; i++)
        {
            a(x);
        }
    }

    @Test
    void laPremierePositionCompteToutDeSuite()
    {
        assertEquals(ZoneImperiale.DOMAINE, a(250), "connexion dans le Domaine");
        detecteur.reset();
        assertEquals(ZoneImperiale.CITE, a(0));
        detecteur.reset();
        assertEquals(ZoneImperiale.VASTE_MONDE, a(1000));
    }

    @Test
    void unTrajetCompletChangeUneFoisParLimite()
    {
        a(0);
        assertEquals(1, chevauche(250));
        assertEquals(ZoneImperiale.DOMAINE, detecteur.zone());
        assertEquals(1, chevauche(500));
        assertEquals(ZoneImperiale.VASTE_MONDE, detecteur.zone());
        assertEquals(1, chevauche(250));
        assertEquals(ZoneImperiale.DOMAINE, detecteur.zone());
        assertEquals(1, chevauche(0));
        assertEquals(ZoneImperiale.CITE, detecteur.zone());
    }

    @Test
    void longerLaLimiteDuDomaineNeChangeRien()
    {
        a(250);
        chevauche(395);
        int changements = 0;
        for (int i = 0; i < 20; i++)
        {
            changements += chevauche(i % 2 == 0 ? 400 + DetecteurZone.MARGE_DOMAINE - 1 : 385);
        }
        assertEquals(0, changements, "au galop, 20 traversées de la limite");
        // from outside too: a short step in and out again is not an entry
        chevauche(500);
        attend(DetecteurZone.DELAI_DOMAINE);
        changements = 0;
        for (int i = 0; i < 20; i++)
        {
            changements += chevauche(i % 2 == 0 ? 395 : 410);
        }
        assertEquals(0, changements);
    }

    @Test
    void laLimiteFranchiePourDeBonCompteApresLeDelai()
    {
        a(250);
        chevauche(400 + DetecteurZone.MARGE_DOMAINE);
        attend(200);
        assertEquals(ZoneImperiale.DOMAINE, detecteur.zone(), "dans la marge, on reste dans le Domaine");
        a(x + 1);
        attend(DetecteurZone.DELAI_DOMAINE - 2);
        assertEquals(ZoneImperiale.DOMAINE, detecteur.zone());
        attend(1);
        assertEquals(ZoneImperiale.VASTE_MONDE, detecteur.zone());
    }

    @Test
    void laCiteSEntreToutDeSuiteEtSeQuitteAvecUneMarge()
    {
        a(115);
        assertEquals(ZoneImperiale.DOMAINE, detecteur.zone());
        assertEquals(ZoneImperiale.CITE, a(100), "au bord même");
        a(100 + CityZone.HYSTERESIS);
        attend(200);
        assertEquals(ZoneImperiale.CITE, detecteur.zone());
        a(100 + CityZone.HYSTERESIS + 1);
        attend(DetecteurZone.DELAI_CITE - 2);
        assertEquals(ZoneImperiale.CITE, detecteur.zone());
        attend(1);
        assertEquals(ZoneImperiale.DOMAINE, detecteur.zone());
    }

    @Test
    void uneTeleportationOuUneDimensionCompteToutDeSuite()
    {
        a(0);
        assertEquals(ZoneImperiale.VASTE_MONDE, a(5000));
        assertEquals(ZoneImperiale.DOMAINE, a(399));
        assertEquals(ZoneImperiale.VASTE_MONDE, a(416), "sauté juste derrière la limite : pas de marge pour qui n'y a pas marché");
        assertEquals(ZoneImperiale.CITE, a(0));
        assertEquals(ZoneImperiale.AUCUNE, detecteur.update(CITE, "minecraft:the_nether", 0, 0, EXCLUSION));
        assertEquals(ZoneImperiale.CITE, a(0));
    }

    @Test
    void sansCiteOuSansExclusionPasDeDomaine()
    {
        assertEquals(ZoneImperiale.AUCUNE, detecteur.update(null, DIM, 0, 0, EXCLUSION));
        assertEquals(ZoneImperiale.VASTE_MONDE, detecteur.update(CITE, DIM, 150, 0, 0));
        assertTrue(ZoneImperiale.AUCUNE.nom().isEmpty());
    }
}
