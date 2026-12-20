package fr.kodistan.interregne.client.blocks;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.ui.BankShare;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.OpenMarketPayload;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Entrepôts de la Couronne: one row per crate, under small column heads (with, on their right, what pays here: the carried
 * gold and the Imperial Bank, or the region's treasury at a dock; under the rows when the heads also hold VENDRE and ACHETER). Each row has the crate, the imperial stock with its gauge (amber when it runs low,
 * prices then climb), what the player carries, and the two prices inside their buttons. Shift trades several at once.
 */
public final class MarketScreen extends CounterScreen
{
    private static final int SHIFT_BATCH = 4;
    private static final int LOW_STOCK = 8;
    private static final int ROW_H = 24;
    private static final int BTN_H = 16;
    private static final float SMALL = 0.75F;

    private OpenMarketPayload state;

    /** The columns of this frame, set by the heads and read by the rows. */
    private int stockX;
    private int stockW;
    private int carriedX;
    private int carriedW;
    private int sellW;
    private int buyW;
    private boolean shortNames;
    /** Whether the buttons hold their verb; otherwise VENDRE and ACHETER head their columns, for every row alike. */
    private boolean verbs;
    private boolean paysOnTop;

    private MarketScreen(final OpenMarketPayload state)
    {
        super("Entrepôts de la Couronne", 460, 220);
        this.state = state;
    }

    /**
     * Opens the market, or refreshes it when it is already showing.
     */
    public static void open(final OpenMarketPayload state)
    {
        if (Minecraft.getInstance().screen instanceof MarketScreen screen && screen.state.market().equals(state.market()))
        {
            screen.state = state;
            return;
        }
        Minecraft.getInstance().setScreen(new MarketScreen(state));
    }

    private void trade(final int action, final int crate)
    {
        PacketDistributor.sendToServer(new RegionActionPayload(state.market(), action, crate, Screen.hasShiftDown() ? SHIFT_BATCH : 1));
    }

    /**
     * The stock at which base prices apply; the gauge is full at twice that. The server's setting, its default off a world.
     */
    private static int baseStock()
    {
        try
        {
            return Config.MARKET_BASE_STOCK.get();
        }
        catch (final IllegalStateException e)
        {
            return Config.MARKET_BASE_STOCK.getDefault();
        }
    }

    /**
     * The crate's name without « Caisse de », for narrow frames: the CAISSE head says it already.
     */
    private static String shortName(final Crate crate)
    {
        final String name = crate.displayName().replaceFirst("^Caisse (de |d')", "");
        return name.substring(0, 1).toUpperCase(java.util.Locale.FRANCE) + name.substring(1);
    }

    private int bold(final String text)
    {
        return font.width(Component.literal(text).withStyle(ChatFormatting.BOLD));
    }

    private int small(final String text)
    {
        return Math.round(font.width(text) * SMALL);
    }

