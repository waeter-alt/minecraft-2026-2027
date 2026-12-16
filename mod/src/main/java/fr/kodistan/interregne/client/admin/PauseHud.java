package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * A small amber plate at the top of the screen while the Intendance pauses the game, so nobody wonders why the tithe
 * or a war notice stands still. Hidden in an arena, which keeps running during the pause.
 */
public final class PauseHud
{
    static final String TEXT = "⏸ Jeu en pause";

    private PauseHud()
    {
    }

    static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!ClientAdmin.paused() || mc.player == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()
            || fr.kodistan.interregne.client.arena.ClientArena.inArena())
        {
            return;
        }
        final Font font = mc.font;
        final int width = font.width(TEXT) + 10;
        final int x = (graphics.guiWidth() - width) / 2;
        final int y = 3;
        Ui.plate(graphics, x, y, x + width, y + 13, Palette.AMBER_SOFT, Palette.AMBER, Palette.AMBER_SOFT);
        graphics.drawString(font, TEXT, x + 5, y + 3, Palette.AMBER_TEXT, false);
    }
}
