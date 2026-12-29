package fr.kodistan.interregne.client.hud;

import fr.kodistan.interregne.colony.AlerteGenre;
import fr.kodistan.interregne.network.AlertesPayload;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertesFileTest
{
    private static final int VILLE = 7;
    private final AlertesFile file = new AlertesFile();

    private static AlertesPayload etat(final boolean calme, final int malades, final int affames)
    {
        return new AlertesPayload(VILLE, calme, malades, affames, 0, malades + affames, null, 0);
    }

    @Test
    void leBandeauPuisLaPastille()
    {
        file.recevoir(etat(true, 1, 0).annoncer(AlerteGenre.MALADE, 1), 0);
        assertFalse(file.visible(0));
        assertTrue(file.avancer(10, VILLE, true));
        assertTrue(file.visible(10));
        assertEquals(0, file.pastille(VILLE, 1000), "the banner brings the figure");
        assertEquals(1, file.total(VILLE), "the key opens the Intendance at once");
        assertEquals(1, file.pastille(VILLE, 10 + AlertesFile.ARRIVEE_MS));
        assertFalse(file.avancer(10 + AlertesFile.VIE_MS + AlertesFile.VOL_MS, VILLE, true));
        assertFalse(file.visible(10 + AlertesFile.VIE_MS + AlertesFile.VOL_MS));
        assertEquals(1, file.pastille(VILLE, 20_000));
    }

    @Test
    void uneFournitureNAllumePasLaPastille()
    {
        // The page has rows, none of them sick, hungry or a tool
        file.recevoir(new AlertesPayload(VILLE, true, 0, 0, 0, 2, null, 0), 0);
        assertEquals(0, file.pastille(VILLE, 0));
        assertEquals(2, file.total(VILLE), "G still opens the Intendance");
    }

    @Test
    void maladeFaimEtOutilAllumentLaPastille()
    {
        file.recevoir(new AlertesPayload(VILLE, true, 1, 0, 0, 1, null, 0), 0);
        assertEquals(1, file.pastille(VILLE, 0));
        file.recevoir(new AlertesPayload(VILLE, true, 0, 1, 0, 1, null, 0), 0);
        assertEquals(1, file.pastille(VILLE, 0));
        file.recevoir(new AlertesPayload(VILLE, true, 0, 0, 1, 3, null, 0), 0);
        assertEquals(1, file.pastille(VILLE, 0));
    }

    @Test
    void regleEntreTempsRienNeSort()
    {
        file.recevoir(etat(true, 1, 0).annoncer(AlerteGenre.MALADE, 1), 0);
        assertFalse(file.avancer(100, VILLE, false));
        file.recevoir(etat(true, 0, 0), 5000);
        assertFalse(file.avancer(5100, VILLE, true));
        assertEquals(0, file.pastille(VILLE, 5100));
    }

    @Test
    void enPartieRegleLeNombreSuit()
    {
        file.recevoir(etat(true, 0, 3).annoncer(AlerteGenre.FAIM, 3), 0);
        file.recevoir(etat(true, 0, 1), 1000);
        assertTrue(file.avancer(1100, VILLE, true));
        assertEquals(1, file.courante().nombre());
    }

    @Test
    void unAssautRetientEtCoupe()
    {
        file.recevoir(etat(true, 1, 0).annoncer(AlerteGenre.MALADE, 1), 0);
        file.recevoir(etat(false, 1, 0), 10);
        assertFalse(file.avancer(20, VILLE, true));
        file.recevoir(etat(true, 1, 0), 60_000);
        assertTrue(file.avancer(60_010, VILLE, true));
        file.recevoir(etat(false, 1, 0), 60_500);
        assertFalse(file.avancer(60_510, VILLE, true));
        assertFalse(file.visible(60_510));
        file.recevoir(etat(true, 1, 0), 90_000);
        assertTrue(file.avancer(90_010, VILLE, true), "cut before it was read: it comes back");
    }

    @Test
    void uneFenetreLeFaitRevenirSaufDejaLu()
    {
        file.recevoir(etat(true, 1, 0).annoncer(AlerteGenre.MALADE, 1), 0);
        file.avancer(0, VILLE, true);
        file.interrompre(500);
        assertFalse(file.visible(500));
        assertTrue(file.avancer(3000, VILLE, true));
        file.interrompre(3000 + AlertesFile.VU_MS);
        assertFalse(file.avancer(9000, VILLE, true));
        assertEquals(1, file.pastille(VILLE, 9000));
    }

    @Test
    void lIntendanceOuverteToutEstVu()
    {
        file.recevoir(etat(true, 1, 1).annoncer(AlerteGenre.MALADE, 1), 0);
        file.recevoir(etat(true, 1, 1).annoncer(AlerteGenre.FAIM, 1), 0);
        file.avancer(0, VILLE, true);
        assertFalse(file.rien());
        file.vue();
        assertTrue(file.rien());
        assertFalse(file.avancer(1000, VILLE, true));
        assertEquals(2, file.pastille(VILLE, 1000));
    }

    @Test
    void uneAutreVilleNeDitRien()
    {
        file.recevoir(etat(true, 1, 0).annoncer(AlerteGenre.MALADE, 1), 0);
        assertFalse(file.avancer(10, -1, true), "the town is not known yet: it waits");
        assertFalse(file.avancer(20, VILLE + 1, true));
        assertEquals(0, file.pastille(VILLE + 1, 20));
        assertFalse(file.avancer(30, VILLE, true));
    }

    /**
     * Both queues full: the tutorial's waits only for a banner that shows, ours for the whole of the tutorial's queue. Each
     * empties, never two at once.
     */
    @Test
    void lesDeuxFilesPleinesSeVident()
    {
        file.recevoir(etat(true, 1, 1).annoncer(AlerteGenre.MALADE, 1), 0);
        file.recevoir(etat(true, 1, 1).annoncer(AlerteGenre.FAIM, 1), 0);
        int tuto = 0;
        int dits = 0;
        long finTuto = -1;
        int sortis = 0;
        for (long t = 0; t < 60_000; t += 16)
        {
            if (t == 0 || t == 14_000)
            {
                tuto += 2;
            }
            if (finTuto >= 0 && t >= finTuto)
            {
                finTuto = -1;
            }
            if (finTuto < 0 && tuto > 0 && !file.visible(t))
            {
                tuto--;
                dits++;
                finTuto = t + 3000;
            }
            if (file.avancer(t, VILLE, finTuto < 0 && tuto == 0))
            {
                sortis++;
            }
            assertFalse(finTuto >= 0 && file.visible(t), "two banners at " + t);
        }
        assertEquals(4, dits);
        assertEquals(2, sortis);
    }

    @Test
    void laPlace()
    {
        assertArrayEquals(new int[] {105, 8}, AlertesHud.place(427, 217, 32, 8, List.of(new int[] {350, 4, 422, 36})));
        assertArrayEquals(new int[] {105, 64}, AlertesHud.place(427, 217, 32, 8, List.of(new int[] {4, 6, 140, 60}, new int[] {350, 4, 422, 36})), "under the card");
        assertArrayEquals(new int[] {51, 40}, AlertesHud.place(320, 217, 32, 8, List.of(new int[] {243, 4, 316, 36})), "under the counters of a small screen");
    }
}
