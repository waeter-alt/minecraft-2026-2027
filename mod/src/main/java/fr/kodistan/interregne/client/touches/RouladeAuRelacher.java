package fr.kodistan.interregne.client.touches;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * On Alt the roll starts when the key is let go, not when it goes down: Alt+Tab begins with Alt, and the player rolled
 * before leaving the game. A press during which the window lost the focus never rolls. Any other key rolls at once, as
 * Combat Roll does.
 */
public final class RouladeAuRelacher
{
    private static boolean appui;
    private static int dernier = Integer.MIN_VALUE;

    private RouladeAuRelacher()
    {
    }

    /** The answer Combat Roll waits for from its key, asked once a tick in the world, no screen open. */
    public static boolean part(final KeyMapping roulade, final int tick)
    {
        final InputConstants.Key key = roulade.getKey();
        if (key.getType() != InputConstants.Type.KEYSYM || key.getValue() != GLFW.GLFW_KEY_LEFT_ALT && key.getValue() != GLFW.GLFW_KEY_RIGHT_ALT)
        {
            return roulade.isDown();
        }
        // A screen was open since the last time: what was pressed before it is forgotten
        appui &= tick - dernier == 1;
        dernier = tick;
        while (roulade.consumeClick())
        {
            appui = true;
        }
        if (!appui || roulade.isDown())
        {
            return false;
        }
        appui = false;
        return true;
    }

    /** The window lost the focus: GLFW then lets every key go, which is not the player's doing. */
    public static void perdue(final KeyMapping roulade)
    {
        appui = false;
        while (roulade.consumeClick())
        {
            // pressed since the last tick
        }
    }
}
