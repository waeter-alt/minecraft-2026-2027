package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What a Boost leaves of a cooldown (arenes-retours-2, 7.3): half for a small one, nothing for a large one. */
class ArenaCooldownsTest
{
    @Test
    void aBoostShortensInProportion()
    {
        assertEquals(100, ArenaCooldowns.reducedCooldown(200, 0.5), "petit Boost : la moitié en moins");
        assertEquals(150, ArenaCooldowns.reducedCooldown(200, 0.25));
        assertEquals(0, ArenaCooldowns.reducedCooldown(200, 1.0), "gros Boost : plus de recharge");
        assertEquals(200, ArenaCooldowns.reducedCooldown(200, 0));
        assertEquals(0, ArenaCooldowns.reducedCooldown(0, 0.5));
        assertEquals(0, ArenaCooldowns.reducedCooldown(-5, 0.5), "jamais négatif");
        assertEquals(0, ArenaCooldowns.reducedCooldown(200, 2.0), "jamais négatif");
        assertEquals(200, ArenaCooldowns.reducedCooldown(200, -1), "jamais rallongé");
        assertEquals(3, ArenaCooldowns.reducedCooldown(5, 0.5), "arrondi au plus proche");
    }
}
