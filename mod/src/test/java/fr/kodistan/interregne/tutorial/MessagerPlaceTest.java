package fr.kodistan.interregne.tutorial;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MessagerPlaceTest
{
    /** Yaw 0 looks south (+z), 90 west (-x), -90 east (+x). */
    @Test
    void devantLeJoueurDAbord()
    {
        assertEquals(4, Messager.devant(0)[0]);
        assertEquals(8, Messager.devant(90)[0]);
        assertEquals(0, Messager.devant(-90)[0]);
        assertEquals(12, Messager.devant(540)[0]);
        assertArrayEquals(new int[] {4, 5, 3, 6, 2}, Arrays.copyOf(Messager.devant(0), 5));
    }

    @Test
    void toutesLesDirectionsUneFois()
    {
        for (float yaw = -400; yaw < 400; yaw += 17)
        {
            assertEquals(16, Arrays.stream(Messager.devant(yaw)).distinct().count());
        }
    }
}
