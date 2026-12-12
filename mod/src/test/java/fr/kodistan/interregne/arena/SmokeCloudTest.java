package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.entity.ArenaSmokeCloud;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The smoke bomb's cloud (retours 2, conception 2.2): full within half a second, wide, one shape, puffs ending with it. */
class SmokeCloudTest
{
    @BeforeAll
    static void boot()
    {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void itIsFullSizeInHalfASecond()
    {
        assertEquals(0, ArenaSmokeCloud.radiusAt(0));
        assertTrue(ArenaSmokeCloud.radiusAt(10) >= ArenaSmokeCloud.RADIUS * 0.95, "à 0,5 s : " + ArenaSmokeCloud.radiusAt(10));
        assertTrue(ArenaSmokeCloud.RISE_TICKS <= 10);
        double last = -1;
        for (int age = 0; age <= ArenaSmokeCloud.LIFE_TICKS; age++)
        {
            final double radius = ArenaSmokeCloud.radiusAt(age);
            assertTrue(radius >= last, "le rayon diminue à l'âge " + age);
            assertTrue(radius <= ArenaSmokeCloud.RADIUS + 1e-9);
            last = radius;
        }
    }

    @Test
    void itIsMuchWiderThanBefore()
    {
        assertTrue(ArenaSmokeCloud.RADIUS >= 6, "rayon " + ArenaSmokeCloud.RADIUS + " (4 avant)");
    }

    @Test
    void oneEllipsoidSixBlocksAroundButNotEightNorFiveAbove()
    {
        assertTrue(ArenaSmokeCloud.inside(0, 0, 0));
        assertTrue(ArenaSmokeCloud.inside(6, 0, 0));
        assertTrue(ArenaSmokeCloud.inside(0, 0.62, 6), "yeux d'un joueur debout à 6 blocs");
        assertFalse(ArenaSmokeCloud.inside(8, 0, 0));
        assertFalse(ArenaSmokeCloud.inside(0, 0, -8));
        assertFalse(ArenaSmokeCloud.inside(0, 5, 0), "5 blocs au-dessus du centre");
    }

    @Test
    void aPuffLaunchedForItsTargetReachesIt()
    {
        final int ticks = 9;
        double position = 0;
        double speed = ArenaSmokeCloud.launchSpeed(6, ticks);
        for (int i = 0; i < ticks; i++)
        {
            position += speed;
            speed *= ArenaSmokeCloud.PUFF_FRICTION;
        }
        assertEquals(6, position, 1e-6);
    }

    @Test
    void noPuffOutlivesItsCloud()
    {
        for (int remaining = 1; remaining <= ArenaSmokeCloud.LIFE_TICKS; remaining++)
        {
            for (int jitter = 0; jitter <= ArenaSmokeCloud.LIFE_JITTER + 5; jitter++)
            {
                final int life = ArenaSmokeCloud.puffLife(remaining, jitter);
                assertTrue(life <= remaining && life >= 1, "vie " + life + " pour " + remaining + " ticks restants");
            }
        }
        assertEquals(ArenaSmokeCloud.PUFFS, ArenaSmokeCloud.EMIT_TICKS * ArenaSmokeCloud.PUFFS_PER_TICK);
        assertTrue(ArenaSmokeCloud.PUFFS <= 280);
    }
}
