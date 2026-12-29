package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildCosts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * The big cards heading the Aménagements, none with a plan to choose: the path traced by hand (a click opens the build mode in path
 * tracing, {@link BuildMode#openPath()}), the terraforming tool ({@link BuildMode#openTerra()}) and the moving of a building
 * ({@link DeplacementMode#ouvrir()}).
 */
public final class PathCard
{
    private static final int PAD = 5;
    /** The smallest height that still holds a small icon, a title on two lines and the line under it. */
    public static final int MIN_HEIGHT = 52;
    public static final int MAX_HEIGHT = 80;
    private static final String PATH_TITLE = "Tracer un chemin";
    private static final String TERRA_TITLE = "Terraformation";
    private static final String MOVE_TITLE = "Déplacer";
    /** The moving card where three do not fit side by side: one line under the two others. */
    public static final int LINE_HEIGHT = 20;

    private PathCard()
    {
    }

    public static void path(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final int height, final boolean hover)
    {
        Ui.card(graphics, x, y, width, height, false, hover, false);
        final int under = head(graphics, font, Items.DIRT_PATH, PATH_TITLE, x, y, width, height, Palette.INK);
        final String text = BuildCosts.forPath(1) + " par bloc";
        final int left = x + (width - font.width(text) - 10) / 2;
        Ui.coin(graphics, left, under, 8);
        graphics.drawString(font, text, left + 10, under, Palette.MUTED, false);
    }

    public static void terraforming(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final int height,
      final boolean hover)
    {
        Ui.card(graphics, x, y, width, height, false, hover, false);
        // No price line: the tool costs nothing; the icon and title stay level with the path's
        head(graphics, font, Items.GRASS_BLOCK, TERRA_TITLE, x, y, width, height, Palette.INK);
    }

    /** Whether « Terraformation » holds whole in a card of this width. */
    public static boolean fits(final Font font, final int width)
    {
        return font.width(TERRA_TITLE) + 2 * PAD <= width;
    }

    public static void moving(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final int height, final boolean hover)
    {
        Ui.card(graphics, x, y, width, height, false, hover, false);
        if (height > LINE_HEIGHT)
        {
            head(graphics, font, Items.PISTON, MOVE_TITLE, x, y, width, height, Palette.INK);
            return;
        }
        final int left = x + (width - 16 - 4 - font.width(MOVE_TITLE)) / 2;
        graphics.renderItem(new ItemStack(Items.PISTON), left, y + (height - 16) / 2);
        graphics.drawString(font, MOVE_TITLE, left + 20, y + (height - 8) / 2, Palette.INK, false);
    }

    /**
     * The icon as large as the card allows, over the title; returns the y of the line under it. Both cards keep room for the
     * longer of the two titles, so that their icons and titles stand at the same heights side by side.
     */
    private static int head(final GuiGraphics graphics, final Font font, final Item item, final String title, final int x, final int y, final int width,
      final int height, final int color)
    {
        final List<FormattedCharSequence> lines = font.split(Component.literal(title), width - 2 * PAD);
        final int reserved = Math.max(font.split(Component.literal(PATH_TITLE), width - 2 * PAD).size(),
          font.split(Component.literal(TERRA_TITLE), width - 2 * PAD).size());
        final int textH = reserved * 10 + 12;
        final int size = Math.max(16, Math.min(40, (height - textH - 2 * PAD) / 8 * 8));
        int ty = y + Math.max(2, (height - size - textH) / 2);
        graphics.pose().pushPose();
        graphics.pose().translate(x + (width - size) / 2f, ty, 0);
        graphics.pose().scale(size / 16f, size / 16f, 1);
        graphics.renderItem(new ItemStack(item), 0, 0);
        graphics.pose().popPose();
        ty += size + 2;
        for (int i = 0; i < lines.size(); i++)
        {
            graphics.drawString(font, lines.get(i), x + (width - font.width(lines.get(i))) / 2, ty + i * 10, color, false);
        }
        return ty + reserved * 10 + 1;
    }
}
