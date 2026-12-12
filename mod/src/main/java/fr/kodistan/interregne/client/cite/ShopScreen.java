package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.shop.ShopActionPayload;
import fr.kodistan.interregne.cite.shop.ShopStatePayload;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Signals;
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

    /** Beyond this many lines a search field helps. */
    private static final int SEARCH_FROM = 9;

    private ShopStatePayload state;
    private int tab;
    private String category = "";
    /** Where the scrolling body starts this frame: the tutorial's anchors in it are clipped to what shows. */
    private int bodyTop;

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

    /**
     * UiShot (screen=boutique:&lt;vendeur&gt;): the vendor's real catalogue, read from the mod's own data, on its first
     * category (or the nth) and, once, on its buy-back tab.
     */
    public static void openForUiShot(final String vendor, final int categoryIndex, final boolean buyback)
    {
        final Minecraft mc = Minecraft.getInstance();
        final String path = "/data/interregne/" + fr.kodistan.interregne.cite.shop.ShopCatalogs.FOLDER + "/" + vendor + ".json";
        try (var in = ShopScreen.class.getResourceAsStream(path))
        {
            if (in == null || mc.level == null)
            {
                return;
            }
            final com.google.gson.JsonObject json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            final var catalog = fr.kodistan.interregne.cite.shop.ShopCatalog.parse(vendor, json, mc.level.registryAccess(), w -> fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot : {}", w));
            final List<ShopStatePayload.Row> offers = new java.util.ArrayList<>();
            for (final var offer : catalog.offers())
            {
                offers.add(new ShopStatePayload.Row(offer.index(), offer.item(), offer.price(), offer.stock(), offer.category()));
            }
            final List<ShopStatePayload.Row> rachat = new java.util.ArrayList<>();
            for (final var line : catalog.buyback())
            {
                rachat.add(new ShopStatePayload.Row(line.index(), line.item(), line.price(), -1));
            }
            final ShopScreen screen = new ShopScreen(new ShopStatePayload(-1, catalog.displayName(), offers, rachat, "", true));
            final List<String> categories = screen.categories();
            if (categoryIndex >= 0 && categoryIndex < categories.size())
            {
                screen.category = categories.get(categoryIndex);
            }
            screen.tab = buyback ? 1 : 0;
            mc.setScreen(screen);
        }
        catch (final java.io.IOException e)
        {
            fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot : catalogue {} illisible", vendor, e);
        }
    }

    @Override
    protected void init()
    {
        super.init();
        if (state.offers().size() >= SEARCH_FROM || state.buyback().size() >= SEARCH_FROM)
        {
            addSearch(0);
        }
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    /**
     * The offers can be sorted by category.
     */
    public boolean hasCategories()
    {
        return !offerCategories().isEmpty();
    }

    /**
     * The vendor buys things back (« Revendre » tab).
     */
    public boolean hasBuyback()
    {
        return !state.buyback().isEmpty();
    }

    private long purse()
    {
        if (fr.kodistan.interregne.client.dev.DevOverrides.purse != null)
        {
            return fr.kodistan.interregne.client.dev.DevOverrides.purse;
        }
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
        final List<String> categories = categories();
        if (!state.buyback().isEmpty())
        {
            final List<String> tabs = List.of("Acheter", "Revendre");
            segmented(graphics, mouseX, mouseY, x, ty, tabs, tab, i -> {
                tab = i;
                resetScroll();
                Signals.fire(Signals.SHOP_CATEGORY, i == 1 ? "revendre" : "acheter");
            });
            if (tab == 0 && categories.isEmpty())
            {
                // No category to sort by: the tutorial points at « Revendre » (same geometry as PageScreen.segmented)
                final int firstW = font.width(tabs.get(0)) + 10;
                Anchors.mark(Anchors.SHOP_CATEGORY, x + firstW - 1, ty, font.width(tabs.get(1)) + 10, 14);
            }
            ty += 18;
        }
        if (!state.notice().isEmpty())
        {
            final String text = Ui.fit(font, state.notice(), width - 8);
            Ui.chip(graphics, font, x, ty, text, state.ok() ? Ui.State.OK : Ui.State.BAD);
            ty += 15;
        }
        if (!categories.isEmpty())
        {
            ty = categoryChips(graphics, mouseX, mouseY, x, ty, width, categories);
        }
        bodyTop = ty;
        return ty;
    }

    /**
     * The categories of the offers, in the order the catalogue first names them; none when the buy tab is hidden or
     * the catalogue does not sort its lines.
     */
    private List<String> categories()
    {
        if (tab == 1 && !state.buyback().isEmpty())
        {
            return List.of();
        }
        return offerCategories();
    }

    private List<String> offerCategories()
    {
        final java.util.LinkedHashSet<String> found = new java.util.LinkedHashSet<>();
        for (final ShopStatePayload.Row row : state.offers())
        {
            if (!row.category().isEmpty())
            {
                found.add(row.category());
            }
        }
        return found.size() < 2 ? List.of() : List.copyOf(found);
    }

    /**
     * « Tout » then one chip per category, wrapped onto as many lines as the width needs; returns the next free y.
     */
    private int categoryChips(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final List<String> categories)
    {
        if (!category.isEmpty() && !categories.contains(category))
        {
            category = "";
        }
        int bx = x;
        int by = y;
        boolean anchored = false;
        for (int i = -1; i < categories.size(); i++)
        {
            final String key = i < 0 ? "" : categories.get(i);
            final String label = i < 0 ? "Tout" : key;
            final int bw = font.width(label) + 10;
            if (bx > x && bx + bw > x + width)
            {
                bx = x;
                by += 16;
            }
            final boolean on = key.equals(category);
            final boolean over = Ui.inside(mouseX, mouseY, bx, by, bw, 14);
            if (on)
            {
                Ui.plate(graphics, bx, by, bx + bw, by + 14, Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            }
            else
            {
                Ui.plate(graphics, bx, by, bx + bw, by + 14, over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
                addHit(bx, by, bw, 14, () -> {
                    category = key;
                    resetScroll();
                    Signals.fire(Signals.SHOP_CATEGORY, key.isEmpty() ? "tout" : key);
                });
                if (!anchored)
                {
                    // The tutorial points at the first chip that would change what shows
                    Anchors.mark(Anchors.SHOP_CATEGORY, bx, by, bw, 14);
                    anchored = true;
                }
            }
            graphics.drawString(font, label, bx + 5, by + 3, on ? Palette.GREEN_TEXT : Palette.INK, false);
            bx += bw + 2;
        }
        return by + 18;
    }

    /**
     * The grey second line of a line without stock news: the first line of the item's own tooltip text (a dish's
     * effects).
     */
    private static String detail(final ItemStack stack)
    {
        final var lore = stack.get(net.minecraft.core.component.DataComponents.LORE);
        return lore == null || lore.lines().isEmpty() ? "" : lore.lines().get(0).getString();
    }

    private boolean shown(final ShopStatePayload.Row row, final boolean selling)
    {
        if (!selling && !category.isEmpty() && !category.equals(row.category()))
        {
            return false;
        }
        final String query = query();
        return query.isEmpty() || fr.kodistan.interregne.cite.shop.ShopCatalog.label(row.item()).toLowerCase(java.util.Locale.ROOT).contains(query);
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final boolean selling = tab == 1 && !state.buyback().isEmpty();
        final List<ShopStatePayload.Row> all = selling ? state.buyback() : state.offers();
        final List<ShopStatePayload.Row> rows = all.stream().filter(row -> shown(row, selling)).toList();
        if (rows.isEmpty())
        {
            final String none = !all.isEmpty() ? "Aucun article ne correspond." : selling ? "Rien à revendre ici." : "Rien à vendre pour l'instant.";
            graphics.drawString(font, none, x + 2, y + 2, Palette.MUTED, false);
            return y + 14;
        }
        final long purse = purse();
        int ry = y;
        for (final ShopStatePayload.Row row : rows)
        {
            if (!selling && row == rows.getFirst())
            {
                final int buttonW = Math.min(BUTTON_W, width / 2);
                Anchors.mark(Anchors.SHOP_BUY, x + width - buttonW - 3, ry + 2, buttonW, 18, bodyTop, y0 + h - 5);
            }
            final boolean over = Ui.inside(mouseX, mouseY, x, ry, width, ROW_H - 2);
            Ui.card(graphics, x, ry, width, ROW_H - 2, false, over, false);
            graphics.renderItem(row.item(), x + 3, ry + 3);
            graphics.renderItemDecorations(font, row.item(), x + 3, ry + 3);
            addSlot(x + 3, ry + 3, 16, row.item(), mouseY);

            final int buttonW = Math.min(BUTTON_W, width / 2);
            final int textX = x + 24;
            final int textW = width - 24 - buttonW - 10;
            final String name = (row.item().getCount() > 1 ? row.item().getCount() + " × " : "") + fr.kodistan.interregne.cite.shop.ShopCatalog.label(row.item());
            final String sub;
            final boolean soldOut = !selling && row.stock() == 0;
            final int have = selling ? held(row.item()) : 0;
            if (selling)
            {
                sub = "Vous en avez " + have;
            }
            else if (row.stock() < 0)
            {
                sub = detail(row.item());
            }
            else
            {
                sub = soldOut ? "Épuisé" : "Stock : " + row.stock();
            }
            final var wrapped = font.split(Component.literal(name), textW);
            if (wrapped.size() > 1 && sub.isEmpty())
            {
                // A long name (« Protection contre les explosions IV ») takes the two lines of the row rather than an ellipsis
                graphics.drawString(font, wrapped.get(0), textX, ry + 3, Palette.INK, false);
                graphics.drawString(font, wrapped.get(1), textX, ry + 12, Palette.INK, false);
            }
            else
            {
                graphics.drawString(font, Ui.fit(font, name, textW), textX, ry + 3, Palette.INK, false);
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
