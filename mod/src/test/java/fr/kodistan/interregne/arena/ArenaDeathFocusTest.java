package fr.kodistan.interregne.arena;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What the death camera looks at: the place of death, except after a fall under the arena (Les Portes: mortSous 60, sol 86). */
class ArenaDeathFocusTest
{
    private static final int DEATH_BELOW = 60;
    private static final int GROUND = 86;

    @Test
    void aDeathInTheArenaIsWatchedWhereItHappened()
    {
        final Vec3 death = new Vec3(10.5, 87, -3.5);
        assertEquals(death, ArenaDeath.focus(death, new Vec3(0, 86, 0), DEATH_BELOW, GROUND));
    }

    @Test
    void aFallIsWatchedWhereThePlayerLastStood()
    {
        final Vec3 edge = new Vec3(30.5, 86, 4.5);
        assertEquals(edge, ArenaDeath.focus(new Vec3(33, 59.6, 5), edge, DEATH_BELOW, GROUND));
    }

    @Test
    void aFallWithoutKnownGroundIsWatchedAtTheArenaGround()
    {
        assertEquals(new Vec3(33, GROUND, 5), ArenaDeath.focus(new Vec3(33, 59.6, 5), null, DEATH_BELOW, GROUND));
        assertEquals(new Vec3(33, DEATH_BELOW, 5), ArenaDeath.focus(new Vec3(33, 59.6, 5), null, DEATH_BELOW, null), "no sol: at least mortSous");
    }
}