    private void small(final GuiGraphics graphics, final Component text, final int x, final int y, final int color)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(SMALL, SMALL, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    /**
     * What a price button needs to show its verb, the coin and the figure.
     */
    private int priceWidth(final String verb, final String figure)
    {
        return bold(verb) + 5 + 12 + 3 + font.width(figure) + 8;
    }

    /**
     * The stock line of a row, as the row draws it: « bas ↑ » only when the stock runs low.
     */
    private Component stockLine(final int stock)
    {
        final boolean low = stock < LOW_STOCK;
        final String text = stock + (stock > 0 && low ? " · bas ↑" : "");
        return low ? Component.literal(text).withStyle(ChatFormatting.BOLD) : Component.literal(text);
    }

    /**
     * Lays the columns out for this width: full crate names and verbs in the buttons when they fit, then short names, then
     * the buttons share what is left and their verb moves to the VENDRE / ACHETER heads, for every row at once.
     */
    private void layout(final int width)
    {
        final Crate[] crates = Crate.values();
        int fullNames = 0;
        int shortW = 0;
        int sellNeed = 0;
        int buyNeed = 0;
        stockW = 0;
        for (int i = 0; i < crates.length; i++)
        {
            fullNames = Math.max(fullNames, bold(crates[i].displayName()));
            shortW = Math.max(shortW, bold(shortName(crates[i])));
            sellNeed = Math.max(sellNeed, priceWidth("Vendre", "+" + Wallet.format(state.sell()[i])));
            final long buy = priceShown(state.buy()[i]);
            buyNeed = Math.max(buyNeed, priceWidth("Acheter", have() < buy ? Wallet.format(have()) + " / " + Wallet.format(buy) : Wallet.format(buy)));
            stockW = Math.max(stockW, font.width(stockLine(state.stock()[i])));
        }
        stockW = Math.max(stockW, Math.max(small("STOCK IMPÉRIAL"), 24));
        carriedW = Math.max(small("SUR TOI"), font.width("88"));
        final int fixed = 24 + 6 + stockW + 6 + carriedW + 6 + 3 + 5;
        shortNames = fixed + fullNames + sellNeed + buyNeed > width;
        final int nameW = shortNames ? shortW : fullNames;
        stockX = 24 + nameW + 6;
        carriedX = stockX + stockW + 6;
        final int room = width - (fixed + nameW);
        verbs = sellNeed + buyNeed <= room;
        if (verbs)
        {
            sellW = sellNeed;
            buyW = buyNeed;
        }
        else
        {
            sellW = room / 2;
            buyW = room - sellW;
        }
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        layout(width);
        // Column heads, small, and on their right what pays for a purchase here
        small(graphics, Component.literal("CAISSE"), x + 24, y + 1, Palette.MUTED);
        small(graphics, Component.literal("STOCK IMPÉRIAL"), x + stockX, y + 1, Palette.MUTED);
        small(graphics, Component.literal("SUR TOI"), x + carriedX, y + 1, Palette.MUTED);
        final int buyX = x + width - 5 - buyW;
        final int sellX = buyX - 3 - sellW;
        if (!verbs)
        {
            small(graphics, Component.literal("VENDRE"), sellX + (sellW - small("VENDRE")) / 2, y + 1, Palette.MUTED);
            small(graphics, Component.literal("ACHETER"), buyX + (buyW - small("ACHETER")) / 2, y + 1, Palette.MUTED);
        }
        paysOnTop = verbs && x + width - 4 - paysW() - 9 > x + carriedX + carriedW + 4;
        if (paysOnTop)
        {
            pays(graphics, mouseX, mouseY, x + width - 4 - paysW(), y);
        }
        return y + 10;
    }

    @Override
    protected boolean citePaid()
    {
        return state.cite();
    }

    private static CitePurse citePurse()
    {
        return InterregneHud.citePurse();
    }

    /** All the player can pay with here. */
    private long have()
    {
        return state.cite() ? citePurse().total() : state.purse();
    }

    private boolean payable(final long price)
    {
        return state.cite() ? citePurse().canPay(price) : state.purse() >= price;
    }

    private long priceShown(final long price)
    {
        return state.cite() ? citePurse().shown(price) : price;
    }

    private Component pays()
    {
        return Component.literal(state.cite() ? "Sur toi + banque : " : "Trésor + bourse : ").append(Component.literal(Wallet.format(have())).withStyle(ChatFormatting.BOLD));
    }

    private int paysW()
    {
        return Math.round(font.width(pays()) * SMALL);
    }

    /**
     * What pays for a purchase here, its coin left of px.
     */
    private void pays(final GuiGraphics graphics, final int mouseX, final int mouseY, final int px, final int y)
    {
        Ui.coinTight(graphics, px - 9, y, 7);
        small(graphics, pays(), px, y + 1, Palette.MUTED);
        if (Ui.inside(mouseX, mouseY, px - 9, y - 1, paysW() + 9, 9))
        {
            hint = state.cite() ? "Un achat prend l'or sur toi, puis ta Banque impériale, frais de retrait en plus. Le trésor régional n'est pas accepté."
                     : "Un achat se paie avec le trésor de ta ville et ta bourse réunis.";
        }
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final Crate[] crates = Crate.values();
        final int base = baseStock();
        for (int i = 0; i < crates.length; i++)
        {
            final Crate crate = crates[i];
            final int index = i;
            final int stock = state.stock()[i];
            final int carried = state.carried()[i];
            final boolean low = stock < LOW_STOCK;
            final int share = state.cite() && stock > 0 ? BankShare.height(citePurse(), state.buy()[i]) : 0;
            Ui.card(graphics, x, y, width, ROW_H + share, false, false, false);
            Icon.of(crate.stack(1)).draw(graphics, x + 4, y + 4, 16);
            addSlot(x + 4, y + 4, 16, crate.stack(1), mouseY);
            graphics.drawString(font, Component.literal(shortNames ? shortName(crate) : crate.displayName()).withStyle(ChatFormatting.BOLD), x + 24, y + 8, Palette.INK, false);

            // The imperial stock and its gauge
            graphics.drawString(font, stockLine(stock), x + stockX, y + 5,
              stock <= 0 ? Palette.RED : low ? Palette.AMBER_TEXT : Palette.MUTED, false);
            final int barW = stockW;
            graphics.fill(x + stockX, y + 16, x + stockX + barW, y + 18, Palette.PAPER_DARK);
            final int filled = (int) Math.min(barW, (long) barW * stock / Math.max(1, 2L * base));
            graphics.fill(x + stockX, y + 16, x + stockX + filled, y + 18, low ? Palette.AMBER : Palette.GREEN_LIGHT);
            if (Ui.inside(mouseX, mouseY, x + stockX - 2, y, stockW + 4, ROW_H))
            {
                hint = stock <= 0 ? "Plus aucune dans l'Empire." : low ? "Stock bas : le prix d'achat grimpe." : "Caisses en vente dans tout l'Empire.";
            }
            final String carriedText = String.valueOf(carried);
            graphics.drawString(font, Component.literal(carriedText).withStyle(ChatFormatting.BOLD), x + carriedX + (carriedW - bold(carriedText)) / 2, y + 8,
              carried > 0 ? Palette.INK : Palette.MUTED, false);

            // The two prices inside their buttons, buying on the right
            final int by = y + (ROW_H - BTN_H) / 2;
            final int buyX = x + width - 5 - buyW;
            final int sellX = buyX - 3 - sellW;
            priced(graphics, mouseX, mouseY, sellX, by, sellW, BTN_H, verbs ? "Vendre" : "", state.sell()[i], carried, carried > 0, true,
              carried > 0 ? "Tu reçois " + couronnes(state.sell()[i]) + " par caisse. Maj : par " + SHIFT_BATCH + "." : "Tu n'en portes pas.",
              () -> trade(RegionActionPayload.MARKET_SELL, index));
            final boolean canBuy = stock > 0 && payable(state.buy()[i]);
            final String why = stock <= 0 ? "Plus aucune en stock." : "Une caisse pour " + couronnes(state.buy()[i]) + ". Maj+clic : par " + SHIFT_BATCH + ".";
            priced(graphics, mouseX, mouseY, buyX, by, buyW, BTN_H, verbs ? "Acheter" : "", priceShown(state.buy()[i]), have(), canBuy, false, why,
              () -> trade(RegionActionPayload.MARKET_BUY, index));
            if (share > 0)
            {
                BankShare.draw(graphics, font, buyX, y + ROW_H - 3, buyW, citePurse(), state.buy()[i], Palette.MUTED);
            }
            if (state.cite() && stock > 0 && !canBuy && Ui.inside(mouseX, mouseY, buyX, by, buyW, BTN_H))
            {
                hint = citePurse().refusal(state.buy()[i]);
            }
            y += ROW_H + share + 2;
        }
        if (!paysOnTop)
        {
            // The heads hold VENDRE and ACHETER: what pays goes under the rows, on the right
            pays(graphics, mouseX, mouseY, x + width - 4 - paysW(), y + 1);
            y += 11;
        }
        return y;
    }
}
