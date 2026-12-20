package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The short line under a price button of the imperial city when the Imperial Bank completes the payment: the bank's icon,
 * its part, then its fee (« 400 +8 de frais »), at three quarters. Nothing when the carried gold is enough, or when the
 * price cannot be paid (the button says it).
 */
public final class BankShare
{
    /** Height to keep for the line, its gap included. */
    public static final int H = 9;
    private static final float SCALE = 0.75F;
    private static final int ICON = 7;

    private BankShare()
    {
    }

    public static boolean shown(final CitePurse purse, final long price)
    {
        return purse.canPay(price) && purse.fromBank(price) > 0;
    }

    /** The height this line takes for this price: {@link #H}, or 0. */
    public static int height(final CitePurse purse, final long price)
    {
        return shown(purse, price) ? H : 0;
    }

    /** The width the line takes, within {@code max}. */
    public static int width(final Font font, final int max, final CitePurse purse, final long price)
    {
        return ICON + 2 + Math.round(font.width(text(font, max, purse, price)) * SCALE);
    }

    /** Draws the line centred in this width, shorter words then compact figures when room is short. */
    public static void draw(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final CitePurse purse, final long price,
      final int ink)
    {
        if (!shown(purse, price))
        {
            return;
        }
        final String text = text(font, width, purse, price);
        final int w = ICON + 2 + Math.round(font.width(text) * SCALE);
        final int left = x + Math.max(0, (width - w) / 2);
        InterregneHud.bankIcon(graphics, left, y, ICON);
        graphics.pose().pushPose();
        graphics.pose().translate(left + ICON + 2, y + 1, 0);
        graphics.pose().scale(SCALE, SCALE, 1);
        graphics.drawString(font, text, 0, 0, ink, false);
        graphics.pose().popPose();
    }

    private static String text(final Font font, final int width, final CitePurse purse, final long price)
    {
        final long part = purse.fromBank(price);
        final long fee = purse.fee(price);
        final String[] texts = fee == 0 ? new String[] {Wallet.format(part), InterregneHud.compact(part)}
                                 : new String[] {Wallet.format(part) + "  +" + Wallet.format(fee) + " de frais", Wallet.format(part) + " +" + Wallet.format(fee) + " frais",
                                     InterregneHud.compact(part) + " +" + InterregneHud.compact(fee)};
        for (final String text : texts)
        {
            if (ICON + 2 + font.width(text) * SCALE <= width)
            {
                return text;
            }
        }
        return texts[texts.length - 1];
    }
}
