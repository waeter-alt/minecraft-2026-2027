package fr.kodistan.interregne.war;

import fr.kodistan.interregne.walls.WallTrace;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What stands between a troop and its foe when the wall does not close on itself. */
class MurOuvertTest
{
    private static final List<WallTrace.Point> DROIT = List.of(new WallTrace.Point(40, -40), new WallTrace.Point(40, 40));
    /** To the east, then to the south: the town is at 0, 0. */
    private static final List<WallTrace.Point> EN_L = List.of(new WallTrace.Point(40, -40), new WallTrace.Point(40, 40), new WallTrace.Point(-40, 40));

    @Test
    void unMurDroitSepareSesDeuxCotes()
    {
        assertTrue(DefenseVille.coupe(DROIT, 45, 0, 30, 5), "troupe devant, archère derrière");
        assertTrue(DefenseVille.coupe(DROIT, 30, 5, 45, 0), "dans l'autre sens aussi");
        assertFalse(DefenseVille.coupe(DROIT, 45, 0, 50, 20), "tous deux dehors");
        assertFalse(DefenseVille.coupe(DROIT, 30, 0, 20, 20), "tous deux derrière");
        assertFalse(DefenseVille.coupe(DROIT, 45, 50, 30, 45), "passés par le bout, rien ne les sépare");
    }

    /** Taken for a closed shape, this trace had an inside: the triangle under the straight line between its two ends. */
    @Test
    void unMurEnLSepareSurSesDeuxBranches()
    {
        assertTrue(DefenseVille.coupe(EN_L, 45, 0, 35, -35), "branche est, loin du coin");
        assertFalse(DefenseVille.dedans(EN_L, 35, -38) && DefenseVille.dedans(EN_L, -20, -20), "la ville n'est pas dans le triangle");
        assertTrue(DefenseVille.coupe(EN_L, 0, 45, -10, 20), "branche sud");
        assertFalse(DefenseVille.coupe(EN_L, -45, 0, -20, 0), "par le côté ouvert");
        assertFalse(DefenseVille.coupe(EN_L, 45, 0, 45, 45), "tous deux dehors, autour du coin");
    }
}
