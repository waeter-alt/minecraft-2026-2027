package fr.kodistan.interregne.client.tutorial;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Where the player is in the walkthroughs shown now: which explanation sub-steps he has acknowledged with « Suivant ».
 * Pure, without Minecraft, so the rule is tested alone ({@code WalkthroughTest}).
 * <p>
 * Two kinds of sub-steps (conception 2.1):
 * <ul>
 * <li>an <b>explanation</b> is done when « Suivant » was clicked on it, and only so: no hover, no timer;</li>
 * <li>an <b>action</b> is done when the real state says so (a screen, a signal, the server). « Suivant » never validates
 * one: {@link #next} ignores it.</li>
 * </ul>
 * Only the position in a visit under way lives here, in memory. A visit that must be seen only once is remembered by the
 * server ({@code SEEN <id>}), not by this class.
 */
public final class Walkthrough
{
    private final Set<String> acknowledged = new HashSet<>();

    /**
     * The key of a sub-step: {@code guide#index}.
     */
    public static String key(final String guideId, final int index)
    {
        return guideId + "#" + index;
    }

    /**
     * « Suivant » was clicked on this sub-step. Ignored for an action, which only the real action validates.
     *
     * @return whether the sub-step is now acknowledged (false for an action)
     */
    public boolean next(final String guideId, final int index, final boolean explain)
    {
        if (!explain)
        {
            return false;
        }
        acknowledged.add(key(guideId, index));
        return true;
    }

    /**
     * Whether this sub-step is done: an explanation once acknowledged, an action when {@code actionDone} says so.
     */
    public boolean isDone(final String guideId, final int index, final boolean explain, final boolean actionDone)
    {
        return explain ? acknowledged.contains(key(guideId, index)) : actionDone;
    }

    public boolean acknowledged(final String guideId, final int index)
    {
        return acknowledged.contains(key(guideId, index));
    }

    /**
     * Forgets the acknowledgements of one guide, so its visit can be shown again from the start.
     */
    public void forget(final String guideId)
    {
        final String prefix = guideId + "#";
        acknowledged.removeIf(k -> k.startsWith(prefix));
    }

    /**
     * Forgets the acknowledgements whose key ({@code guide#index}) matches, for instance the course's guides of a step
     * left behind.
     */
    public void forgetIf(final Predicate<String> key)
    {
        acknowledged.removeIf(key);
    }

    public void clear()
    {
        acknowledged.clear();
    }
}
