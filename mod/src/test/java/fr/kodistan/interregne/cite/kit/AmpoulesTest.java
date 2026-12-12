package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.cite.jeux.AmpouleBlock;
import fr.kodistan.interregne.cite.jeux.Ampoules;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The casino bulbs blink every 10 ticks, the two phases in turn; the phase lives in the blockstate.
 */
class AmpoulesTest
{
    @Test
    void phasesAlternateEveryTenTicks()
    {
        assertTrue(Ampoules.allumee(0, false));
        assertFalse(Ampoules.allumee(0, true));
        assertTrue(Ampoules.allumee(9, false));
        assertFalse(Ampoules.allumee(10, false));
        assertTrue(Ampoules.allumee(10, true));
        assertTrue(Ampoules.allumee(20, false));
        for (long t = -100; t < 1000; t++)
        {
            assertNotEquals(Ampoules.allumee(t, false), Ampoules.allumee(t, true), "the two phases are never lit together, tick " + t);
            assertEquals(Ampoules.allumee(t, false), Ampoules.allumee(t + 2L * Ampoules.DEMI_PERIODE, false), "period of 20 ticks, tick " + t);
        }
    }

    @Test
    void halfTheBulbsAreLitOverAPeriod()
    {
        int lit = 0;
        for (long t = 0; t < 20; t++)
        {
            lit += Ampoules.allumee(t, false) ? 1 : 0;
        }
        assertEquals(10, lit);
    }

    @Test
    void phaseIsABlockstateAndTheLightIsFixed()
    {
        final BlockState off = KitBlocks.AMPOULE.get().defaultBlockState();
        final BlockState on = off.setValue(AmpouleBlock.PHASE, true);
        assertFalse(off.getValue(AmpouleBlock.PHASE));
        assertEquals(10, off.getLightEmission());
        assertEquals(10, on.getLightEmission(), "the blinking never changes the world's light");
        assertTrue(off.hasBlockEntity());
    }
}
