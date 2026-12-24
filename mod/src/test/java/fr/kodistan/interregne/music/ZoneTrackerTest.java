package fr.kodistan.interregne.music;

import fr.kodistan.interregne.zone.DetecteurZone;
import fr.kodistan.interregne.zone.ZoneImperiale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Who owns the music: the city over a colony over survival, with a pause before the normal music comes back.
 */
class ZoneTrackerTest
{
    private static final String OVERWORLD = "minecraft:overworld";
    private static final CityZone CITY = CityZone.square(OVERWORLD, 0, 0, 100);

    private ZoneTracker tracker;

    @BeforeEach
    void fresh()
    {
        tracker = new ZoneTracker();
    }

    private MusicSource at(final double x, final double z, final boolean inColony)
    {
        return tracker.update(CITY, OVERWORLD, x, z, inColony, true, true);
    }

    @Test
    void theZoneIsASquareAroundItsCentre()
    {
        assertTrue(CITY.contains(OVERWORLD, 100, 100, false), "a corner is inside, edges included");
        assertTrue(CITY.contains(OVERWORLD, -100, 0, false));
        assertFalse(CITY.contains(OVERWORLD, 101, 0, false));
        assertFalse(CITY.contains(OVERWORLD, 0, -101, false));
        assertFalse(CITY.contains("minecraft:the_nether", 0, 0, false), "another dimension is never the city");
    }

    @Test
    void theCityBeatsTheColonyBeatsSurvival()
    {
        assertEquals(MusicSource.SURVIVAL, at(500, 500, false));
        assertEquals(MusicSource.COLONY, at(500, 500, true));
        assertEquals(MusicSource.CITY, at(0, 0, true), "a city standing in a colony's zone: the city wins");
        assertEquals(MusicSource.CITY, at(0, 0, false));
    }

    @Test
    void steppingOverTheEdgeDoesNotFlicker()
    {
        assertEquals(MusicSource.CITY, at(99, 0, false));
        assertEquals(MusicSource.CITY, at(105, 0, false), "just past the edge: still the city, no fade out and in");
        assertEquals(MusicSource.CITY, at(100 + CityZone.HYSTERESIS, 0, false));
        for (int i = 1; i < DetecteurZone.DELAI_CITE; i++)
        {
            assertEquals(MusicSource.CITY, at(100 + CityZone.HYSTERESIS + 1, 0, false), "far enough, but not for long enough");
        }
        assertEquals(MusicSource.SURVIVAL, at(100 + CityZone.HYSTERESIS + 1, 0, false), "far enough for a second: outside");
        assertEquals(MusicSource.SURVIVAL, at(105, 0, false), "and coming back needs the real edge, not the margin");
        assertEquals(MusicSource.CITY, at(100, 0, false));
    }

    @Test
    void aSourceWithNothingToPlayNeverWins()
    {
        assertEquals(MusicSource.COLONY, tracker.update(CITY, OVERWORLD, 0, 0, true, false, true), "no city theme yet: the colony pool plays");
        assertEquals(MusicSource.SURVIVAL, tracker.update(CITY, OVERWORLD, 0, 0, true, false, false), "nothing at all: survival music");
        assertEquals(MusicSource.SURVIVAL, tracker.update(null, OVERWORLD, 0, 0, false, true, true), "a world without a city zone has no city music");
    }

    @Test
    void theArenaBeatsTheCityAndTheColony()
    {
        assertEquals(MusicSource.ARENE, tracker.update(CITY, OVERWORLD, 0, 0, true, true, true, false, true, true), "in an arena: its pool, whatever the zone");
        assertEquals(MusicSource.ARENE, tracker.update(null, "interregne:arene_portes", 0, 0, false, false, false, false, true, true));
        assertTrue(tracker.silencesVanilla(), "the arena's music holds Minecraft's back");
        assertEquals(MusicSource.CITY, tracker.update(CITY, OVERWORLD, 0, 0, true, true, true, false, false, true), "out of the arena: the usual order");
    }

    @Test
    void anEmptyArenaPoolNeverWins()
    {
        assertEquals(MusicSource.CITY, tracker.update(CITY, OVERWORLD, 0, 0, true, true, true, false, true, false), "no arena track yet: the next source plays");
        assertEquals(MusicSource.SURVIVAL, tracker.update(null, "interregne:arene_portes", 0, 0, false, false, false, false, true, false), "nothing at all: Minecraft's music");
    }

    @Test
    void minecraftsMusicWaitsAfterAZoneLetGo()
    {
        assertFalse(tracker.silencesVanilla());
        at(0, 0, false);
        assertTrue(tracker.silencesVanilla(), "in the city, Minecraft's music is held back");
        at(500, 500, false);
        assertTrue(tracker.silencesVanilla(), "just left: still held back, the zone's track is fading out");
        for (int i = 0; i < ZoneTracker.RELEASE_HOLD_TICKS - 1; i++)
        {
            at(500, 500, false);
            assertTrue(tracker.silencesVanilla(), "still waiting at tick " + i);
        }
        at(500, 500, false);
        assertFalse(tracker.silencesVanilla(), "then it comes back");
    }

    @Test
    void goingBackIntoAZoneCancelsTheWait()
    {
        at(0, 0, false);
        at(500, 500, false);
        assertNotEquals(0, tracker.holdLeft());
        at(500, 500, true);
        assertEquals(0, tracker.holdLeft());
        assertTrue(tracker.silencesVanilla());
    }

    /** A town founded one block past the domain's limit spreads into it: « Domaine impérial » showed five blocks from its town hall. */
    @Test
    void aTownInTheDomainIsTheTowns()
    {
        assertEquals(MusicSource.DOMAINE, domaine(350, false));
        assertEquals(ZoneImperiale.DOMAINE, tracker.zone());
        for (int i = 0; i <= DetecteurZone.DELAI_DOMAINE; i++)
        {
            domaine(350, true);
        }
        assertEquals(ZoneImperiale.VASTE_MONDE, tracker.zone());
        assertEquals(MusicSource.COLONY, domaine(350, true));
        for (int i = 0; i <= DetecteurZone.DELAI_DOMAINE; i++)
        {
            domaine(350, false);
        }
        assertEquals(ZoneImperiale.DOMAINE, tracker.zone(), "out of the town, still in the domain");
        assertEquals(MusicSource.CITY, domaine(50, true), "the city stays the city");
    }

    private MusicSource domaine(final double x, final boolean inColony)
    {
        return tracker.update(CITY, OVERWORLD, x, 0, inColony, true, true, false, false, false, 300, true);
    }

    @Test
    void leavingAWorldForgetsEverything()
    {
        at(0, 0, false);
        tracker.reset();
        assertEquals(MusicSource.SURVIVAL, tracker.source());
        assertFalse(tracker.silencesVanilla());
        assertFalse(tracker.inCity());
    }
}
