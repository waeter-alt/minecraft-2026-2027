package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.PiegeGimmick.SurgeOrder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The order in which the Surge fires the Piège's traps by itself (retours 2, point 5): the lab and the roof in turn, the
 * traps not yet fired first, the running ones passed over, so that every roof trap fires during a Surge.
 */
class PiegeSurgeOrderTest
{
    private static final List<String> LAB = List.of("trappe_noyau", "marteaux_nord", "marteaux_sud", "gaz_experiences", "flechettes_bibliotheque",
      "ressort_labo");
    private static final List<String> ROOF = List.of("toit_flechettes_ouest", "toit_gaz_est", "toit_trappe_ouest");

    /** A Surge as PiegeGimmick runs it: a fired trap to the end of its group's order, the alternation moved only in turn. */
    private static final class Surge
    {
        final List<String> lab = new ArrayList<>(LAB);
        final List<String> roof = new ArrayList<>(ROOF);
        final Set<String> fired = new HashSet<>();
        final List<SurgeOrder.Pick> shots = new ArrayList<>();
        Boolean lastRoof;

        SurgeOrder.Pick shoot(final Set<String> running)
        {
            final SurgeOrder.Pick pick = SurgeOrder.next(lab, roof, fired, running, lastRoof);
            assertNotNull(pick, "aucun piège choisi");
            fired.add(pick.id());
            if (pick.inTurn())
            {
                lastRoof = pick.roof();
            }
            final List<String> order = pick.roof() ? roof : lab;
            order.remove(pick.id());
            order.add(pick.id());
            shots.add(pick);
            return pick;
        }
    }

    @Test
    void theLabAndTheRoofTakeTurnsTheLabFirst()
    {
        final Surge surge = new Surge();
        for (int i = 0; i < 7; i++)
        {
            final SurgeOrder.Pick pick = surge.shoot(Set.of());
            assertEquals(i % 2 == 1, pick.roof(), "tir " + i + " : " + pick);
            assertTrue(pick.inTurn());
        }
    }

    @Test
    void aTrapNotYetFiredComesFirst()
    {
        final Surge surge = new Surge();
        // 6 shots on the lab's side: its 6 traps, each once
        final Set<String> lab = new HashSet<>();
        for (int i = 0; i < 12; i++)
        {
            final SurgeOrder.Pick pick = surge.shoot(Set.of());
            if (!pick.roof())
            {
                assertTrue(lab.add(pick.id()), "le labo retire " + pick.id() + " avant d'avoir tout tiré");
            }
        }
        assertEquals(new HashSet<>(LAB), lab);
        // the 6 roof shots: the 3 roof traps, then again in the same order
        final List<String> roof = surge.shots.stream().filter(SurgeOrder.Pick::roof).map(SurgeOrder.Pick::id).toList();
        assertEquals(new HashSet<>(ROOF), new HashSet<>(roof.subList(0, 3)));
        assertEquals(roof.subList(0, 3), roof.subList(3, 6));
    }

    @Test
    void aConsolePullBeforeItsTurnCountsAsFired()
    {
        final Surge surge = new Surge();
        surge.fired.add("toit_gaz_est");
        surge.shoot(Set.of());
        final SurgeOrder.Pick first = surge.shoot(Set.of());
        assertTrue(first.roof());
        assertFalse(first.id().equals("toit_gaz_est"), "le gaz du toit, tiré à la console, repasse avant les autres");
    }

    @Test
    void theRunningTrapsArePassedOverAndTheWholeGroupRunningKeepsTheTurn()
    {
        final Surge surge = new Surge();
        surge.shoot(Set.of());
        // the roof's turn, all three running: the lab gives the shot, and the roof keeps its turn
        final SurgeOrder.Pick lent = surge.shoot(Set.copyOf(ROOF));
        assertFalse(lent.roof());
        assertFalse(lent.inTurn());
        final SurgeOrder.Pick next = surge.shoot(Set.of("toit_flechettes_ouest"));
        assertTrue(next.roof(), "le toit a perdu son tour");
        assertFalse(next.id().equals("toit_flechettes_ouest"), "un piège en cours est choisi");
        assertNull(SurgeOrder.next(LAB, ROOF, Set.of(), concat(LAB, ROOF), null), "un piège en cours est choisi quand tous le sont");
    }

    /**
     * A 15 s Surge: a shot every 40 ticks from +20, so 7 shots. A player pulls the roof's gas 1 tick before the first,
     * and the roof traps run 60 ticks once fired (signal and effect): every roof trap still fires at least once.
     */
    @Test
    void everyRoofTrapFiresDuringASurge()
    {
        final Surge surge = new Surge();
        final java.util.Map<String, Integer> runningUntil = new java.util.HashMap<>();
        surge.fired.add("toit_gaz_est");
        runningUntil.put("toit_gaz_est", 19 + 60);
        final Set<String> roofFired = new HashSet<>(Set.of("toit_gaz_est"));
        int shots = 0;
        for (int t = 20; t < 15 * 20; t += 40)
        {
            final int now = t;
            final Set<String> running = new HashSet<>();
            runningUntil.forEach((id, until) -> {
                if (now < until)
                {
                    running.add(id);
                }
            });
            final SurgeOrder.Pick pick = surge.shoot(running);
            runningUntil.put(pick.id(), now + 60);
            if (pick.roof())
            {
                roofFired.add(pick.id());
            }
            shots++;
        }
        assertEquals(7, shots);
        assertTrue(surge.shots.stream().filter(SurgeOrder.Pick::roof).count() >= 3, "moins de 3 tirs sur le toit : " + surge.shots);
        assertEquals(new HashSet<>(ROOF), roofFired, "un piège du toit n'est jamais parti : " + surge.shots);
    }

    @Test
    void withoutRoofEveryShotGoesToTheLab()
    {
        final List<String> none = List.of();
        Boolean last = null;
        final Set<String> fired = new HashSet<>();
        for (int i = 0; i < 6; i++)
        {
            final SurgeOrder.Pick pick = SurgeOrder.next(LAB, none, fired, Set.of(), last);
            assertNotNull(pick);
            assertFalse(pick.roof());
            assertTrue(fired.add(pick.id()), "le labo seul repasse " + pick.id() + " avant d'avoir tout tiré");
            if (pick.inTurn())
            {
                last = pick.roof();
            }
        }
    }

    private static Set<String> concat(final List<String> a, final List<String> b)
    {
        final Set<String> all = new HashSet<>(a);
        all.addAll(b);
        return all;
    }
}
