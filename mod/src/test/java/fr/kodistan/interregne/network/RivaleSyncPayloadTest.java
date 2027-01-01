package fr.kodistan.interregne.network;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rival's line of the diplomacy page is never taken for a real town, whatever the phase. */
class RivaleSyncPayloadTest
{
    @Test
    void laRivaleEstReconnueDansToutesLesPhases()
    {
        final long pos = new BlockPos(-320, 71, 1450).asLong();
        for (int phase = RivaleSyncPayload.AUCUNE; phase <= RivaleSyncPayload.EN_ROUTE; phase++)
        {
            final RivaleSyncPayload rivale = new RivaleSyncPayload("Grisemont", pos, phase, 0L, true, 300, 6);
            assertTrue(rivale.designe(-320, 1450, "Grisemont"), "phase " + phase);
            assertTrue(rivale.designe(-320, 1450, "Renommée"), "phase " + phase);
            assertFalse(rivale.designe(40, 1450, "Port-Réal"), "phase " + phase);
        }
    }

    @Test
    void sansRivaleToutesLesVillesSontVraies()
    {
        assertFalse(RivaleSyncPayload.VIDE.designe(0, 0, ""));
        assertFalse(RivaleSyncPayload.VIDE.designe(40, 1450, "Port-Réal"));
    }
}
