package fr.kodistan.interregne.arena.gimmick;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The calendar of the periodic events of the open arena (mod/docs/arenes-gameplay.md, 2.2), pure logic, in ticks:
 * each event rests a random time within its bounds, then is announced ({@link Phase#WARNING}, its countdown), then
 * runs ({@link Phase#ACTIVE}), then ends ({@link Phase#END}) and rests again. Two events never overlap: one that falls
 * due while another runs waits for it, then for {@link #GAP_TICKS} more.
 */
public final class ArenaEventClock
{
    /** Where an event stands. {@code END} is only ever a transition: the event is at rest again. */
    public enum Phase
    {
        WARNING,
        ACTIVE,
        END
    }

    /**
     * One periodic event.
     *
     * @param minRestTicks shortest time between the end of one and the warning of the next
     * @param maxRestTicks longest one
     * @param warningTicks the announced countdown; 0 starts it at once
     */
    public record Spec(String id, int minRestTicks, int maxRestTicks, int warningTicks, int durationTicks)
    {
        public Spec
        {
            if (minRestTicks < 1 || maxRestTicks < minRestTicks || warningTicks < 0 || durationTicks < 1)
            {
                throw new IllegalArgumentException("événement " + id + " : durées incohérentes");
            }
        }

        /**
         * An event every {@code periodSeconds} ± {@code jitter} (a share of it), the rest counted between the end of one and
         * the warning of the next.
         */
        public static Spec around(final String id, final int periodSeconds, final double jitter, final int warningSeconds, final int durationSeconds)
        {
            final int period = Math.max(1, periodSeconds) * 20;
            final int spread = (int) Math.round(period * Math.max(0, Math.min(0.9, jitter)));
            return new Spec(id, Math.max(1, period - spread), Math.max(1, period + spread), Math.max(0, warningSeconds) * 20,
              Math.max(1, durationSeconds) * 20);
        }

        /** An event every {@code minSeconds} to {@code maxSeconds}. */
        public static Spec between(final String id, final int minSeconds, final int maxSeconds, final int warningSeconds, final int durationSeconds)
        {
            final int min = Math.max(1, Math.min(minSeconds, maxSeconds)) * 20;
            final int max = Math.max(1, Math.max(minSeconds, maxSeconds)) * 20;
            return new Spec(id, min, max, Math.max(0, warningSeconds) * 20, Math.max(1, durationSeconds) * 20);
        }
    }

    /** An event that changed phase during a tick. */
    public record Transition(String event, Phase phase)
    {
    }

    /**
     * What runs now.
     *
     * @param event      the event running, empty at rest
     * @param phase      WARNING or ACTIVE, null at rest
     * @param ticksLeft  ticks before the next phase
     * @param phaseTicks the whole length of this phase
     */
    public record Status(String event, Phase phase, int ticksLeft, int phaseTicks)
    {
        public static final Status REST = new Status("", null, 0, 0);

        public boolean running()
        {
            return phase != null;
        }
    }

    /** After an event ends, another one that fell due waits this long. */
    public static final int GAP_TICKS = 10 * 20;

    private final List<Spec> specs;
    private final int[] due;
    private final Random random;
    private int running = -1;
    private Phase phase;
    private int left;

    /** Every event starts with a full rest drawn in its bounds. */
    public ArenaEventClock(final List<Spec> specs, final Random random)
    {
        this.specs = List.copyOf(specs);
        this.random = random;
        this.due = new int[this.specs.size()];
        for (int i = 0; i < due.length; i++)
        {
            due[i] = rest(this.specs.get(i));
        }
    }

    public List<Spec> specs()
    {
        return specs;
    }

    private int rest(final Spec spec)
    {
        return spec.minRestTicks() + (spec.maxRestTicks() > spec.minRestTicks() ? random.nextInt(spec.maxRestTicks() - spec.minRestTicks() + 1) : 0);
    }

    /** Ticks before this event's warning; 0 while it runs or waits for another to end. */
    public int dueIn(final String id)
    {
        final int index = index(id);
        if (index < 0)
        {
            throw new IllegalArgumentException("événement inconnu : " + id);
        }
        return index == running ? 0 : Math.max(0, due[index]);
    }

    /**
     * The next event to start.
     *
     * @param ticks        before it is active, its warning included
     * @param warningTicks the whole length of its warning
     */
    public record Next(String event, int ticks, int warningTicks)
    {
    }

    /**
     * The event announced now, else the first to fall due (the first declared when two do together); null while one is
     * active, whose end moves the others, and for a clock without events.
     */
    @Nullable
    public Next next()
    {
        if (running >= 0)
        {
            final Spec spec = specs.get(running);
            return phase == Phase.WARNING ? new Next(spec.id(), left, spec.warningTicks()) : null;
        }
        int first = -1;
        for (int i = 0; i < due.length; i++)
        {
            if (first < 0 || due[i] < due[first])
            {
                first = i;
            }
        }
        return first < 0 ? null : new Next(specs.get(first).id(), due[first] + specs.get(first).warningTicks(), specs.get(first).warningTicks());
    }

    public Status status()
    {
        if (running < 0)
        {
            return Status.REST;
        }
        final Spec spec = specs.get(running);
        return new Status(spec.id(), phase, left, phase == Phase.WARNING ? spec.warningTicks() : spec.durationTicks());
    }

    /** Moves the clock {@code ticks} ticks on and gives the phases entered on the way, in order. */
    public List<Transition> tick(final int ticks)
    {
        final List<Transition> transitions = new ArrayList<>();
        for (int t = 0; t < ticks; t++)
        {
            step(transitions);
        }
        return transitions;
    }

    private void step(final List<Transition> transitions)
    {
        for (int i = 0; i < due.length; i++)
        {
            if (i != running && due[i] > 0)
            {
                due[i]--;
            }
        }
        if (running >= 0)
        {
            left--;
            if (left <= 0)
            {
                advance(transitions);
            }
            return;
        }
        for (int i = 0; i < due.length; i++)
        {
            if (due[i] <= 0)
            {
                start(i, transitions);
                return;
            }
        }
    }

    private void start(final int index, final List<Transition> transitions)
    {
        running = index;
        final Spec spec = specs.get(index);
        if (spec.warningTicks() > 0)
        {
            phase = Phase.WARNING;
            left = spec.warningTicks();
            transitions.add(new Transition(spec.id(), Phase.WARNING));
        }
        else
        {
            phase = Phase.ACTIVE;
            left = spec.durationTicks();
            transitions.add(new Transition(spec.id(), Phase.ACTIVE));
        }
    }

    private void advance(final List<Transition> transitions)
    {
        final Spec spec = specs.get(running);
        if (phase == Phase.WARNING)
        {
            phase = Phase.ACTIVE;
            left = spec.durationTicks();
            transitions.add(new Transition(spec.id(), Phase.ACTIVE));
            return;
        }
        end(transitions);
    }

    private void end(final List<Transition> transitions)
    {
        final int ended = running;
        final Spec spec = specs.get(ended);
        due[ended] = rest(spec);
        running = -1;
        phase = null;
        left = 0;
        for (int i = 0; i < due.length; i++)
        {
            if (i != ended)
            {
                due[i] = Math.max(due[i], GAP_TICKS);
            }
        }
        transitions.add(new Transition(spec.id(), Phase.END));
    }

    /**
     * Forces an event into a phase now ({@code /arene dev evenement}): WARNING or ACTIVE ends the one running first (its
     * END comes before), END ends it if it runs. The events at rest keep their own countdown.
     *
     * @return the transitions, in order; empty when nothing changed
     */
    public List<Transition> force(final String id, final Phase target)
    {
        final int index = index(id);
        if (index < 0)
        {
            throw new IllegalArgumentException("événement inconnu : " + id);
        }
        final List<Transition> transitions = new ArrayList<>();
        if (target == Phase.END)
        {
            if (running == index)
            {
                end(transitions);
            }
            return transitions;
        }
        final boolean warningToActive = running == index && phase == Phase.WARNING && target == Phase.ACTIVE;
        if (running >= 0 && !warningToActive)
        {
            end(transitions);
        }
        final Spec spec = specs.get(index);
        if (running == index)
        {
            // From its warning straight to its active phase
            phase = Phase.ACTIVE;
            left = spec.durationTicks();
            transitions.add(new Transition(spec.id(), Phase.ACTIVE));
            return transitions;
        }
        running = index;
        phase = target;
        left = target == Phase.WARNING ? Math.max(1, spec.warningTicks()) : spec.durationTicks();
        transitions.add(new Transition(spec.id(), target));
        return transitions;
    }

    /** Ends whatever runs (the arena closes): its END, so that its effects are taken away. */
    public List<Transition> stop()
    {
        final List<Transition> transitions = new ArrayList<>();
        if (running >= 0)
        {
            end(transitions);
        }
        return transitions;
    }

    private int index(final String id)
    {
        for (int i = 0; i < specs.size(); i++)
        {
            if (specs.get(i).id().equals(id))
            {
                return i;
            }
        }
        return -1;
    }
}
