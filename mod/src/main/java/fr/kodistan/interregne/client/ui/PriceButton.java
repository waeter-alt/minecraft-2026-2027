package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.client.dev.PlayDriver;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The price inside the button, shared by every window that sells or buys (mémoire « prix dans le bouton ») : verb, coin
 * and figure, green when it can be done; grey otherwise, with what the player has / what it costs in red when money is
 * what lacks. A sale shows what the player will receive, « +N », never in red. When room is short the verb goes first,
 * then « a / coût » becomes the cost alone.
 */
public final class PriceButton
{
    public static final int H = 18;
    private static final int ICON = 12;

    private PriceButton()
    {
    }

    /**
     * @param have    what the player holds (ignored for a sale)
     * @param earning a sale: the figure is what the player receives
     */
    public static void draw(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final int height, final String verb,
      final long cost, final long have, final boolean enabled, final boolean earning, final boolean hover)
    {
        draw(graphics, font, x, y, width, height, verb, cost, have, enabled, earning, hover, false);
    }

    /** @param danger paid, but it destroys: the red of {@link Ui.ButtonStyle#DANGER} instead of the green. */
    static void draw(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final int height, final String verb,
      final long cost, final long have, final boolean enabled, final boolean earning, final boolean hover, final boolean danger)
    {
        PlayDriver.seen(verb.isEmpty() ? Wallet.format(cost) : verb, x, y, width, height, enabled);
        if (enabled && danger)
        {
            final int fill = hover ? Palette.RED_SOFT : Palette.PAPER_LIGHT;
            Ui.plate(graphics, x, y, x + width, y + height, fill, Palette.RED, fill);
        }
        else if (enabled)
        {
            Ui.plate(graphics, x, y, x + width, y + height, hover ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        }
        else
        {
            Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        final boolean short_ = !earning && have < cost;
        final String full = (earning ? "+" : "") + Wallet.format(cost);
        String shownVerb = verb;
        String figure = short_ ? Wallet.format(have) + " / " + Wallet.format(cost) : full;
        while (width(font, shownVerb, figure) > width - 8)
        {
            if (!shownVerb.isEmpty())
            {
                shownVerb = "";
            }
            else if (!figure.equals(full))
            {
                figure = full;
            }
            else
            {
                break;
            }
        }
        final Component verbText = Component.literal(shownVerb).withStyle(ChatFormatting.BOLD);
        int cx = x + (width - width(font, shownVerb, figure)) / 2;
        final int textY = y + (height - 8) / 2;
        if (!shownVerb.isEmpty())
        {
            graphics.drawString(font, verbText, cx, textY, !enabled ? Palette.MUTED : danger ? Palette.RED : Palette.GREEN_TEXT, false);
            cx += font.width(verbText) + 5;
        }
        Ui.coinTight(graphics, cx, y + (height - ICON) / 2, ICON);
        cx += ICON + 3;
        graphics.drawString(font, figure, cx, textY, short_ || enabled && danger ? Palette.RED : enabled ? Palette.GREEN_TEXT : Palette.INK, false);
    }

    /**
     * A purchase in the imperial city, paid by carried gold then the Imperial Bank: when only the bank's fee cannot be paid,
     * the figure in red counts it (« 1 000 / 1 020 »).
     */
    public static void draw(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final int height, final String verb,
      final long price, final CitePurse purse, final boolean enabled, final boolean hover)
    {
        draw(graphics, font, x, y, width, height, verb, purse.shown(price), purse.total(), enabled, false, hover);
    }

    private static int width(final Font font, final String verb, final String figure)
    {
        return (verb.isEmpty() ? 0 : font.width(Component.literal(verb).withStyle(ChatFormatting.BOLD)) + 5) + ICON + 3 + font.width(figure);
    }
}
