package fr.kodistan.interregne.commerce;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The seconds left on an imperial road's works, and when no road to the Empire is possible at all. */
class ChantierRouteTest
{
    @Test
    void theSecondsLeftFollowTheCellsLaid()
    {
        assertEquals(60, ChantierRoute.restantes(0, 1576, 60));
        assertEquals(30, ChantierRoute.restantes(788, 1576, 60));
        // Never 0 while a cell is missing
        assertEquals(1, ChantierRoute.restantes(1575, 1576, 60));
        assertEquals(0, ChantierRoute.restantes(1576, 1576, 60));
        assertEquals(0, ChantierRoute.restantes(0, 0, 60));
        // The product passes an int
        assertEquals(3600, ChantierRoute.restantes(0, 1_000_000, 3600));
    }

    /** Every method of the works goes through: one with a default body, forgotten here, would fail without a word. */
    @Test
    void theWorksAreWrappedWhole()
    {
        for (final java.lang.reflect.Method m : fr.kodistan.interregne.routes.RouteWork.class.getDeclaredMethods())
        {
            if (!m.isSynthetic())
            {
                org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> ChantierRoute.class.getDeclaredMethod(m.getName(), m.getParameterTypes()), m.getName());
            }
        }
    }

    private static RelaisStatePayload.Dock dock(final int state)
    {
        return new RelaisStatePayload.Dock(1, 100, state, 200, false, 0, 0);
    }

    @Test
    void noRoadIsPossibleOnlyWhenEveryDestinationIsOut()
    {
        assertTrue(RelaisDesk.aucuneRoute(List.of()));
        assertTrue(RelaisDesk.aucuneRoute(List.of(dock(RelaisStatePayload.Dock.TOO_FAR))));
        assertTrue(RelaisDesk.aucuneRoute(List.of(dock(RelaisStatePayload.Dock.FAILED), dock(RelaisStatePayload.Dock.TOO_FAR))));
        for (final int state : new int[] {RelaisStatePayload.Dock.CLOSED, RelaisStatePayload.Dock.BUILDING, RelaisStatePayload.Dock.OPEN})
        {
            assertFalse(RelaisDesk.aucuneRoute(List.of(dock(RelaisStatePayload.Dock.FAILED), dock(state))), "state " + state);
        }
    }
}
