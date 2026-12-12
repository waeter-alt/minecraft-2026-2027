package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bat's numbers (mod/docs/mode-pvp.md, 5.5): charge, knockback formula, throw direction and cap, target cone. */
class BatTest
{
    private static final double EPS = 1e-9;

    @Test
    void chargeFollowsTheBowAndIsFullAfterOneSecond()
    {
        assertEquals(0, BatKnockback.charge(0), EPS);
        assertEquals(0, BatKnockback.charge(-5), EPS);
        assertEquals((0.25 + 1) / 3, BatKnockback.charge(10), EPS);
        assertEquals(1, BatKnockback.charge(20), EPS);
        assertEquals(1, BatKnockback.charge(72_000), EPS);
        assertTrue(BatKnockback.charge(2) < BatKnockback.MIN_CHARGE, "un clic sec ne frappe pas");
        assertTrue(BatKnockback.charge(3) >= BatKnockback.MIN_CHARGE);
    }

    @Test
    void knockbackIsBasePlusFactorTimesMissingLifeTimesCharge()
    {
        assertEquals(0.75, BatKnockback.of(1.5, 4, 0, 0.5), EPS);
        assertEquals(2.75, BatKnockback.of(1.5, 4, 1, 0.5), EPS);
        assertEquals(1.75, BatKnockback.of(1.5, 4, 0.5, 0.5), EPS);
        assertEquals(0.7, BatKnockback.of(1.5, 4, 0.5, 0.2), EPS);
        assertEquals(0, BatKnockback.of(1.5, 4, 0.5, 0), EPS);
    }

    @Test
    void aFullChargeIsAHomeRunWhateverTheLife()
    {
        assertEquals(BatKnockback.FULL_STRENGTH, BatKnockback.of(1.5, 4, 0, 1), EPS);
        assertEquals(BatKnockback.FULL_STRENGTH, BatKnockback.of(1.5, 4, 1, 1), EPS);
        assertEquals(BatKnockback.FULL_STRENGTH, BatKnockback.of(0, 0, 0, 1), EPS);
        assertTrue(BatKnockback.of(1.5, 4, 1, 0.99) < BatKnockback.FULL_STRENGTH);
    }

    @Test
    void sharesAreHeldBetweenZeroAndOne()
    {
        assertEquals(BatKnockback.of(1.5, 4, 1, 0.5), BatKnockback.of(1.5, 4, 3, 0.5), EPS);
        assertEquals(BatKnockback.of(1.5, 4, 1, 1), BatKnockback.of(1.5, 4, 3, 7), EPS);
        assertEquals(0, BatKnockback.of(1.5, 4, -1, -1), EPS);
        assertEquals(0, BatKnockback.missing(20, 20), EPS);
        assertEquals(0.75, BatKnockback.missing(5, 20), EPS);
        assertEquals(1, BatKnockback.missing(-3, 20), EPS);
        assertEquals(0, BatKnockback.missing(30, 20), EPS);
        assertEquals(0, BatKnockback.missing(5, 0), EPS);
    }

    @Test
    void aWoundedVictimFliesFartherBelowFullCharge()
    {
        final double fresh = BatKnockback.of(1.5, 4, BatKnockback.missing(20, 20), 0.8);
        final double wounded = BatKnockback.of(1.5, 4, BatKnockback.missing(4, 20), 0.8);
        assertTrue(wounded > fresh * 2, fresh + " / " + wounded);
    }

    @Test
    void theThrowGoesWhereTheBatterLooksAndUp()
    {
        // Yaw 0 looks south (+z), 90 west (-x)
        final double[] south = BatKnockback.launch(0, 1.5);
        assertEquals(0, south[0], 1e-6);
        assertEquals(1.5, south[2], 1e-6);
        assertEquals(BatKnockback.LIFT_MIN + 1.5 * BatKnockback.LIFT_SHARE, south[1], 1e-6);
        final double[] west = BatKnockback.launch(90, 1.5);
        assertEquals(-1.5, west[0], 1e-6);
        assertEquals(0, west[2], 1e-6);
        assertTrue(BatKnockback.launch(0, 0)[1] >= BatKnockback.LIFT_MIN, "même un coup faible soulève");
    }

    @Test
    void aimingUpSendsTheThrowUpAndLevelChangesNothing()
    {
        final double[] level = BatKnockback.launch(0, 0F, 1.5);
        final double[] plain = BatKnockback.launch(0, 1.5);
        for (int i = 0; i < 3; i++)
        {
            assertEquals(plain[i], level[i], 1e-9);
        }
        assertArrayEquals(plain, BatKnockback.launch(0, 40F, 1.5), 1e-9, "viser vers le bas ne change rien");
        final double[] up = BatKnockback.launch(0, -45F, BatKnockback.FULL_STRENGTH);
        assertEquals(BatKnockback.MAX_SPEED, Math.sqrt(up[0] * up[0] + up[1] * up[1] + up[2] * up[2]), 1e-6);
        assertEquals(up[1], up[2], 1e-6, "45° vers le haut : autant de hauteur que de portée");
        final double[] steep = BatKnockback.launch(0, -90F, BatKnockback.FULL_STRENGTH);
        assertTrue(steep[2] > 0, "jamais tout droit vers le ciel : plafonné à " + BatKnockback.MAX_AIM_UP_DEGREES + "°");
    }

    @Test
    void aLeftClickPushesAlongTheLookAndLifts()
    {
        final double[] south = BatKnockback.tap(0);
        assertEquals(0, south[0], 1e-9);
        assertEquals(BatKnockback.TAP_SPEED, south[2], 1e-9);
        assertEquals(BatKnockback.TAP_LIFT, south[1], 1e-9);
        assertEquals(-BatKnockback.TAP_SPEED, BatKnockback.tap(90)[0], 1e-9);
    }

    @Test
    void theThrowIsCapped()
    {
        final double[] v = BatKnockback.launch(37, 100);
        assertEquals(BatKnockback.MAX_SPEED, Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), 1e-6);
        assertTrue(v[1] > 0);
    }

    @Test
    void onlyATargetInFrontAndInReachIsHit()
    {
        // Looking south (+z)
        assertTrue(BatKnockback.inCone(0, 0, 2, 0, 0, 1));
        assertTrue(BatKnockback.inCone(1, 0, 2, 0, 0, 1), "un peu de côté");
        assertFalse(BatKnockback.inCone(2.5, 0, 1, 0, 0, 1), "trop de côté");
        assertFalse(BatKnockback.inCone(0, 0, -2, 0, 0, 1), "derrière");
        assertFalse(BatKnockback.inCone(0, 0, BatKnockback.REACH + 0.1, 0, 0, 1), "trop loin");
        assertTrue(BatKnockback.inCone(0, 0, BatKnockback.REACH - 0.01, 0, 0, 1));
        assertTrue(BatKnockback.inCone(0.1, 0, -0.2, 0, 0, 1), "collé au frappeur");
    }
}
