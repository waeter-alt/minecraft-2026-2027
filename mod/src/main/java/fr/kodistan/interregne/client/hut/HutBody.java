package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ui.Icon;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * The middle column of a building's hut window when the building has a body of its own (the warehouse's stock, the bank's
 * treasury…), in place of workers and production. The header, the left navigation and the right column (level, upgrade)
 * stay the hut window's. The overview shows the tab {@code ""}; {@link #tabs} adds more entries under it in the navigation.
 */
public interface HutBody
{
    /**
     * A page of the body, shown under "Vue d'ensemble" in the left navigation.
     */
    record Tab(String key, String label, Icon icon)
    {
    }

    /**
     * The window opens on this building, whatever opened it (the hut block, the colony hub, a citizen's sheet): once per
     * window, not again when it lays itself out anew. A body that shows the server's answer asks for it here.
     */
    default void opened(final IBuildingView building)
    {
    }

    /**
     * The pages after the overview.
     */
    default List<Tab> tabs(final IBuildingView building)
    {
        return List.of();
    }

    /**
     * Draws a page from {@code y}, clipped and scrolled by the window; returns the y below it.
     */
    int render(BodyKit kit, GuiGraphics graphics, int mouseX, int mouseY, String tab, IBuildingView building, int x, int y, int width);

    /**
     * Every tick while the window is open: ask the server again, count down.
     */
    default void tick(final IBuildingView building)
    {
    }

    /**
     * Whether a page draws the typed-amount field (so the window creates it).
     */
    default boolean wantsField()
    {
        return false;
    }

    /**
     * Whether the overview keeps the hut window's own state, workers and requests under the body (a hut with a worker,
     * hired there): otherwise the body is the whole middle column.
     */
    default boolean keepsWorkers()
    {
        return false;
    }

    /**
     * What the next level brings, one line each, in the right column in place of the work speed; null for the default.
     */
    @Nullable
    default List<String> upgradeGains(final IBuildingView building, final int target)
    {
        return null;
    }

    /**
     * Fields of the body's own (typed settings…), made again each time the window lays itself out; the body places,
     * shows and draws them in {@link #render}.
     */
    default void widgets(final Font font, final Consumer<EditBox> add)
    {
    }

    /**
     * Whether the body is busy with something on screen (a mini-game): the window keeps its column at the top, unscrolled.
     */
    default boolean busy()
    {
        return false;
    }

    /**
     * Whether the body takes the whole screen for now (a mini-game too cramped beside the window's columns): the frame,
     * header and side column are not drawn, the body is laid out centred over the screen.
     */
    default boolean fullscreen()
    {
        return false;
    }

    /**
     * Whether the body holds the mouse (captured, no cursor): every click and key goes to it, and nothing else of the
     * window reacts to the hidden cursor.
     */
    default boolean capturing()
    {
        return false;
    }

    /**
     * A click anywhere in the window, before its own buttons; true when the body took it.
     */
    default boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        return false;
    }

    /**
     * Escape was pressed; true when the body used it (to stop a game) rather than let the window close.
     */
    default boolean escape()
    {
        return false;
    }

    /**
     * The window is closing or giving way to another: let go of whatever the body holds (the mouse).
     */
    default void removed()
    {
    }
}
