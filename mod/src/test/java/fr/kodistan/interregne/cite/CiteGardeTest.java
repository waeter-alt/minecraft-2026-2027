package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.music.CityZone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where the city's lands end: the saved zone grown by the margin, and the chunks no town may claim.
 */
class CiteGardeTest
{
    private static final String OW = "minecraft:overworld";
    private static final CityZone ZONE = CityZone.square(OW, 0, 0, 8);

    @Test
    void theLandsAreTheZoneGrownByTheMargin()
    {
        assertTrue(CiteGarde.dansLesTerres(ZONE, OW, 0, 0, 48));
        assertTrue(CiteGarde.dansLesTerres(ZONE, OW, 56, 0, 48));
        assertFalse(CiteGarde.dansLesTerres(ZONE, OW, 56.5, 0, 48));
        assertFalse(CiteGarde.dansLesTerres(ZONE, "minecraft:the_nether", 0, 0, 48));
        assertFalse(CiteGarde.dansLesTerres(null, OW, 0, 0, 48));
        assertTrue(CiteGarde.dansLesTerres(ZONE, OW, 8, 0, 0), "marge 0 : la zone seule");
        assertFalse(CiteGarde.dansLesTerres(ZONE, OW, 9, 0, 0));
    }

    @Test
    void aChunkTouchingTheLandsCannotBeClaimed()
    {
        // Chunk 3 spans x 48..63 and holds the lands' edge (56); chunk 4 starts at 64
        assertTrue(CiteGarde.chunkDansLesTerres(ZONE, OW, 3, 0, 48));
        assertFalse(CiteGarde.chunkDansLesTerres(ZONE, OW, 4, 0, 48));
        assertTrue(CiteGarde.chunkDansLesTerres(ZONE, OW, -4, 0, 48));
        assertFalse(CiteGarde.chunkDansLesTerres(ZONE, OW, -5, 0, 48));
        assertFalse(CiteGarde.chunkDansLesTerres(ZONE, OW, 3, 3, 48), "coin : à 56 blocs en diagonale, hors des terres");
        assertFalse(CiteGarde.chunkDansLesTerres(ZONE, "minecraft:the_nether", 0, 0, 48));
    }
}
