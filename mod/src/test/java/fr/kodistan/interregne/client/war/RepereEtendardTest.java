package fr.kodistan.interregne.client.war;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** The siege banner's marker keeps off the quest card (G9). */
class RepereEtendardTest
{
    private static final List<int[]> CARTE = List.of(new int[] {4, 28, 144, 88});

    @Test
    void itGoesUnderTheCardOrBesideIt()
    {
        assertArrayEquals(new int[] {16, 100}, SiegeBannerFx.horsDe(CARTE, 16, 78, 14, 240), "sous la carte");
        assertArrayEquals(new int[] {160, 78}, SiegeBannerFx.horsDe(CARTE, 16, 78, 14, 110), "à droite, faute de place dessous");
        assertArrayEquals(new int[] {300, 78}, SiegeBannerFx.horsDe(CARTE, 300, 78, 14, 240), "loin de la carte : inchangé");
    }
}
