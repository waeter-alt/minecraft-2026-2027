package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Close or far: the arrow on the hut block, or above the roof (conception 2.8).
 */
class ArrowAimTest
{
    @Test
    void insideTheTownHallIsNear()
    {
        // Capture 22: the player in the building, a few blocks from the hut block, under its roof
        assertTrue(ArrowAim.near(3, -1, 2, true));
    }

    @Test
    void besideTheHutInTheOpenIsNear()
    {
        assertTrue(ArrowAim.near(10, 0, 0, false));
        assertTrue(ArrowAim.near(6, -6, 8, false));
    }

    @Test
    void farInTheOpenIsFar()
    {
        assertFalse(ArrowAim.near(10.5, 0, 0, false));
        assertFalse(ArrowAim.near(8, 0, 8, false));
        assertFalse(ArrowAim.near(40, 2, -30, false));
    }

    @Test
    void tooHighOrLowInTheOpenIsFar()
    {
        // On a hill or a tower above the hut: the roof is between, the arrow stays above it
        assertFalse(ArrowAim.near(2, -6.5, 2, false));
        assertFalse(ArrowAim.near(0, 9, 0, false));
    }

    @Test
    void underARoofReachesFurther()
    {
        // A big building: from its far end, still the hut block, whatever the floor
        assertTrue(ArrowAim.near(12, 0, 9, true));
        assertTrue(ArrowAim.near(0, -10, 16, true));
        assertFalse(ArrowAim.near(12, 0, 11, true));
    }

    @Test
    void underAnotherRoofFarAwayIsFar()
    {
        // In a neighbour's house 30 blocks away: the arrow stays above the target's roof
        assertFalse(ArrowAim.near(30, 0, 0, true));
    }

    @Test
    void onTheHutBlockIsNear()
    {
        assertTrue(ArrowAim.near(0, 0, 0, false));
        assertTrue(ArrowAim.near(0, 0, 0, true));
    }

    @Test
    void distanceAuBordArrondieEtStable()
    {
        final net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(0, 0, 0, 10, 8, 10);
        // Against the wall, not 16 blocks to the arrow over the roof (naif-2, 092)
        org.junit.jupiter.api.Assertions.assertEquals(0, ArrowAim.arrondi(ArrowAim.bord(box, new net.minecraft.world.phys.Vec3(5, 0, 5))));
        org.junit.jupiter.api.Assertions.assertEquals(3, ArrowAim.arrondi(ArrowAim.bord(box, new net.minecraft.world.phys.Vec3(13.2, 0, 5))));
        org.junit.jupiter.api.Assertions.assertEquals(45, ArrowAim.arrondi(ArrowAim.bord(box, new net.minecraft.world.phys.Vec3(56.4, 0, 5))));
        org.junit.jupiter.api.Assertions.assertEquals(45, ArrowAim.arrondi(ArrowAim.bord(box, new net.minecraft.world.phys.Vec3(57.2, 0, 5))));
    }

    @Test
    void jamaisPlusHauteQuUnCinquiemeDeLEcran()
    {
        // 3 blocks at 3 blocks with a 70 degrees view: scale under a third
        final float scale = ArrowAim.plafond(3, 70, 3f);
        final double part = 3 * scale / (2 * 3 * Math.tan(Math.toRadians(35)));
        org.junit.jupiter.api.Assertions.assertEquals(0.2, part, 1e-6);
        assertTrue(ArrowAim.plafond(56, 70, 3f) > 56 / 16f, "de loin, la taille voulue passe");
    }
}
