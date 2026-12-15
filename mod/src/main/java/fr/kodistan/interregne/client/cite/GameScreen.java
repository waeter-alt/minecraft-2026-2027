package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.PriceButton;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * What the city's game windows share: the purse, and the action button whose price is inside it ({@link PriceButton}).
 */
abstract class GameScreen extends PageScreen
{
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
     * The shared price button, clickable when {@code enabled} and paid for; {@code enabled} is false for a reason other than
     * money (a game running), told by {@code why} on hover.
     */
    protected void priced(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final int height, final String verb,
      final long cost, final long have, final boolean enabled, @Nullable final String why, final Runnable action)
    {
        final boolean on = enabled && have >= cost;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, height);
        PriceButton.draw(graphics, font, x, y, width, height, verb, cost, have, on, false, over);
        if (on)
        {
            addHit(x, y, width, height, action);
        }
        if (over)
        {
            hint = have < cost ? "Il vous manque " + Wallet.format(cost - have) + " couronnes." : why;
        }
    }
}
