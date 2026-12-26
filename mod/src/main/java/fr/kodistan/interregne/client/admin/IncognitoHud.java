package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** The admin in an arena always reads that nobody sees him: a small plate just over the hotbar. */
public final class IncognitoHud
{
    static final String TEXT = "Invisible";

    private IncognitoHud()
    {
    }

    static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!ClientArena.incognito() || mc.player == null || mc.options.hideGui)
        {
            return;
        }
        final Font font = mc.font;
        final int width = font.width(TEXT) + 10;
        final int x = (graphics.guiWidth() - width) / 2;
        final int y = graphics.guiHeight() - 38;
        Ui.plate(graphics, x, y, x + width, y + 13, Palette.AMBER_SOFT, Palette.AMBER, Palette.AMBER_SOFT);
        graphics.drawString(font, TEXT, x + 5, y + 3, Palette.AMBER_TEXT, false);
    }
}
