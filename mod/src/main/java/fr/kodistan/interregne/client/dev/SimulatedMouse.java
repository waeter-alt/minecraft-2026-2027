package fr.kodistan.interregne.client.dev;

import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.ClientHooks;

/**
 * A left click on a screen as a real mouse makes it, for the test tools: the NeoForge events {@code MouseHandler} posts
 * around the screen's own handlers ({@code ScreenEvent.MouseButtonPressed.Pre/Post}, {@code MouseButtonReleased.Pre/Post}).
 * Calling {@code screen.mouseClicked} directly would skip them, and with them the tutorial's {@code Overlay}: « Suivant »
 * would never advance and a click outside the lit zone would never be refused (conception 5.17).
 * <p>
 * Used by the {@code tuto*} targets of {@link UiShot}. The other targets keep their direct calls.
 */
public final class SimulatedMouse
{
    private SimulatedMouse()
    {
    }

    /**
     * What became of a click.
     *
     * @param pressed  the press reached the screen (its {@code Pre} event was not canceled)
     * @param released the release reached the screen
     */
    public record Result(boolean pressed, boolean released)
    {
    }

    /**
     * Presses and releases the left button at (x, y), in GUI pixels.
     */
    public static Result click(final Screen screen, final double x, final double y)
    {
        final boolean pressed = press(screen, x, y, 0);
        final boolean released = release(screen, x, y, 0);
        return new Result(pressed, released);
    }

    /**
     * As {@code MouseHandler.onPress}: Pre (canceled = nothing more), the screen's handler, Post.
     */
    private static boolean press(final Screen screen, final double x, final double y, final int button)
    {
        if (ClientHooks.onScreenMouseClickedPre(screen, x, y, button))
        {
            return false;
        }
        final boolean handled = screen.mouseClicked(x, y, button);
        ClientHooks.onScreenMouseClickedPost(screen, x, y, button, handled);
        return true;
    }

    private static boolean release(final Screen screen, final double x, final double y, final int button)
    {
        if (ClientHooks.onScreenMouseReleasedPre(screen, x, y, button))
        {
            return false;
        }
        final boolean handled = screen.mouseReleased(x, y, button);
        ClientHooks.onScreenMouseReleasedPost(screen, x, y, button, handled);
        return true;
    }
}
