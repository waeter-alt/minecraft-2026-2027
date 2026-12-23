package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.region.MarketSites;
import fr.kodistan.interregne.routes.RouteEnds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The city's south gate as a road destination: its end stands on the recorded ground block (no step down), a road to it
 * is known by the gate and not by the point's position, and a market elsewhere keeps its own key.
 */
class PorteSudTest
{
    private static final BlockPos PORTE = new BlockPos(12, 71, 2370);
    private static final BlockPos MARCHE = new BlockPos(300, 64, -40);

    @AfterEach
    void forget()
    {
        MarketSites.oublierCourante();
    }

    @Test
    void theEndStandsOnTheGroundBlockItself()
    {
        final RouteEnds.End end = RouteEnds.empire(PORTE);
        assertEquals(PORTE, end.at());
        assertNull(end.lead());
        assertEquals(0, end.colony());
        assertEquals(-1, end.gate());
        assertFalse(end.border());
    }

    @Test
    void theGateIsKnownOnceRecorded()
    {
        final MarketSites sites = new MarketSites();
        assertFalse(ImperialGate.estPorteSud(PORTE));
        sites.setPorteSud(PORTE);
        assertTrue(ImperialGate.estPorteSud(PORTE));
        assertFalse(ImperialGate.estPorteSud(MARCHE));
        assertEquals("la porte sud de la Cité impériale", ImperialGate.nom(PORTE));
        assertEquals("les Entrepôts de la Couronne", ImperialGate.nom(MARCHE));
        // A world loaded after it, without a gate of its own, does not inherit it
        new MarketSites();
        assertFalse(ImperialGate.estPorteSud(PORTE));
    }

    @Test
    void aRoadToTheGateIsSavedByTheGateNotItsPosition()
    {
        new MarketSites().setPorteSud(PORTE);
        final ImperialRoutes routes = new ImperialRoutes();
        routes.complete(5, PORTE, new long[] {1L, 2L, 3L});
        routes.complete(6, MARCHE, new long[] {4L, 5L});
        assertArrayEquals(new long[] {1L, 2L, 3L}, routes.pathOf(5, PORTE));
        assertTrue(routes.isOpen(6, MARCHE));
        assertFalse(routes.isOpen(5, MARCHE));
        assertEquals(java.util.Set.of(5), routes.versPorteSud());

        final ListTag saved = routes.save(new CompoundTag(), null).getList("routes", Tag.TAG_COMPOUND);
        final CompoundTag toGate = saved.getCompound(0);
        assertTrue(toGate.getBoolean("porteSud"));
        assertFalse(toGate.contains("market"));
        assertEquals(MARCHE.asLong(), saved.getCompound(1).getLong("market"));
    }
}
