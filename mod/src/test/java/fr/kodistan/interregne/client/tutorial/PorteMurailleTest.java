package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.walls.WallTrace.Point;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PorteMurailleTest
{
    private static final List<Point> MUR = List.of(new Point(0, 0), new Point(100, 0), new Point(100, 100), new Point(0, 100));
    private static final Point NORD = new Point(50, 0);
    private static final Point EST = new Point(100, 50);

    @Test
    void laPorteDuPlusCourtCheminQuandLeMurSepare()
    {
        assertEquals(NORD, PorteMuraille.porte(MUR, List.of(EST, NORD), 40, -60, 50, 50));
        assertEquals(EST, PorteMuraille.porte(MUR, List.of(EST, NORD), 50, 50, 300, 60));
    }

    @Test
    void laCibleElleMemeDuMemeCoteOuSansPorte()
    {
        assertNull(PorteMuraille.porte(MUR, List.of(NORD), 20, 20, 80, 80));
        // Both outside, the town between them: he walks round
        assertNull(PorteMuraille.porte(MUR, List.of(NORD), -50, 50, 200, 50));
        assertNull(PorteMuraille.porte(MUR, List.of(), 50, -20, 50, 50));
    }
}
