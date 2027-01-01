package fr.kodistan.interregne.pvp;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the square of chunks sent to a player goes while he looks at his town from above. */
class VueVilleTest
{
    private static final int SERVEUR = 10;
    private static final ChunkPos CORPS = new ChunkPos(-3, 12);

    @Test
    void nearHisBodyNothingMoves()
    {
        assertEquals(CORPS, VueVille.centre(CORPS, CORPS, SERVEUR));
        assertEquals(CORPS, VueVille.centre(CORPS, new ChunkPos(0, 9), SERVEUR), "trois chunks : tout est déjà envoyé");
    }

    @Test
    void whatHeLooksAtAlwaysHasGroundAroundIt()
    {
        for (int distance = 3; distance <= 20; distance++)
        {
            for (int dx = -22; dx <= 22; dx++)
            {
                for (int dz = -22; dz <= 22; dz++)
                {
                    final ChunkPos sur = new ChunkPos(CORPS.x + dx, CORPS.z + dz);
                    final int autour = distance - VueVille.centre(CORPS, sur, distance).getChessboardDistance(sur);
                    assertTrue(autour >= Math.min(VueVille.MARGE, distance), "distance " + distance + ", vers " + dx + " " + dz + " : " + autour + " chunks autour");
                }
            }
        }
    }

    @Test
    void hisOwnGroundStaysAsLongAsItCan()
    {
        // Twelve chunks away, 192 blocks: the ground under his feet is still sent
        assertTrue(VueVille.centre(CORPS, new ChunkPos(CORPS.x + 12, CORPS.z), SERVEUR).getChessboardDistance(CORPS) < SERVEUR);
    }
}
