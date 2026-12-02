package fr.kodistan.interregne.garrison;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The turret's values by level and its targeting rule ({@link Tourelle}).
 */
class TourelleTest
{
    @Test
    void strongerAndFasterEveryLevel()
    {
        for (int level = 2; level <= 5; level++)
        {
            assertTrue(Tourelle.degats(level) > Tourelle.degats(level - 1), "damage grows at level " + level);
            assertTrue(Tourelle.cadence(level) < Tourelle.cadence(level - 1), "shots come faster at level " + level);
            assertTrue(Tourelle.portee(level) >= Tourelle.portee(level - 1), "reach never shrinks at level " + level);
        }
        assertEquals(60, Tourelle.cadence(1));
        assertEquals(20, Tourelle.cadence(5));
        assertEquals(Tourelle.degats(5), Tourelle.degats(9), "no level beyond 5");
        assertFalse(Tourelle.tire(0), "a building not built never shoots");
        assertTrue(Tourelle.tire(1));
    }

    @Test
    void cadenceIsAMultipleOfThePass()
    {
        for (final int ticks : Tourelle.CADENCE_TICKS)
        {
            assertEquals(0, ticks % Tourelle.PAS_TICKS, "the server looks every " + Tourelle.PAS_TICKS + " ticks");
        }
    }

    @Test
    void flameAtLevelFiveOnly()
    {
        for (int level = 1; level <= 4; level++)
        {
            assertFalse(Tourelle.enflammee(level), "level " + level);
        }
        assertTrue(Tourelle.enflammee(5));
    }

    @Test
    void onlyFoesAreShot()
    {
        assertTrue(Tourelle.ennemi(Tourelle.Cible.MONSTRE));
        assertTrue(Tourelle.ennemi(Tourelle.Cible.TROUPE_ASSAILLANTE));
        assertTrue(Tourelle.ennemi(Tourelle.Cible.JOUEUR_ASSAILLANT));
        for (final Tourelle.Cible friend : new Tourelle.Cible[] {Tourelle.Cible.CITOYEN, Tourelle.Cible.MEMBRE, Tourelle.Cible.VISITEUR,
          Tourelle.Cible.TROUPE_AUTRE, Tourelle.Cible.NEUTRE})
        {
            assertFalse(Tourelle.ennemi(friend), friend.name());
        }
    }

    @Test
    void playersAreFoesOnlyDuringTheirAssault()
    {
        assertEquals(Tourelle.Cible.MEMBRE, Tourelle.joueur(true, false, false));
        assertEquals(Tourelle.Cible.MEMBRE, Tourelle.joueur(true, true, true), "a member of both colonies is never shot at home");
        assertEquals(Tourelle.Cible.VISITEUR, Tourelle.joueur(false, false, false), "a visitor at peace");
        assertEquals(Tourelle.Cible.VISITEUR, Tourelle.joueur(false, false, true), "a stranger during somebody else's assault");
        assertEquals(Tourelle.Cible.JOUEUR_ASSAILLANT, Tourelle.joueur(false, true, true));
    }

    @Test
    void troopsAreFoesOnlyOfTheColonyTheyAssault()
    {
        assertEquals(Tourelle.Cible.TROUPE_ASSAILLANTE, Tourelle.troupe(7, 7));
        assertEquals(Tourelle.Cible.TROUPE_AUTRE, Tourelle.troupe(8, 7), "a troop marching on a neighbour");
        assertEquals(Tourelle.Cible.TROUPE_AUTRE, Tourelle.troupe(-1, 7), "a free troop (creative)");
    }

    @Test
    void arrowsInTheAirAreCapped()
    {
        final long[] tirs = new long[Tourelle.MAX_FLECHES_TOUR];
        assertEquals(0, Tourelle.enVol(tirs, 1000));
        for (int i = 0; i < Tourelle.MAX_FLECHES_TOUR; i++)
        {
            Tourelle.noter(tirs, 1000 + i);
        }
        assertEquals(Tourelle.MAX_FLECHES_TOUR, Tourelle.enVol(tirs, 1010));
        assertEquals(0, Tourelle.enVol(tirs, 1000 + Tourelle.MAX_FLECHES_TOUR + Tourelle.DUREE_VIE_FLECHE), "all landed");
        Tourelle.noter(tirs, 2000);
        assertEquals(1, Tourelle.enVol(tirs, 2001), "a new shot takes the oldest slot");
    }

    @Test
    void rateReadsInSeconds()
    {
        assertEquals("1 tir / 3 s", Tourelle.cadenceTexte(1));
        assertEquals("2,5 s", Tourelle.secondes(2));
        assertEquals("1 s", Tourelle.secondes(5));
    }
}
