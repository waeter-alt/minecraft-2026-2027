package fr.kodistan.interregne.client.cite;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The stables window's preview horse wears its coat under a reserved id: on a dedicated server a client-made entity's id
 * can be a real horse's, which would then wear the preview's coat until the player logs out.
 */
class RobeLayerTest
{
    private static final int REAL_HORSE = 42;

    @AfterEach
    void clean()
    {
        RobeLayer.forget(StableScreen.PREVIEW_ID);
        RobeLayer.forget(REAL_HORSE);
    }

    @Test
    void thePreviewIdIsOneTheGameNeverGives()
    {
        // Entity ids come from a counter that starts at 1 and only goes up
        assertTrue(StableScreen.PREVIEW_ID < 0);
    }

    @Test
    void forgettingThePreviewLeavesRealHorsesDressed()
    {
        RobeLayer.receive(REAL_HORSE, "roncin");
        RobeLayer.receive(StableScreen.PREVIEW_ID, "parade");
        assertEquals("parade", RobeLayer.coat(StableScreen.PREVIEW_ID));
        assertEquals("roncin", RobeLayer.coat(REAL_HORSE));

        RobeLayer.forget(StableScreen.PREVIEW_ID);
        assertNull(RobeLayer.coat(StableScreen.PREVIEW_ID));
        assertEquals("roncin", RobeLayer.coat(REAL_HORSE), "the real horse keeps its coat");
    }

    @Test
    void aNewSelectionReplacesThePreviewsCoat()
    {
        RobeLayer.receive(REAL_HORSE, "alezan");
        RobeLayer.receive(StableScreen.PREVIEW_ID, "destrier");
        RobeLayer.forget(StableScreen.PREVIEW_ID);
        RobeLayer.receive(StableScreen.PREVIEW_ID, "palefroi");
        assertEquals("palefroi", RobeLayer.coat(StableScreen.PREVIEW_ID));
        assertEquals("alezan", RobeLayer.coat(REAL_HORSE));
    }
}
