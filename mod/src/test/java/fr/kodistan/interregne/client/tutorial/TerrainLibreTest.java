package fr.kodistan.interregne.client.tutorial;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerrainLibreTest
{
    @Test
    void leTerrainPlatLePlusProche()
    {
        assertEquals(new net.minecraft.core.BlockPos(5, 70, 5), TerrainLibre.chercher((x, z) -> 70, 5, 5));
        // Forest and river everywhere but far to the east, and farther to the west
        final TerrainLibre.Sol sol = (x, z) -> x >= 40 || x <= -90 ? 64 : TerrainLibre.INUTILISABLE;
        final net.minecraft.core.BlockPos trouve = TerrainLibre.chercher(sol, 0, 0);
        assertEquals(56, trouve.getX());
        assertTrue(TerrainLibre.convient(sol, trouve.getX(), trouve.getZ()));
    }

    @Test
    void rienSurUnePenteNiDansLEau()
    {
        assertNull(TerrainLibre.chercher((x, z) -> x / 2, 0, 0));
        assertNull(TerrainLibre.chercher((x, z) -> TerrainLibre.INUTILISABLE, 0, 0));
    }
}
