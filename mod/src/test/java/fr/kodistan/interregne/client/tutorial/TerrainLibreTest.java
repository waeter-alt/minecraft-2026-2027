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

    /** Crowns 5 blocks wide every 12 blocks: a wood, though most columns see the grass between them (G3). */
    @Test
    void pasDansUnBois()
    {
        final TerrainLibre.Sol bois = (x, z) -> Math.floorMod(x, 12) < 5 && Math.floorMod(z, 12) < 5 ? TerrainLibre.ARBRE : 64;
        assertNull(TerrainLibre.chercher(bois, 0, 0));
        // One tree alone does not spoil a meadow
        assertTrue(TerrainLibre.convient((x, z) -> Math.abs(x - 6) < 3 && Math.abs(z) < 3 ? TerrainLibre.ARBRE : 64, 0, 0));
    }

    /** A meadow across the river to the east, another a little farther to the west on dry land. */
    @Test
    void plutotQueDeTraverserLEau()
    {
        final TerrainLibre.Sol sol = (x, z) -> x >= 40 || x <= -56 ? 64 : x > 6 ? TerrainLibre.EAU : Math.floorMod(x, 8) * 4;
        assertTrue(TerrainLibre.chercher(sol, 0, 0).getX() < 0);
    }

    /** The town hall lands a few blocks off: the rules hold around the centre too (G10). */
    @Test
    void uneMargeAvecLaLimite()
    {
        final TerrainLibre.Sol sol = new TerrainLibre.Sol()
        {
            @Override
            public int hauteur(final int x, final int z)
            {
                return 64;
            }

            @Override
            public boolean permis(final int x, final int z)
            {
                return x >= 0;
            }
        };
        assertTrue(TerrainLibre.chercher(sol, -20, 0).getX() >= 24);
    }

    /** The advised ground was the stone floor of a quarry, in a wooden fort (G3). */
    @Test
    void niCarriereNiCuvette()
    {
        assertNull(TerrainLibre.chercher((x, z) -> TerrainLibre.BATI, 0, 0));
        final TerrainLibre.Sol trou = (x, z) -> Math.abs(x) <= 18 && Math.abs(z) <= 18 ? 60 : 70;
        assertEquals(TerrainLibre.Avis.NON, TerrainLibre.avis(trou, 0, 0, 3));
        // A slope on one side only: a valley's edge is fine
        assertEquals(TerrainLibre.Avis.OUI, TerrainLibre.avis((x, z) -> x > 18 ? 70 : 60, 0, 0, 3));
    }

    /** The arrow vanished 70 blocks from its goal, traded for the clearing he was crossing (G3). */
    @Test
    void leTerrainMontreReste()
    {
        assertEquals(TerrainLibre.Avis.INCONNU, TerrainLibre.avis((x, z) -> x > 8 ? TerrainLibre.INUTILISABLE : 64, 0, 0, 3));
        assertTrue(!TerrainLibre.aChanger(TerrainLibre.Avis.INCONNU, 70));
        assertTrue(!TerrainLibre.aChanger(TerrainLibre.Avis.OUI, 135));
        assertTrue(TerrainLibre.aChanger(TerrainLibre.Avis.NON, 70));
        assertTrue(TerrainLibre.aChanger(TerrainLibre.Avis.OUI, 201));
    }

    /** The first allowed spot, in hilly woods: only a ground with 5 blocks of relief within reach (verif3, 060-063). */
    @Test
    void unTerrainMoinsPlatPlutotQueRien()
    {
        final TerrainLibre.Sol vallonne = (x, z) -> x > 40 && x < 90 ? 64 + Math.floorMod(z, 6) : 64 + Math.floorMod(x, 12) * 2;
        final net.minecraft.core.BlockPos trouve = TerrainLibre.chercher(vallonne, 0, 0);
        assertTrue(trouve != null && trouve.getX() > 40);
        // A flat one, even farther, comes first
        final TerrainLibre.Sol deux = (x, z) -> x < -90 ? 64 : vallonne.hauteur(x, z);
        assertTrue(TerrainLibre.chercher(deux, 0, 0).getX() < -90);
    }

    @Test
    void rienSurUnePenteNiDansLEau()
    {
        assertNull(TerrainLibre.chercher((x, z) -> x / 2, 0, 0));
        assertNull(TerrainLibre.chercher((x, z) -> TerrainLibre.INUTILISABLE, 0, 0));
    }
}
