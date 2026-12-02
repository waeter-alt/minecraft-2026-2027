package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.shop.ShopActionPayload;
import fr.kodistan.interregne.cite.shop.ShopStatePayload;
import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A city vendor's shop: one line per offer (item, stock left, and the price inside the buy button, green when the
 * purse holds it, grey with what you have / what it costs in red otherwise), and a "Revendre" tab when the vendor
 * buys things back. Every click goes to the server, which answers with the new state and a notice.
 */
public final class ShopScreen extends PageScreen
{
    private static final int ROW_H      = 24;
    private static final int PRICE_ICON = 12;
    private static final int BUTTON_W   = 92;

    private ShopStatePayload state;
    private int tab;

    private ShopScreen(final ShopStatePayload state)
    {
        super(Component.literal(state.name()), null, 330);
        this.state = state;
    }

    public static void receive(final ShopStatePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ShopScreen open && open.state.entity() == payload.entity())
        {
            open.state = payload;
            return;
        }
        mc.setScreen(new ShopScreen(payload));
    }

    /**
     * UiShot (screen=boutique): a shop with fake lines, on its buy or its buy-back tab.
     */
    public static void openForUiShot(final boolean buyback)
    {
        final List<ShopStatePayload.Row> offers = List.of(
          new ShopStatePayload.Row(0, new ItemStack(net.minecraft.world.item.Items.BREAD, 4), 6, -1),
          new ShopStatePayload.Row(1, new ItemStack(net.minecraft.world.item.Items.LANTERN), 20, 3),
          new ShopStatePayload.Row(2, new ItemStack(net.minecraft.world.item.Items.POPPY, 4), 4, 0),
          new ShopStatePayload.Row(3, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD), 125_000, -1));
        final List<ShopStatePayload.Row> rachat = List.of(
          new ShopStatePayload.Row(0, new ItemStack(net.minecraft.world.item.Items.WHEAT, 16), 6, -1),
          new ShopStatePayload.Row(1, new ItemStack(net.minecraft.world.item.Items.LEATHER, 4), 8, -1));
        final ShopScreen screen = new ShopScreen(new ShopStatePayload(-1, "Colporteur", offers, rachat, "Acheté : 4 × Pain.", true));
        screen.tab = buyback ? 1 : 0;
        Minecraft.getInstance().setScreen(screen);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    private long purse()
    {
        return minecraft == null || minecraft.player == null ? 0 : Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory()));
    }

    private int held(final ItemStack wanted)
    {
        if (minecraft == null || minecraft.player == null)
        {
            return 0;
        }
        int count = 0;
        for (final ItemStack stack : minecraft.player.getInventory().items)
        {
            if (ItemStack.isSameItemSameComponents(stack, wanted))
            {
                count += stack.getCount();
            }
        }
        return count;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ty = y;
        if (!state.buyback().isEmpty())
        {
            segmented(graphics, mouseX, mouseY, x, ty, List.of("Acheter", "Revendre"), tab, i -> {
                tab = i;
                resetScroll();
            });
            ty += 18;
        }
        if (!state.notice().isEmpty())
        {
            final String text = Ui.fit(font, state.notice(), width - 8);
            Ui.chip(graphics, font, x, ty, text, state.ok() ? Ui.State.OK : Ui.State.BAD);
            ty += 15;
        }
        return ty;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final boolean selling = tab == 1 && !state.buyback().isEmpty();
        final List<ShopStatePayload.Row> rows = selling ? state.buyback() : state.offers();
        if (rows.isEmpty())
        {
            graphics.drawString(font, selling ? "Rien à revendre ici." : "Rien à vendre pour l'instant.", x + 2, y + 2, Palette.MUTED, false);
            return y + 14;
        }
        final long purse = purse();
        int ry = y;
        for (final ShopStatePayload.Row row : rows)
        {
            final boolean over = Ui.inside(mouseX, mouseY, x, ry, width, ROW_H - 2);
            Ui.card(graphics, x, ry, width, ROW_H - 2, false, over, false);
            graphics.renderItem(row.item(), x + 3, ry + 3);
            graphics.renderItemDecorations(font, row.item(), x + 3, ry + 3);
            addSlot(x + 3, ry + 3, 16, row.item(), mouseY);

            final int buttonW = Math.min(BUTTON_W, width / 2);
            final int textX = x + 24;
            final int textW = width - 24 - buttonW - 10;
            final String name = (row.item().getCount() > 1 ? row.item().getCount() + " × " : "") + row.item().getHoverName().getString();
            graphics.drawString(font, Ui.fit(font, name, textW), textX, ry + 3, Palette.INK, false);
            final String sub;
            final boolean soldOut = !selling && row.stock() == 0;
            final int have = selling ? held(row.item()) : 0;
            if (selling)
            {
                sub = "Vous en avez " + have;
            }
            else if (row.stock() < 0)
            {
                sub = "";
            }
            else
            {
                sub = soldOut ? "Épuisé" : "Stock : " + row.stock();
            }
            if (!sub.isEmpty())
            {
                graphics.drawString(font, Ui.fit(font, sub, textW), textX, ry + 12, soldOut || (selling && have < row.item().getCount()) ? Palette.RED : Palette.MUTED, false);
            }

            final int bx = x + width - buttonW - 3;
            final int by = ry + 2;
            if (selling)
            {
                final boolean enough = have >= row.item().getCount();
                priceButton(graphics, mouseX, mouseY, bx, by, buttonW, "Vendre", row.price(), enough, enough ? null : "Il vous en faut " + row.item().getCount() + ".",
                  row.price(), () -> send(ShopActionPayload.SELL, row.index()));
            }
            else
            {
                final boolean payable = purse >= row.price();
                priceButton(graphics, mouseX, mouseY, bx, by, buttonW, "", row.price(), payable && !soldOut, soldOut ? "Épuisé : revenez plus tard." : null,
                  payable ? row.price() : purse, () -> send(ShopActionPayload.BUY, row.index()));
            }
            ry += ROW_H;
        }
        return ry;
    }

    /**
     * The price inside the button: coin and figure, green when it can be done; grey otherwise, with what the player
     * has / what it costs in red when money is what lacks.
     */
    private void priceButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final String verb, final long cost,
      final boolean enabled, @Nullable final String why, final long have, final Runnable action)
    {
        final int height = 18;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, height);
        if (enabled)
        {
            Ui.plate(graphics, x, y, x + width, y + height, over ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            addHit(x, y, width, height, action);
        }
        else
        {
            Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        final boolean short_ = have < cost;
        String shownVerb = verb;
        String figure = short_ ? Wallet.format(have) + "/" + Wallet.format(cost) : Wallet.format(cost);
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
            graphics.drawString(font, verbText, cx, textY, enabled ? Palette.GREEN_TEXT : Palette.MUTED, false);
            cx += font.width(verbText) + 6;
        }
        Ui.coinTight(graphics, cx, y + (height - PRICE_ICON) / 2, PRICE_ICON);
        cx += PRICE_ICON + 3;
        graphics.drawString(font, figure, cx, textY, short_ ? Palette.RED : enabled ? Palette.GREEN_TEXT : Palette.INK, false);
        if (over && why != null)
        {
            hint = why;
        }
    }

    private void send(final int action, final int index)
    {
        PacketDistributor.sendToServer(new ShopActionPayload(state.entity(), action, index));
    }
}
