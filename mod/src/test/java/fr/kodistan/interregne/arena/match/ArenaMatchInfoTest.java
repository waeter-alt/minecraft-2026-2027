package fr.kodistan.interregne.arena.match;

import fr.kodistan.interregne.arena.ArenaAirdrops;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock.Phase;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock.Spec;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The next event and the crates as the match screen gets them: game times, which stay the same while time passes. */
class ArenaMatchInfoTest
{
    private static final Spec ERUPTION = new Spec("eruption", 1000, 1000, 200, 400);
    private static final Spec FRENZY = new Spec("frenesie", 3000, 3000, 200, 400);

    private static CompoundTag next(final ArenaEventClock clock, final long time)
    {
        final CompoundTag extra = new CompoundTag();
        ArenaMatchInfo.next(extra, clock.next(), time);
        return extra;
    }

    private static void assertNext(final String id, final long at, final CompoundTag extra)
    {
        assertEquals(id, extra.getCompound(MatchKeys.PROCHAIN).getString(MatchKeys.ID));
        assertEquals(at, extra.getCompound(MatchKeys.PROCHAIN).getLong(MatchKeys.A));
        assertEquals(200, extra.getInt(MatchKeys.PREAVIS));
    }

    @Test
    void theNextEventIsToldByTheTimeItStarts()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(FRENZY, ERUPTION), new Random(1));
        assertNext("eruption", 50_000 + 1200, next(clock, 50_000));
        // The same time all along, notice included
        for (int t = 1; t < 1200; t++)
        {
            clock.tick(1);
            assertNext("eruption", 50_000 + 1200, next(clock, 50_000 + t));
        }
        clock.tick(1);
        assertEquals(Phase.ACTIVE, clock.status().phase(), "the event starts at the time told");
    }

    @Test
    void theFirstDeclaredWinsATie()
    {
        final Spec twin = new Spec("frenesie", 1000, 1000, 200, 400);
        assertNext("eruption", 1200, next(new ArenaEventClock(List.of(ERUPTION, twin), new Random(1)), 0));
        assertNext("frenesie", 1200, next(new ArenaEventClock(List.of(twin, ERUPTION), new Random(1)), 0));
    }

    @Test
    void nothingIsNextWhileOneIsActiveNorWithoutEvents()
    {
        final ArenaEventClock clock = new ArenaEventClock(List.of(ERUPTION, FRENZY), new Random(1));
        clock.tick(1200);
        assertTrue(next(clock, 1200).isEmpty());
        clock.tick(400);
        assertNext("eruption", 1600 + 1000 + 200, next(clock, 1600));
        assertTrue(next(new ArenaEventClock(List.of(), new Random(1)), 0).isEmpty());
    }

    @Test
    void theCratesKeepTheirPlaceTheirTimeAndTheirStage()
    {
        final CompoundTag extra = new CompoundTag();
        ArenaMatchInfo.crates(extra, List.of());
        assertFalse(extra.contains(MatchKeys.COFFRES));
        ArenaMatchInfo.crates(extra, List.of(new ArenaAirdrops.Crate(new BlockPos(1, 2, 3), 900, ArenaAirdrops.Stage.ANNOUNCED),
          new ArenaAirdrops.Crate(new BlockPos(4, 5, 6), 300, ArenaAirdrops.Stage.LANDED)));
        final var list = extra.getList(MatchKeys.COFFRES, Tag.TAG_COMPOUND);
        assertEquals(2, list.size());
        assertEquals(900, list.getCompound(0).getLong(MatchKeys.A));
        assertEquals(MatchKeys.ANNONCE, list.getCompound(0).getString(MatchKeys.ETAT));
        assertEquals(6, list.getCompound(1).getInt(MatchKeys.Z));
        assertEquals(MatchKeys.AU_SOL, list.getCompound(1).getString(MatchKeys.ETAT));
    }
}
