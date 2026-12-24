package fr.kodistan.interregne.pvp;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VueAerienneTest
{
    @Test
    void monstersLeaveAloneWhoPlacesABuildingInPeace()
    {
        assertTrue(VueAerienne.regle(0, Long.MAX_VALUE, 0, false));
        assertTrue(VueAerienne.regle(VueAerienne.SILENCE, VueAerienne.APRES_COUP, VueAerienne.DERIVE, false));
    }

    @Test
    void theViewIsNoWayOutOfAFightNorOfAWar()
    {
        assertFalse(VueAerienne.regle(0, VueAerienne.APRES_COUP - 1, 0, false), "coup récent");
        assertFalse(VueAerienne.regle(0, Long.MAX_VALUE, 0, true), "guerre");
        assertFalse(VueAerienne.regle(0, Long.MAX_VALUE, VueAerienne.DERIVE + 0.1, false), "le joueur se déplace");
        assertFalse(VueAerienne.regle(VueAerienne.SILENCE + 1, Long.MAX_VALUE, 0, false), "vue refermée");
    }
}
