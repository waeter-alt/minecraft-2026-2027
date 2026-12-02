package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildCosts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;

/**
 * The catalogue's card for tracing a path by hand: it sits above the planes of the Aménagements, since a path has no plan to
 * choose. A click opens the build mode in path tracing ({@link BuildMode#openPath()}).
 */
public final class PathCard
{
    public static final int HEIGHT = 32;

    private PathCard()
    {
    }

    public static void render(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final boolean hover)
    {
        Ui.card(graphics, x, y, width, HEIGHT, false, hover, false);
        graphics.renderItem(new ItemStack(Items.DIRT_PATH), x + 5, y + 8);
        graphics.drawString(font, Ui.fit(font, "Tracer un chemin à la main", width - 30), x + 25, y + 6, Palette.INK, false);
        Ui.coin(graphics, x + 25, y + 18, 8);
        graphics.drawString(font, Ui.fit(font, BuildCosts.forPath(1) + " par bloc, 3 de large", width - 40), x + 35, y + 18, Palette.MUTED, false);
    }
}
