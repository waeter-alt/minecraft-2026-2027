package fr.kodistan.interregne.client.arena;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/**
 * One element of the lots 5 to 8 HUD (mod/docs/arenes-gameplay.md, 2.5 and 12), drawn by {@link GimmickHudLayer} while
 * the player is in an arena. Each feature adds its own from its client parts ({@link GimmickHudLayer#add}), in its own
 * file. Parts of one anchor stack, in their {@link #order}, so that two of them never overlap:
 * <ul>
 *   <li>{@link Anchor#TOP_CENTER}: from the top down (event banner, then objective);</li>
 *   <li>{@link Anchor#ABOVE_HOTBAR}: from just above the health and food bars up (safe zone bar);</li>
 *   <li>{@link Anchor#FREE}: draws where it wants (arrows at the edge, hit marker on the crosshair), given 0.</li>
 * </ul>
 */
public interface HudPart
{
    enum Anchor
    {
        TOP_CENTER,
        ABOVE_HOTBAR,
        FREE
    }

    Anchor anchor();

    /** Lower first: nearer the anchor. */
    default int order()
    {
        return 0;
    }

    /**
     * Draws the part, in GUI coordinates.
     *
     * @param y for {@link Anchor#TOP_CENTER} the top it starts at, for {@link Anchor#ABOVE_HOTBAR} the bottom it must stay
     *          above, 0 for {@link Anchor#FREE}
     * @return the height it took (0 when it drew nothing), so that the next part of its anchor goes after it
     */
    int render(GuiGraphics graphics, DeltaTracker delta, int y);
}
