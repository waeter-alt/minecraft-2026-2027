package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * What the city's game windows share: the purse, and the action button whose price is inside it (a coin and the figure,
 * green when the purse holds it, grey with what the player has over what it costs, in red, when it does not).
 */
abstract class GameScreen extends PageScreen
{
    private static final int PRICE_ICON = 12;

    protected GameScreen(final Component title, @Nullable final Screen parent, final int preferredWidth)
    {
        super(title, parent, preferredWidth);
    }

    protected long purse()
    {
        if (fr.kodistan.interregne.client.dev.DevOverrides.purse != null)
        {
            return fr.kodistan.interregne.client.dev.DevOverrides.purse;
        }
        return minecraft == null || minecraft.player == null ? 0 : Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory()));
    }

    /**
     * A wide action button: the verb in bold, then the coin and the price. {@code enabled} is false for a reason other
     * than money (a game running, an animation playing): the price stays plain then.
     */
    protected void priceButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final String verb, final long cost,
      final long have, final boolean enabled, @Nullable final String why, final Runnable action)
    {
        final int height = 18;
        final boolean payable = have >= cost;
        final boolean on = enabled && payable;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, height);
        if (on)
        {
            Ui.plate(graphics, x, y, x + width, y + height, over ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            addHit(x, y, width, height, action);
        }
        else
        {
            Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        String shownVerb = verb;
        String figure = !payable ? Wallet.format(have) + "/" + Wallet.format(cost) : Wallet.format(cost);
        while ((shownVerb.isEmpty() ? 0 : font.width(Component.literal(shownVerb).withStyle(ChatFormatting.BOLD)) + 6) + PRICE_ICON + 3 + font.width(figure) > width - 8)
        {
            if (!shownVerb.isEmpty())
            {
                shownVerb = "";
            }
            else if (!figure.equals(Wallet.format(cost)))
            {
                figure = Wallet.format(cost);
            }
            else
            {
                break;
            }
        }
        final Component verbText = Component.literal(shownVerb).withStyle(ChatFormatting.BOLD);
        final int total = (shownVerb.isEmpty() ? 0 : font.width(verbText) + 6) + PRICE_ICON + 3 + font.width(figure);
        int cx = x + (width - total) / 2;
        final int textY = y + (height - 8) / 2;
        if (!shownVerb.isEmpty())
        {
            graphics.drawString(font, verbText, cx, textY, on ? Palette.GREEN_TEXT : Palette.MUTED, false);
            cx += font.width(verbText) + 6;
        }
        Ui.coinTight(graphics, cx, y + (height - PRICE_ICON) / 2, PRICE_ICON);
        cx += PRICE_ICON + 3;
        graphics.drawString(font, figure, cx, textY, !payable ? Palette.RED : on ? Palette.GREEN_TEXT : Palette.INK, false);
        if (over)
        {
            hint = !payable ? "Il vous manque " + Wallet.format(cost - have) + " Couronnes." : why;
        }
    }
}
