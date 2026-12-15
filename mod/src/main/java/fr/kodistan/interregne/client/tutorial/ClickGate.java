package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which mouse clicks reach a guided screen during the tutorial (conception 2.2). Pure, without Minecraft
 * ({@code ClickGateTest}); the overlay feeds it the frame it drew and cancels the screen events it refuses.
 * <p>
 * Rules, for a screen that shows a guide (a screen without one is never locked):
 * <ul>
 * <li>« Suivant » and « Passer le tuto » are <b>taken by the bubble</b>: the click never reaches the screen below, press
 * and release, and the overlay does the action itself. A click elsewhere on the bubble is taken too, without action;</li>
 * <li>an <b>explanation</b>: only « Suivant » passes, the lit zone included, so a click on a tab shown for reading does not
 * turn the page and break the visit;</li>
 * <li>an <b>action</b>: a click in the lit zone passes, any other is refused. A target expected but absent (anchor not
 * marked, or scrolled out of its area) locks nothing: a wrong anchor must never trap the player;</li>
 * <li>an action of the <b>build mode</b>: the screen has no window, and a ghost badly placed must be fixable. The allowed
 * area is the whole screen minus what the mode draws over the world ({@code occupied}), plus the Reprendre / Valider dock
 * and the Catalogue button ({@code buildAllowed}).</li>
 * </ul>
 * <b>One verdict per click.</b> It is given on the press and kept for that button: the drags and the release follow it,
 * whatever the tutorial did meanwhile, and it is forgotten on the release. Otherwise a click on the target that moves the
 * sub-step on between press and release would lose its release, and the screen's drag state (scroll bar, tree panning)
 * would stay stuck.
 * <p>
 * The mouse wheel is not judged here: it always passes. Escape always passes too ({@link #allowsKey}).
 */
public final class ClickGate
{
    /** What happens to a click. */
    public enum Verdict
    {
        /** It reaches the screen. */
        PASS,
        /** Refused: outside the lit zone, or on the bubble's body. */
        BLOCK,
        /** Taken by the bubble's « Suivant »: the overlay advances the walkthrough. */
        NEXT,
        /** Taken by the bubble's « Passer le tuto »: the overlay skips the tutorial. */
        SKIP;

        /**
         * Whether the screen event is cancelled.
         */
        public boolean cancels()
        {
            return this != PASS;
        }
    }

    /**
     * What the overlay drew this frame, in GUI units.
     *
     * @param guided       whether a guide is shown on this screen; false lets everything through
     * @param explain      an explanation sub-step (only « Suivant » passes) rather than an action
     * @param spot         the lit zone, or null when the anchor is absent, scrolled out, or the step has none
     * @param bubble       the bubble, or null
     * @param next         its « Suivant » button, or null (an action has none)
     * @param skip         its « Passer le tuto » link, or null
     * @param buildMode    the screen is the build mode
     * @param occupied     what the build mode draws over the world (key card, information panels)
     * @param buildAllowed what stays clickable in the build mode even over {@code occupied}: the dock, the Catalogue button
     */
    public record Frame(boolean guided, boolean explain, @Nullable Box spot, @Nullable Box bubble, @Nullable Box next, @Nullable Box skip,
      boolean buildMode, List<Box> occupied, List<Box> buildAllowed)
    {
        public Frame
        {
            occupied = occupied == null ? List.of() : List.copyOf(occupied);
            buildAllowed = buildAllowed == null ? List.of() : List.copyOf(buildAllowed);
        }

        /** A screen without a guide. */
        public static final Frame NONE = new Frame(false, false, null, null, null, null, false, List.of(), List.of());

        /**
         * A guided window (not the build mode).
         */
        public static Frame window(final boolean explain, @Nullable final Box spot, @Nullable final Box bubble, @Nullable final Box next, @Nullable final Box skip)
        {
            return new Frame(true, explain, spot, bubble, next, skip, false, List.of(), List.of());
        }

        /**
         * The guided build mode.
         */
        public static Frame build(final boolean explain, @Nullable final Box bubble, @Nullable final Box next, @Nullable final Box skip, final List<Box> occupied,
          final List<Box> buildAllowed)
        {
            return new Frame(true, explain, null, bubble, next, skip, true, occupied, buildAllowed);
        }
    }

    /** The verdict of each button pressed and not yet released. */
    private final Map<Integer, Verdict> held = new HashMap<>();

    /**
     * The verdict for a click at (x, y) on this frame, alone (no memory of the press).
     */
    public static Verdict judge(final Frame f, final int button, final double x, final double y)
    {
        if (!f.guided())
        {
            return Verdict.PASS;
        }
        if (f.skip() != null && f.skip().contains(x, y))
        {
            return button == 0 ? Verdict.SKIP : Verdict.BLOCK;
        }
        if (f.next() != null && f.next().contains(x, y))
        {
            return button == 0 ? Verdict.NEXT : Verdict.BLOCK;
        }
        if (f.bubble() != null && f.bubble().contains(x, y))
        {
            return Verdict.BLOCK;
        }
        if (f.explain())
        {
            return Verdict.BLOCK;
        }
        if (f.buildMode())
        {
            for (final Box b : f.buildAllowed())
            {
                if (b.contains(x, y))
                {
                    return Verdict.PASS;
                }
            }
            for (final Box b : f.occupied())
            {
                if (b.contains(x, y))
                {
                    return Verdict.BLOCK;
                }
            }
            return Verdict.PASS;
        }
        if (f.spot() == null)
        {
            return Verdict.PASS;
        }
        return f.spot().contains(x, y) ? Verdict.PASS : Verdict.BLOCK;
    }

    /**
     * A button pressed: judged now, the verdict kept until its release.
     */
    public Verdict press(final int button, final double x, final double y, final Frame f)
    {
        final Verdict v = judge(f, button, x, y);
        held.put(button, v);
        return v;
    }

    /**
     * A drag with this button: the press's verdict (a drag without a press seen passes).
     */
    public Verdict drag(final int button)
    {
        return held.getOrDefault(button, Verdict.PASS);
    }

    /**
     * This button released: the press's verdict, then forgotten (a release without a press seen passes).
     */
    public Verdict release(final int button)
    {
        final Verdict v = held.remove(button);
        return v == null ? Verdict.PASS : v;
    }

    /**
     * Forgets every press, for instance when the tutorial is skipped.
     */
    public void reset()
    {
        held.clear();
    }

    /**
     * Whether a key reaches a screen: Escape always (the player is never trapped), everything in the build mode (camera,
     * rotation, Entrée = Valider) and on unguided screens; on a guided window only while the target is a text field.
     */
    public static boolean allowsKey(final boolean escape, final Frame f, final boolean typingTarget)
    {
        return escape || !f.guided() || f.buildMode() || typingTarget && !f.explain();
    }
}
