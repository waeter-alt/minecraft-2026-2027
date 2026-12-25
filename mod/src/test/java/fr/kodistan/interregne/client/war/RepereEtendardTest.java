package fr.kodistan.interregne.client.war;

import fr.kodistan.interregne.client.tutorial.ZonesReservees;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The siege banner's marker keeps off the quest card, the assault's title and the counters (G9). */
class RepereEtendardTest
{
    private static final int[] AUTOUR = {14, 10, 14, 20};
    private static final int[] CARTE = {4, 32, 162, 100};
    private static final int[] TITRE = {145, 0, 335, 27};
    private static final int[] COMPTEURS = {393, 4, 475, 41};
    private static final int[] BARRE = {149, 220, 331, 270};
    private static final List<int[]> TOUT = List.of(CARTE, TITRE, COMPTEURS, BARRE);

    private static void libre(final int x, final int y)
    {
        final int[] p = ZonesReservees.place(x, y, AUTOUR, 480, 270, TOUT);
        assertTrue(ZonesReservees.libre(new int[] {p[0] - 14, p[1] - 10, p[0] + 14, p[1] + 20}, TOUT), x + ", " + y);
        assertTrue(p[0] >= 14 && p[0] <= 466 && p[1] >= 10 && p[1] <= 250, "à l'écran");
    }

    @Test
    void surAucunTexte()
    {
        libre(465, 14);
        libre(230, 14);
        libre(16, 78);
        libre(240, 246);
    }

    @Test
    void laOuIlTombeQuandRienNeGene()
    {
        assertArrayEquals(new int[] {300, 78}, ZonesReservees.place(300, 78, AUTOUR, 480, 270, TOUT));
    }
}
