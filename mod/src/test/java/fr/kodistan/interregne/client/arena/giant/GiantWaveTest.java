package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.arena.giant.GiantNumbers;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The hammer's block wave (GiantWave): the wedge's columns, nearest first, and each column's sine arch. */
class GiantWaveTest
{
    private static final double R = GiantNumbers.SLAM_RANGE;

    @Test
    void columnsAreThoseOfTheServerCone()
    {
        final double ox = 10.3;
        final double oz = -4.7;
        final float yaw = 37;
        final List<GiantWave.Column> columns = GiantWave.columns(ox, oz, yaw, R);
        assertFalse(columns.isEmpty());
        for (final GiantWave.Column column : columns)
        {
            assertTrue(GiantNumbers.inSlamZone(column.x() + 0.5 - ox, column.z() + 0.5 - oz, yaw, R), "colonne hors du cône : " + column);
        }
        int expected = 0;
        for (int x = -20; x <= 40; x++)
        {
            for (int z = -30; z <= 30; z++)
            {
                if (GiantNumbers.inSlamZone(x + 0.5 - ox, z + 0.5 - oz, yaw, R))
                {
                    expected++;
                }
            }
        }
        assertEquals(expected, columns.size(), "toutes les colonnes du cône, aucune de plus");
    }

    @Test
    void facingSouthTheWaveGoesAlongPlusZ()
    {
        // yaw 0 looks along +z: the columns go forward along z, never behind, and stay narrow in x
        final List<GiantWave.Column> columns = GiantWave.columns(0.5, 0.5, 0, R);
        assertTrue(columns.stream().anyMatch(c -> c.x() == 0 && c.z() == 19), "le bout de l'onde, à 20 blocs devant");
        assertTrue(columns.stream().allMatch(c -> c.z() >= 0), "rien derrière le géant");
        assertTrue(columns.stream().noneMatch(c -> c.z() >= 21), "rien au-delà de la portée");
        assertTrue(columns.stream().noneMatch(c -> c.x() == 3 && c.z() == 2), "rien hors du coin, près du géant");
        assertTrue(columns.stream().anyMatch(c -> c.x() == 3 && c.z() == 18), "le coin s'élargit au loin");
        assertTrue(columns.size() < 200, "une onde de " + columns.size() + " colonnes : trop pour le client");
    }

    @Test
    void delaysGrowWithDistance()
    {
        final List<GiantWave.Column> columns = GiantWave.columns(3.2, 8.9, -120, R);
        for (int i = 1; i < columns.size(); i++)
        {
            assertTrue(columns.get(i).delay() >= columns.get(i - 1).delay(), "délais croissants");
        }
        // 6 blocks in 5 ticks, 20 in under a second
        assertEquals(5, GiantWave.delay(6), 1.0e-9);
        assertTrue(GiantWave.delay(20) < 20);
        assertEquals(5, GiantWave.columns(0.5, 0.5, 0, R).stream().filter(c -> c.x() == 0 && c.z() == 6).findFirst().orElseThrow().delay(), 1.0e-9);
    }

    @Test
    void eachColumnRisesInASineArchSetByTheTier()
    {
        final double delay = 4;
        assertEquals(0, GiantWave.height(delay - 1, delay, GiantNumbers.Tier.RED), "pas encore atteinte");
        assertEquals(0, GiantWave.height(delay, delay, GiantNumbers.Tier.RED), "départ au sol");
        final double top = delay + GiantWave.WAVE_RISE_TICKS / 2.0;
        assertEquals(GiantNumbers.WAVE_HEIGHT_WHITE, GiantWave.height(top, delay, GiantNumbers.Tier.WHITE), 1.0e-9);
        assertEquals(GiantNumbers.WAVE_HEIGHT_YELLOW, GiantWave.height(top, delay, GiantNumbers.Tier.YELLOW), 1.0e-9);
        assertEquals(GiantNumbers.WAVE_HEIGHT_RED, GiantWave.height(top, delay, GiantNumbers.Tier.RED), 1.0e-9);
        assertTrue(GiantWave.height(delay + 1, delay, GiantNumbers.Tier.RED) < GiantWave.height(top, delay, GiantNumbers.Tier.RED));
        assertEquals(0, GiantWave.height(delay + GiantWave.WAVE_RISE_TICKS, delay, GiantNumbers.Tier.RED), "retombée");
    }

    @Test
    void theWaveEndsWhenTheLastColumnIsBackDown()
    {
        final List<GiantWave.Column> columns = GiantWave.columns(0.5, 0.5, 0, R);
        final double last = columns.get(columns.size() - 1).delay();
        assertEquals(last + GiantWave.WAVE_RISE_TICKS, GiantWave.duration(columns), 1.0e-9);
        for (final GiantWave.Column column : columns)
        {
            assertEquals(0, GiantWave.height(GiantWave.duration(columns), column.delay(), GiantNumbers.Tier.RED));
        }
    }
}
