package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopStatePayload;
import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Couronnes;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rarete.Rarete;
import fr.kodistan.interregne.rarete.Raretes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A shop window drawn after the validated mock-up (mod/docs/maquette-boutiques.html): tabs on the left (one per shelf,
 * plus the selling tab), the articles in the middle as a grid or a list with a search, an « Abordable » filter, a sort
 * and rarity pastilles, and the selected article's sheet on the right (pedestal, the item's real tooltip, the gap with
 * what the player wears, quantity and the price inside the button). Under the articles, what the player just sold here
 * and may buy back at the price received.
 * <p>
 * Three layouts, chosen on the frame's width {@code w}: wide (470 and more: tab labels, 118-pixel sheet), medium (360 to
 * 469: a rail of tab icons, 104-pixel sheet) and narrow (no sheet: a selection opens a buy bar under the articles, and
 * the hover tooltip stands for the sheet). The sheet's foot (quantity, button, « Il vous restera ») never scrolls: the
 * main action stays on screen whatever the tooltip's length.
 * <p>
 * Click selects, Maj+click buys one lot at once (sells one in the selling tab). Every action goes to the server, which
 * checks it all again and answers with the new state.
 */
public abstract class CatalogScreen extends ParchmentScreen
{
    protected static final String ALL  = "";
    protected static final String SELL = "\u0001vendre";

    private static final int CELL_W  = 26;
    private static final int CELL_H  = 32;
    private static final int ROW_H   = 22;
    private static final int SVC_H   = 26;
    private static final int TAB_ROW = 18;
    private static final int STRIP_H = 42;
    private static final long CONFIRM_MS = 3000;
    private static final String[] SORTS = {"Rayon", "Prix ↑", "Prix ↓"};

    /**
     * A bag slot as the selling tab sees it: {@code price} for one lot of {@code lot} items (0: not wanted here),
     * {@code actionId} what is sent back (buy-back line, inventory slot), {@code wholeSlot} when the slot sells whole.
     */
    public record SellSlot(int slot, ItemStack stack, long price, int lot, int actionId, boolean wholeSlot)
    {
        public boolean wanted()
        {
            return price > 0;
        }
    }

    private record Tab(String key, String label, ItemStack icon, int count)
    {
    }

    private record Hit(int x, int y, int width, int height, Runnable action)
    {
    }

    private final List<Hit> hits = new ArrayList<>();
    @Nullable
    private ItemStack hoverStack;
    @Nullable
    private String hint;
    private int clipTop = Integer.MIN_VALUE;
    private int clipBottom = Integer.MAX_VALUE;

    private String tab = ALL;
    @Nullable
    private Integer selected;
    @Nullable
    private Integer selectedSlot;
    private int lots = 1;
    private boolean affordable;
    private int sort;
    @Nullable
    private Rarete rarity;
    private long confirmUntil;
    /**
     * When the last purchase or sale left for the server (0: none waiting). Until its answer refreshes the window, every action
     * button is busy: a double click sent the same purchase twice before the first was answered (CIT-03).
     */
    private long pendingSince;
    /** A server that drops a packet (vendor gone, out of reach) never answers: the buttons come back after this long. */
    private static final long PENDING_MS = 1_500;

    private int scroll;
    private int contentHeight;
    private int sheetScroll;
    private int sheetHeight;
    private int tabScroll;
    private int articlesTop;
    private int articlesBottom;
    private boolean firstArticle;
    private int tabsHeight;
    /** Regions of this frame, for the mouse wheel. */
    private int tabsRight;
    private int sheetLeft = Integer.MAX_VALUE;

    @Nullable
    private EditBox search;
    @Nullable
    private ResourceLocation face;
    private boolean faceChecked;

    protected CatalogScreen(final Component title)
    {
        super(title, null);
    }

    // ---------------------------------------------------------------- what a window provides

    /** Every article of the buying tabs, in the catalogue's order. */
    protected abstract List<CatalogEntry> offers();

    /** The selling tab's name (« Revendre », « Encaisser », « Vendre à l'Empire »), or null when there is none. */
    @Nullable
    protected abstract String sellTabLabel();

    /** What this window offers for a bag slot. */
    protected abstract SellSlot appraise(int slot, ItemStack stack);

    /** The most lots of that slot one click may sell (0 when the player has too few). */
    protected abstract int sellMax(SellSlot slot);

    /** The sheet's lines for a bag slot (« Rachète par lots de 4 »…). */
    protected abstract List<String> sellLines(SellSlot slot);

    /** The title above the bag. */
    protected abstract String bagTitle();

    /** What the vendor buys, shown under the bag (empty for none). */
    protected List<CatalogEntry> buybackLines()
    {
        return List.of();
    }

    /** What « Tout vendre » pays now. */
    protected abstract long sellAllTotal();

    /** Whether « Tout vendre » asks a second click (the auction house: it could take much). */
    protected boolean sellAllConfirm()
    {
        return false;
    }

    /** A short line under « Tout vendre », or null. */
    @Nullable
    protected String sellAllNote()
    {
        return null;
    }

    protected abstract List<ShopStatePayload.Recent> recent();

    protected abstract String notice();

    protected abstract boolean noticeOk();

    /** The vendor's id, for the face in the header (empty for none). */
    protected abstract String vendor();

    protected abstract void buy(CatalogEntry entry, int count);

    /** Whether an action waits for the server's answer (see {@link #pendingSince}). */
    protected final boolean busy()
    {
        return pendingSince != 0 && System.currentTimeMillis() - pendingSince < PENDING_MS;
    }

    /** The server answered: the window is fresh, the buttons work again. Called by the windows when their state arrives. */
    protected final void answered()
    {
        pendingSince = 0;
    }

    /** Sends one action, unless one is still waiting for its answer. */
    private void once(final Runnable action)
    {
        if (busy())
        {
            return;
        }
        pendingSince = System.currentTimeMillis();
        action.run();
    }

    protected abstract void sell(SellSlot slot, int lots);

    protected abstract void sellAll();

    protected abstract void buyBack(ShopStatePayload.Recent sale);

    /**
     * Whether the shelves get a « Tout » tab mixing them. Without it (the stables: horses and gear never in one list), the
     * first shelf stands in for « Tout » wherever the window falls back on it.
     */
    protected boolean tabAll()
    {
        return true;
    }

    /** The tab a window opens on, and falls back on when its tab is gone. */
    protected final String defaultTab()
    {
        final List<String> categories = categories();
        return tabAll() || categories.isEmpty() ? ALL : categories.getFirst();
    }

    /** A shelf's tab icon; {@code first} is its first article's. */
    protected ItemStack tabIcon(final String category, final ItemStack first)
    {
        return first;
    }

    /** The top of an article's sheet, above its title; returns the y below. The item on its pedestal by default. */
    protected int pedestal(final GuiGraphics graphics, final int x, final int y, final int width, final CatalogEntry entry)
    {
        final String stock = entry.soldOut() ? "Épuisé" : entry.stock() > 0 ? "Stock " + entry.stock() : "";
        return ItemSheet.pedestal(graphics, font, x, y, width, entry.stack(), entry.rarete(), stock, entry.soldOut(), mode() == 2 ? 3 : 2);
    }

    /** Lines a window adds to an article's sheet under its title; returns the y below. */
    protected int sheetExtra(final GuiGraphics graphics, final int x, final int y, final int width, final CatalogEntry entry)
    {
        return y;
    }

    /** Whether an article's sheet shows the item's own tooltip and the gap with what the player wears. */
    protected boolean sheetTooltip(final CatalogEntry entry)
    {
        return true;
    }

    /** How tall the narrow layout's buy bar grows above its button for this article (0: just the button). */
    protected int buyBarExtraHeight(final CatalogEntry entry, final int width)
    {
        return 0;
    }

    /** Draws that extra part of the narrow buy bar, {@code height} tall. */
    protected void buyBarExtra(final GuiGraphics graphics, final int x, final int y, final int width, final int height, final CatalogEntry entry)
    {
    }

    /** A tooltip for what the mouse is over, shown once the frame is drawn. */
    protected final void hint(final String text)
    {
        hint = text;
    }

    protected String verb(final CatalogEntry entry)
    {
        if (!entry.service())
        {
            return "Acheter";
        }
        return entry.title().toLowerCase(Locale.ROOT).startsWith("répar") ? "Réparer" : "Réserver";
    }

    // ---------------------------------------------------------------- UiShot presets

    // ---------------------------------------------------------------- tutorial anchors (client/tutorial)

    /** A tab of the rail, drawn this frame inside the band {@code clipTop..clipBottom}: subclasses mark tutorial anchors on it. */
    protected void tabAnchor(final String key, final boolean current, final int x, final int y, final int width, final int height, final int clipTop,
      final int clipBottom)
    {
    }

    /** The player switched to tab {@code key}. */
    protected void tabChosen(final String key)
    {
    }

    /**
     * Where a purchase starts this frame: the selected article's buy button, or with none selected the first article
     * (clicking it shows the price button). Inside the band {@code clipTop..clipBottom}.
     */
    protected void buyAnchor(final int x, final int y, final int width, final int height, final int clipTop, final int clipBottom)
    {
    }

    /** On the « vendre » tab. */
    protected final boolean onSellTab()
    {
        return selling();
    }

    protected void showTab(final String key)
    {
        tab = key;
    }

    protected void preselect(final int actionId)
    {
        selected = actionId;
        selectedSlot = null;
        lots = 1;
    }

    protected void preselectSlot(final int slot)
    {
        selectedSlot = slot;
        selected = null;
        lots = 1;
    }

    protected List<String> categories()
    {
        final LinkedHashSet<String> found = new LinkedHashSet<>();
        for (final CatalogEntry entry : offers())
        {
            if (!entry.category().isEmpty())
            {
                found.add(entry.category());
            }
        }
        return found.size() < 2 ? List.of() : List.copyOf(found);
    }

    // ---------------------------------------------------------------- data

    @Override
    protected boolean citePaid()
    {
        return true;
    }

    private static CitePurse purse()
    {
        return InterregneHud.citePurse();
    }

    /** The bag slot as the window sees it (a faked bag during captures). */
    protected ItemStack bag(final int slot)
    {
        if (DevOverrides.bag != null)
        {
            return slot < DevOverrides.bag.size() ? DevOverrides.bag.get(slot) : ItemStack.EMPTY;
        }
        if (minecraft == null || minecraft.player == null)
        {
            return ItemStack.EMPTY;
        }
        final List<ItemStack> items = minecraft.player.getInventory().items;
        return slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
    }

    /** How many of this item (same components) the bag holds. */
    protected int held(final ItemStack wanted)
    {
        int count = 0;
        for (int slot = 0; slot < 36; slot++)
        {
            final ItemStack stack = bag(slot);
            if (ItemStack.isSameItemSameComponents(stack, wanted))
            {
                count += stack.getCount();
            }
        }
        return count;
    }

    private int mode()
    {
        return w >= 470 ? 2 : w >= 360 ? 1 : 0;
    }

    private boolean selling()
    {
        return SELL.equals(tab) && sellTabLabel() != null;
    }

    private List<Tab> tabs(final List<CatalogEntry> all)
    {
        final List<Tab> tabs = new ArrayList<>();
        final List<String> categories = categories();
        if (tabAll() || categories.isEmpty())
        {
            tabs.add(new Tab(ALL, "Tout", all.isEmpty() ? new ItemStack(Couronnes.COURONNE.get()) : all.getFirst().stack().copyWithCount(1), all.size()));
        }
        for (final String category : categories)
        {
            final List<CatalogEntry> in = all.stream().filter(e -> e.category().equals(category)).toList();
            tabs.add(new Tab(category, category, tabIcon(category, in.getFirst().stack().copyWithCount(1)), in.size()));
        }
        final String sell = sellTabLabel();
        if (sell != null)
        {
            int count = 0;
            for (int slot = 0; slot < 36; slot++)
            {
                final ItemStack stack = bag(slot);
                if (!stack.isEmpty() && appraise(slot, stack).wanted())
                {
                    count++;
                }
            }
            tabs.add(new Tab(SELL, sell, new ItemStack(Couronnes.SAC.get()), count));
        }
        return tabs;
    }

    /** The articles of the current tab, before the search and filters (what the pastilles count). */
    private List<CatalogEntry> inTab()
    {
        final String shelf = ALL.equals(tab) || !categories().contains(tab) ? defaultTab() : tab;
        if (ALL.equals(shelf))
        {
            return offers();
        }
        return offers().stream().filter(e -> e.category().equals(shelf)).toList();
    }

    private List<CatalogEntry> shown()
    {
        final String query = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        final CitePurse purse = purse();
        List<CatalogEntry> rows = inTab().stream()
          .filter(e -> query.isEmpty() || e.title().toLowerCase(Locale.ROOT).contains(query))
          .filter(e -> !affordable || (purse.canPay(e.price()) && !e.soldOut() && e.enabled()))
          .filter(e -> rarity == null || e.rarete() == rarity)
          .toList();
        if (sort == 1)
        {
            rows = rows.stream().sorted(Comparator.comparingLong(CatalogEntry::price)).toList();
        }
        else if (sort == 2)
        {
            rows = rows.stream().sorted(Comparator.comparingLong(CatalogEntry::price).reversed()).toList();
        }
        return rows;
    }

    @Nullable
    private CatalogEntry selectedEntry()
    {
        if (selected == null || selling())
        {
            return null;
        }
        for (final CatalogEntry entry : offers())
        {
            if (entry.actionId() == selected)
            {
                return entry;
            }
        }
        return null;
    }

    @Nullable
    private SellSlot selectedSell()
    {
        if (selectedSlot == null || !selling())
        {
            return null;
        }
        final ItemStack stack = bag(selectedSlot);
        if (stack.isEmpty())
        {
            return null;
        }
        final SellSlot slot = appraise(selectedSlot, stack);
        return slot.wanted() ? slot : null;
    }

    private int maxLots(final CatalogEntry entry)
    {
        int max = Math.min(64, Math.max(1, entry.maxCount()));
        if (entry.stock() >= 0)
        {
            max = Math.min(max, entry.stock());
        }
        if (entry.price() > 0)
        {
            max = purse().affordable(entry.price(), max);
        }
        return Math.max(0, max);
    }

    // ---------------------------------------------------------------- frame

    @Override
    protected void init()
    {
        super.init();
        if (ALL.equals(tab))
        {
            tab = defaultTab();
        }
        final String typed = search == null ? "" : search.getValue();
        search = new ParchmentField(font, x0, y0, 100, 12, Component.literal("Chercher…"));
        search.setValue(typed);
        search.setResponder(text -> scroll = 0);
        addWidget(search);
    }

    @Override
    protected int headerReserve()
    {
        return face() == null ? 0 : 14;
    }

    @Nullable
    private ResourceLocation face()
    {
        if (!faceChecked && minecraft != null)
        {
            faceChecked = true;
            final String id = vendor();
            if (!id.isEmpty())
            {
                final ResourceLocation skin = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/vendeur/" + id + ".png");
                face = minecraft.getResourceManager().getResource(skin).isPresent() ? skin : null;
            }
        }
        return face;
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        hits.clear();
        hoverStack = null;
        hint = null;
        final ResourceLocation skin = face();
        if (skin != null)
        {
            // The vendor's face from their skin: head, then hat over it
            graphics.blit(skin, titleRight + 4, y0 + 5, 10, 10, 8, 8, 8, 8, 64, 64);
            graphics.blit(skin, titleRight + 4, y0 + 5, 10, 10, 40, 8, 8, 8, 64, 64);
        }

        final int mode = mode();
        final int top = y0 + HEADER + 3;
        final int bottom = y0 + h - 4;
        final List<CatalogEntry> all = offers();
        final List<Tab> tabs = tabs(all);
        if (tabs.stream().noneMatch(t -> t.key().equals(tab)))
        {
            tab = defaultTab();
        }

        // Tabs
        final int tabsX = x0 + 4;
        // Wide enough for the longest label and its count (« Vendre à l'Empire » at the HdV), up to a bound the centre can spare
        int tabsW = Ui.NAV_RAIL;
        if (mode == 2)
        {
            tabsW = 88;
            for (final Tab t : tabs)
            {
                final int countW = t.count() > 0 ? font.width(String.valueOf(t.count())) : 0;
                tabsW = Math.max(tabsW, 19 + font.width(t.label()) + 6 + countW);
            }
            tabsW = Math.min(tabsW, 128);
        }
        tabsRight = tabsX + tabsW;
        renderTabs(graphics, mouseX, mouseY, tabs, tabsX, top, tabsW, bottom);
        graphics.fill(tabsX + tabsW + 2, top, tabsX + tabsW + 3, bottom, Palette.RULE);

        // Sheet
        final int sheetW = mode == 2 ? 118 : 104;
        sheetLeft = Integer.MAX_VALUE;
        if (mode > 0)
        {
            sheetLeft = detailPanel(graphics, sheetW + 3);
            renderSheet(graphics, mouseX, mouseY, sheetLeft, top - 1, sheetW, bottom + 1);
        }

        // Centre
        final int cx = tabsX + tabsW + 6;
        final int right = mode > 0 ? sheetLeft - 6 : x0 + w - 6;
        final int cw = right - cx - 5;
        renderCentre(graphics, mouseX, mouseY, cx, top, cw, bottom, mode);

        if (hoverStack != null)
        {
            graphics.renderTooltip(font, hoverStack, mouseX, mouseY);
        }
        else if (hint != null)
        {
            graphics.renderTooltip(font, font.split(Component.literal(hint), 220), mouseX, mouseY);
        }
    }

    // ---------------------------------------------------------------- tabs

    private void renderTabs(final GuiGraphics graphics, final int mouseX, final int mouseY, final List<Tab> tabs, final int x, final int top, final int width,
      final int bottom)
    {
        final boolean rail = width < 40;
        final int rowH = rail ? 20 : TAB_ROW;
        tabsHeight = tabs.size() * rowH + (tabs.getLast().key().equals(SELL) ? 6 : 0);
        tabScroll = Math.max(0, Math.min(tabScroll, tabsHeight - (bottom - top)));
        graphics.enableScissor(x, top, x + width, bottom);
        LayoutClip clip = clip(top, bottom);
        int y = top - tabScroll;
        for (final Tab t : tabs)
        {
            if (t.key().equals(SELL))
            {
                graphics.fill(x + 2, y + 2, x + width - 2, y + 3, Palette.RULE);
                y += 6;
            }
            final boolean on = t.key().equals(tab);
            final boolean over = Ui.inside(mouseX, mouseY, x, y, width, rowH - 1) && mouseY >= top && mouseY < bottom;
            if (on)
            {
                Ui.plate(graphics, x, y, x + width, y + rowH - 1, Palette.LEATHER, Palette.EDGE, Palette.LEATHER_LIGHT);
            }
            else if (over)
            {
                graphics.fill(x, y, x + width, y + rowH - 1, Palette.PAPER_DARK);
            }
            if (rail)
            {
                graphics.renderItem(t.icon(), x + (width - 16) / 2, y + 1);
                // The rail has no room for the count beside the icon: it goes over it, where the game puts a stack's size
                if (t.count() > 0)
                {
                    graphics.renderItemDecorations(font, t.icon(), x + (width - 16) / 2, y + 1, String.valueOf(t.count()));
                }
                if (over)
                {
                    hint = t.label() + " (" + t.count() + ")";
                }
            }
            else
            {
                graphics.renderItem(t.icon(), x + 1, y);
                final String count = t.count() > 0 ? String.valueOf(t.count()) : "";
                final int countW = count.isEmpty() ? 0 : font.width(count);
                if (!count.isEmpty())
                {
                    graphics.drawString(font, count, x + width - 3 - countW, y + 5, on ? Palette.GOLD_TEXT : Palette.MUTED, false);
                }
                line(graphics, t.label(), x + 19, y + 5, width - 19 - countW - 6, on ? Palette.GOLD_TEXT : Palette.INK);
            }
            final String key = t.key();
            tabAnchor(key, on, x, y, width, rowH - 1, top, bottom);
            addHit(x, y, width, rowH - 1, () -> {
                if (!key.equals(tab))
                {
                    tabChosen(key);
                    tab = key;
                    selected = null;
                    selectedSlot = null;
                    lots = 1;
                    rarity = null;
                    scroll = 0;
                    sheetScroll = 0;
                    confirmUntil = 0;
                }
            });
            y += rowH;
        }
        clip.restore();
        graphics.disableScissor();
    }

    // ---------------------------------------------------------------- centre

    private void renderCentre(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int top, final int width, final int bottom,
      final int mode)
    {
        final boolean selling = selling();
        int listTop = top;
        if (search != null)
        {
            search.setVisible(!selling);
        }
        if (!selling)
        {
            listTop = renderTools(graphics, mouseX, mouseY, x, top, width) + 2;
        }

        int listBottom = bottom;
        final String notice = notice();
        if (!notice.isEmpty())
        {
            final List<FormattedCharSequence> lines = font.split(Component.literal(notice), width - 8);
            final int nh = lines.size() * 9 + 4;
            listBottom -= nh;
            final int soft = noticeOk() ? Palette.GREEN_SOFT : Palette.RED_SOFT;
            Ui.plate(graphics, x, listBottom + 1, x + width + 4, bottom, soft, soft, soft);
            int ny = listBottom + 3;
            for (final FormattedCharSequence line : lines)
            {
                graphics.drawString(font, line, x + 4, ny, noticeOk() ? Palette.GREEN : Palette.RED, false);
                ny += 9;
            }
            listBottom -= 2;
        }
        final List<ShopStatePayload.Recent> recent = recent();
        if (!recent.isEmpty())
        {
            listBottom -= STRIP_H;
            renderRecent(graphics, mouseX, mouseY, x, listBottom + 2, width + 4, recent);
        }
        if (mode == 0)
        {
            listBottom -= renderNarrowBar(graphics, mouseX, mouseY, x, listBottom, width + 4);
        }

        scroll = Math.max(0, Math.min(scroll, contentHeight - (listBottom - listTop)));
        final int my = Ui.inside(mouseX, mouseY, x, listTop, width + 5, listBottom - listTop) ? mouseY : Integer.MIN_VALUE;
        graphics.enableScissor(x, listTop, x + width, listBottom);
        final LayoutClip clip = clip(listTop, listBottom);
        final int start = listTop - scroll;
        articlesTop = listTop;
        articlesBottom = listBottom;
        firstArticle = true;
        final int end = selling ? renderBag(graphics, mouseX, my, x, start, width) : renderArticles(graphics, mouseX, my, x, start, width);
        clip.restore();
        graphics.disableScissor();
        contentHeight = end - start;
        scrollbar(graphics, x + width + 1, listTop, listBottom, scroll, contentHeight);
    }

    private void scrollbar(final GuiGraphics graphics, final int x, final int top, final int bottom, final int offset, final int height)
    {
        final int track = bottom - top;
        if (height > track && track > 0)
        {
            final int thumb = Math.max(12, track * track / height);
            final int thumbY = top + (track - thumb) * offset / Math.max(1, height - track);
            graphics.fill(x, top, x + 2, bottom, Palette.PAPER_DARK);
            graphics.fill(x, thumbY, x + 2, thumbY + thumb, Palette.RULE);
        }
    }

    /** Search, « Abordable », the sort and the rarity pastilles, wrapped; returns the y below. */
    private int renderTools(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final List<CatalogEntry> inTab = inTab();
        int bx = x;
        int by = y;
        if (search != null)
        {
            final int sw = Math.min(118, width);
            search.setX(bx);
            search.setY(by);
            search.setWidth(sw);
            final String full = "Chercher dans " + inTab.size() + " articles…";
            search.setHint(Component.literal(font.width(full) <= sw - 10 ? full : "Chercher…"));
            search.render(graphics, mouseX, mouseY, 0);
            bx += sw + 3;
        }
        // « Abordable »
        final String aff = "Abordable";
        int cw = font.width(aff) + 8;
        if (bx + cw > x + width)
        {
            bx = x;
            by += 14;
        }
        toolChip(graphics, mouseX, mouseY, bx, by, aff, affordable, () -> {
            affordable = !affordable;
            scroll = 0;
        });
        bx += cw + 2;
        final String sortLabel = SORTS[sort];
        cw = font.width(sortLabel) + 8;
        if (bx + cw > x + width)
        {
            bx = x;
            by += 14;
        }
        toolChip(graphics, mouseX, mouseY, bx, by, sortLabel, sort != 0, () -> {
            sort = (sort + 1) % SORTS.length;
            scroll = 0;
        });
        bx += cw + 2;
        // Rarity pastilles, when the tab holds at least two rarities
        final Map<Rarete, Integer> counts = new HashMap<>();
        for (final CatalogEntry entry : inTab)
        {
            counts.merge(entry.rarete(), 1, Integer::sum);
        }
        if (counts.size() >= 2)
        {
            for (final Rarete r : Rarete.values())
            {
                final Integer n = counts.get(r);
                if (n == null)
                {
                    continue;
                }
                final String label = String.valueOf(n);
                final int pw = 4 + 6 + 2 + font.width(label) + 4;
                if (bx + pw > x + width)
                {
                    bx = x;
                    by += 14;
                }
                final boolean on = rarity == r;
                final boolean over = Ui.inside(mouseX, mouseY, bx, by, pw, 11);
                final int fill = on ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
                Ui.plate(graphics, bx, by, bx + pw, by + 11, fill, on ? Palette.SELECTED : over ? Palette.EDGE : Palette.RULE, fill);
                final int dot = r.aCadre() ? 0xFF000000 | r.cadre() : 0xFFE9E4D8;
                graphics.fill(bx + 4, by + 3, bx + 9, by + 8, rarity != null && !on ? (dot & 0x00FFFFFF) | 0x66000000 : dot);
                graphics.renderOutline(bx + 3, by + 2, 7, 7, Palette.EDGE);
                graphics.drawString(font, label, bx + 12, by + 2, rarity != null && !on ? Palette.MUTED : Palette.INK, false);
                if (over)
                {
                    hint = r.libelle() + " : " + n + (on ? " (cliquer pour tout montrer)" : " (cliquer pour filtrer)");
                }
                addHit(bx, by, pw, 11, () -> {
                    rarity = rarity == r ? null : r;
                    scroll = 0;
                });
                bx += pw + 2;
            }
        }
        return by + 14;
    }

    private void toolChip(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final String label, final boolean on,
      final Runnable action)
    {
        final int cw = font.width(label) + 8;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, cw, 11);
        if (on)
        {
            Ui.plate(graphics, x, y, x + cw, y + 11, Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        }
        else
        {
            final int fill = over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
            Ui.plate(graphics, x, y, x + cw, y + 11, fill, over ? Palette.EDGE : Palette.RULE, fill);
        }
        graphics.drawString(font, label, x + 4, y + 2, on ? Palette.GREEN_TEXT : Palette.INK, false);
        addHit(x, y, cw, 11, action);
    }

    private int renderArticles(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final List<CatalogEntry> rows = shown();
        if (rows.isEmpty())
        {
            final String none = offers().isEmpty() ? "Rien à vendre pour l'instant." : affordable ? "Rien d'abordable ici avec ton or." : "Aucun article ne correspond.";
            return ItemSheet.wrapped(graphics, font, Component.literal(none), x + 2, y + 2, width - 4, Palette.MUTED) + 2;
        }
        final CitePurse purse = purse();
        int ry = y;
        final List<CatalogEntry> services = rows.stream().filter(CatalogEntry::service).toList();
        final List<CatalogEntry> goods = rows.stream().filter(e -> !e.service()).toList();
        for (final CatalogEntry entry : services)
        {
            serviceCard(graphics, mouseX, mouseY, x, ry, width, entry, purse);
            ry += SVC_H + 2;
        }
        if (goods.isEmpty())
        {
            return ry;
        }
        if (!services.isEmpty())
        {
            ry += 2;
        }
        // « Auto »: a list when icons repeat (books, potions, horses), a grid otherwise
        final Set<Item> icons = new HashSet<>();
        for (final CatalogEntry entry : goods)
        {
            icons.add(entry.stack().getItem());
        }
        final boolean list = icons.size() < goods.size() * 0.6;
        final List<String> categories = categories();
        final boolean sections = tabAll() && ALL.equals(tab) && sort == 0 && !categories.isEmpty();
        final List<String> groups = sections ? categories : java.util.Collections.singletonList(null);
        for (final String group : groups)
        {
            final List<CatalogEntry> in = group == null ? goods : goods.stream().filter(e -> e.category().equals(group)).toList();
            if (in.isEmpty())
            {
                continue;
            }
            if (group != null)
            {
                final int tw = line(graphics, group, x + 1, ry + 2, width - 30, Palette.INK);
                graphics.drawString(font, String.valueOf(in.size()), x + 1 + tw + 4, ry + 2, Palette.MUTED, false);
                ry += 12;
            }
            if (list)
            {
                for (final CatalogEntry entry : in)
                {
                    listRow(graphics, mouseX, mouseY, x, ry, width, entry, purse);
                    ry += ROW_H + 1;
                }
            }
            else
            {
                final int cols = Math.max(1, width / CELL_W);
                for (int i = 0; i < in.size(); i++)
                {
                    final CatalogEntry entry = in.get(i);
                    final int cx = x + (i % cols) * CELL_W;
                    final int cy = ry + (i / cols) * CELL_H;
                    gridCell(graphics, mouseX, mouseY, cx, cy, entry, purse);
                }
                ry += (in.size() + cols - 1) / cols * CELL_H;
            }
            ry += 3;
        }
        return ry;
    }

    /** The first article drawn this frame takes the tutorial's purchase anchor when nothing is selected. */
    private void firstArticleAnchor(final int x, final int y, final int width, final int height)
    {
        if (firstArticle)
        {
            firstArticle = false;
            if (selectedEntry() == null)
            {
                buyAnchor(x, y, width, height, articlesTop, articlesBottom);
            }
        }
    }

    private void onArticle(final CatalogEntry entry)
    {
        if (Screen.hasShiftDown())
        {
            if (entry.enabled() && !entry.soldOut() && purse().canPay(entry.price()))
            {
                once(() -> buy(entry, 1));
            }
            return;
        }
        if (selected == null || selected != entry.actionId())
        {
            selected = entry.actionId();
            lots = 1;
            sheetScroll = 0;
        }
    }

    private void gridCell(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final CatalogEntry entry, final CitePurse purse)
    {
        final boolean over = Ui.inside(mouseX, mouseY, x, y, CELL_W - 1, CELL_H - 1);
        final boolean on = selected != null && selected == entry.actionId();
        final boolean dim = entry.soldOut() || !entry.enabled();
        slotPlate(graphics, x + 2, y, CELL_W - 4, dim, over, on);
        final int ix = x + (CELL_W - 16) / 2;
        graphics.renderItem(entry.stack(), ix, y + 3);
        graphics.renderItemDecorations(font, entry.stack(), ix, y + 3);
        if (dim)
        {
            veil(graphics, x + 3, y + 1, CELL_W - 6, 20);
        }
        final boolean poor = !purse.canPay(entry.price());
        smallPrice(graphics, entry.price(), false, x + CELL_W / 2, y + 24, CELL_W - 2, poor || dim ? Palette.RED : Palette.INK, dim ? Palette.MUTED : -1);
        if (over)
        {
            hoverStack = entry.stack();
        }
        firstArticleAnchor(x, y, CELL_W - 1, CELL_H - 1);
        addHit(x, y, CELL_W - 1, CELL_H - 1, () -> onArticle(entry));
    }

    private void listRow(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final CatalogEntry entry,
      final CitePurse purse)
    {
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, ROW_H);
        final boolean on = selected != null && selected == entry.actionId();
        final boolean dim = entry.soldOut() || !entry.enabled();
        Ui.card(graphics, x, y, width, ROW_H, on, over, dim);
        graphics.renderItem(entry.stack(), x + 3, y + 3);
        graphics.renderItemDecorations(font, entry.stack(), x + 3, y + 3);
        final String figure = Wallet.format(entry.price());
        final int pw = 9 + 2 + font.width(figure);
        Ui.coinTight(graphics, x + width - 4 - pw, y + 6, 9);
        graphics.drawString(font, figure, x + width - 4 - font.width(figure), y + 7, !purse.canPay(entry.price()) ? Palette.RED : Palette.INK, false);
        final int tx = x + 23;
        final int tw = width - 23 - pw - 8;
        final String sub = sub(entry);
        if (sub.isEmpty())
        {
            line(graphics, entry.title(), tx, y + 7, tw, 0xFF000000 | entry.rarete().nomParchemin());
        }
        else
        {
            line(graphics, entry.title(), tx, y + 2, tw, 0xFF000000 | entry.rarete().nomParchemin());
            line(graphics, sub, tx, y + 12, tw, entry.soldOut() ? Palette.RED : Palette.MUTED);
        }
        if (over && mouseX < tx)
        {
            hoverStack = entry.stack();
        }
        firstArticleAnchor(x, y, width, ROW_H);
        addHit(x, y, width, ROW_H, () -> onArticle(entry));
    }

    private void serviceCard(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final CatalogEntry entry,
      final CitePurse purse)
    {
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, SVC_H);
        final boolean on = selected != null && selected == entry.actionId();
        Ui.card(graphics, x, y, width, SVC_H, on, over, !entry.enabled() || entry.soldOut());
        graphics.renderItem(entry.stack(), x + 4, y + 5);
        final String figure = Wallet.format(entry.price());
        final int pw = 9 + 2 + font.width(figure);
        Ui.coinTight(graphics, x + width - 4 - pw, y + 8, 9);
        graphics.drawString(font, figure, x + width - 4 - font.width(figure), y + 9, !purse.canPay(entry.price()) ? Palette.RED : Palette.INK, false);
        final int tx = x + 24;
        final int tw = width - 24 - pw - 8;
        line(graphics, entry.title(), tx, y + 4, tw, Palette.INK);
        final String sub = entry.detail().isEmpty() ? sub(entry) : entry.detail();
        if (!sub.isEmpty())
        {
            line(graphics, sub, tx, y + 14, tw, Palette.MUTED);
        }
        firstArticleAnchor(x, y, width, SVC_H);
        addHit(x, y, width, SVC_H, () -> onArticle(entry));
    }

    /** The grey second line of a list row: stock news, else what the item's lore says first. */
    private static String sub(final CatalogEntry entry)
    {
        if (entry.soldOut())
        {
            return entry.restockMinutes() > 0 ? "Épuisé : revient sous " + entry.restockMinutes() + " min" : "Épuisé";
        }
        if (entry.stock() > 0)
        {
            return "Stock : " + entry.stock();
        }
        if (!entry.detail().isEmpty())
        {
            return entry.detail();
        }
        final var lore = entry.stack().get(net.minecraft.core.component.DataComponents.LORE);
        return lore == null || lore.lines().isEmpty() ? "" : lore.lines().getFirst().getString();
    }

    // ---------------------------------------------------------------- selling tab

    private int renderBag(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ry = y;
        ry = ItemSheet.wrapped(graphics, font, Component.literal(bagTitle()), x + 1, ry + 1, width - 2, Palette.INK) + 2;
        // Nine columns like the game's own inventory, slots narrowed down to 22 if the width asks for it
        final int cellW = Math.max(22, Math.min(CELL_W, width / 9));
        final int cols = Math.max(1, Math.min(9, width / cellW));
        // The 27 slots of the bag, then the hotbar a little apart
        for (int part = 0; part < 2; part++)
        {
            final int from = part == 0 ? 9 : 0;
            final int to = part == 0 ? 36 : 9;
            for (int slot = from; slot < to; slot++)
            {
                final int i = slot - from;
                bagCell(graphics, mouseX, mouseY, x + (i % cols) * cellW, ry + (i / cols) * CELL_H, cellW, slot);
            }
            ry += (to - from + cols - 1) / cols * CELL_H + 3;
        }
        // « Tout vendre »
        final long total = sellAllTotal();
        final int bw = Math.min(width, 170);
        final boolean over = Ui.inside(mouseX, mouseY, x, ry, bw, PriceButton.H);
        if (total > 0)
        {
            final boolean confirming = sellAllConfirm() && System.currentTimeMillis() < confirmUntil;
            PriceButton.draw(graphics, font, x, ry, bw, PriceButton.H, confirming ? "Confirmer" : "Tout vendre", total, 0, true, true, over);
            if (over && sellAllConfirm() && !confirming)
            {
                hint = "Deux clics : le second confirme.";
            }
            addHit(x, ry, bw, PriceButton.H, () -> {
                if (sellAllConfirm() && System.currentTimeMillis() >= confirmUntil)
                {
                    confirmUntil = System.currentTimeMillis() + CONFIRM_MS;
                    return;
                }
                confirmUntil = 0;
                selectedSlot = null;
                once(this::sellAll);
            });
        }
        else
        {
            Ui.button(graphics, font, x, ry, bw, PriceButton.H, "Rien à vendre ici", Ui.ButtonStyle.PRIMARY, false, false);
        }
        ry += PriceButton.H + 2;
        final String note = sellAllNote();
        if (note != null)
        {
            ry = small(graphics, note, x + 1, ry, width - 2, Palette.MUTED) + 2;
        }
        // What the vendor buys
        final List<CatalogEntry> lines = buybackLines();
        if (!lines.isEmpty())
        {
            ry += 3;
            ry = ItemSheet.wrapped(graphics, font, Component.literal("Ce qu'il rachète (" + lines.size() + ")"), x + 1, ry, width - 2, Palette.INK) + 2;
            final int lineCols = Math.max(1, width / CELL_W);
            for (int i = 0; i < lines.size(); i++)
            {
                final CatalogEntry line = lines.get(i);
                final int cx = x + (i % lineCols) * CELL_W;
                final int cy = ry + (i / lineCols) * CELL_H;
                final boolean have = held(line.stack()) >= line.stack().getCount();
                final boolean overLine = Ui.inside(mouseX, mouseY, cx, cy, CELL_W - 1, CELL_H - 1);
                slotPlate(graphics, cx + 2, cy, CELL_W - 4, !have, overLine, false);
                final int ix = cx + (CELL_W - 16) / 2;
                graphics.renderItem(line.stack(), ix, cy + 3);
                graphics.renderItemDecorations(font, line.stack(), ix, cy + 3);
                smallPrice(graphics, line.price(), true, cx + CELL_W / 2, cy + 24, CELL_W - 2, have ? Palette.GREEN : Palette.MUTED, -1);
                if (overLine)
                {
                    hint = "Rachète " + line.stack().getCount() + " × " + line.title() + " pour " + Wallet.format(line.price()) + " · tu en as " + held(line.stack());
                }
            }
            ry += (lines.size() + lineCols - 1) / lineCols * CELL_H;
        }
        return ry + 2;
    }

    private void bagCell(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int cellW, final int slot)
    {
        final ItemStack stack = bag(slot);
        final boolean over = Ui.inside(mouseX, mouseY, x, y, cellW - 1, CELL_H - 1);
        if (stack.isEmpty())
        {
            slotPlate(graphics, x + 2, y, cellW - 4, true, false, false);
            return;
        }
        final SellSlot sell = appraise(slot, stack);
        final boolean ok = sell.wanted() && sellMax(sell) > 0;
        final boolean on = selectedSlot != null && selectedSlot == slot;
        slotPlate(graphics, x + 2, y, cellW - 4, !sell.wanted(), over, on);
        if (ok)
        {
            graphics.fill(x + 3, y + 19, x + cellW - 3, y + 21, Palette.GREEN_LIGHT);
        }
        final int ix = x + (cellW - 16) / 2;
        graphics.renderItem(stack, ix, y + 3);
        graphics.renderItemDecorations(font, stack, ix, y + 3);
        if (sell.wanted())
        {
            smallPrice(graphics, sell.price(), true, x + cellW / 2, y + 24, cellW - 2, ok ? Palette.GREEN : Palette.MUTED, -1);
            addHit(x, y, cellW - 1, CELL_H - 1, () -> {
                if (Screen.hasShiftDown())
                {
                    if (sellMax(sell) > 0)
                    {
                        once(() -> sell(sell, 1));
                    }
                    return;
                }
                selectedSlot = slot;
                lots = 1;
                sheetScroll = 0;
            });
        }
        else
        {
            scaled(graphics, "—", x + cellW / 2F - font.width("—") * 0.375F, y + 24, 0.75F, Palette.MUTED);
        }
        if (over)
        {
            hoverStack = stack;
        }
    }

    // ---------------------------------------------------------------- recent sales

    private void renderRecent(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width,
      final List<ShopStatePayload.Recent> recent)
    {
        Ui.plate(graphics, x, y, x + width, y + STRIP_H - 2, Palette.PANEL, Palette.RULE, Palette.PANEL);
        small(graphics, "Vendu à l'instant : racheter", x + 4, y + 2, width - 8, Palette.MUTED);
        final CitePurse purse = purse();
        final int cols = Math.max(1, Math.min(6, (width - 6) / CELL_W));
        for (int i = 0; i < Math.min(cols, recent.size()); i++)
        {
            final ShopStatePayload.Recent sale = recent.get(i);
            final int cx = x + 3 + i * CELL_W;
            final int cy = y + 9;
            final boolean over = Ui.inside(mouseX, mouseY, cx, cy, CELL_W - 1, CELL_H - 1);
            final boolean poor = !purse.canPay(sale.price());
            slotPlate(graphics, cx + 2, cy, CELL_W - 4, poor, over, false);
            final int ix = cx + (CELL_W - 16) / 2;
            graphics.renderItem(sale.item(), ix, cy + 3);
            graphics.renderItemDecorations(font, sale.item(), ix, cy + 3, sale.units() > 1 ? String.valueOf(sale.units()) : null);
            smallPrice(graphics, sale.price(), false, cx + CELL_W / 2, cy + 23, CELL_W - 2, poor ? Palette.RED : Palette.INK, -1);
            if (over)
            {
                hint = "Racheter " + sale.units() + " × " + sale.item().getHoverName().getString() + " pour " + Wallet.format(sale.price()) + ", le prix reçu"
                  + (poor ? ". " + purse.refusal(sale.price()) : BankShare.shown(purse, sale.price()) ? ", dont " + Wallet.format(purse.fromBank(sale.price())) + " de la banque, "
                  + Wallet.format(purse.fee(sale.price())) + " de frais en plus." : ".");
            }
            if (!poor)
            {
                addHit(cx, cy, CELL_W - 1, CELL_H - 1, () -> once(() -> buyBack(sale)));
            }
        }
    }

    // ---------------------------------------------------------------- sheet

    private void renderSheet(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int top, final int width, final int bottom)
    {
        final int ix = x + 4;
        final int iw = width - 8;
        final CatalogEntry entry = selectedEntry();
        final SellSlot sell = selectedSell();
        if (entry == null && sell == null)
        {
            int ty = top + 30;
            ty = centred(graphics, selling() ? "Choisis un objet de ton sac" : "Choisis un article", ix, ty, iw, Palette.MUTED);
            centred(graphics, selling() ? "Maj+clic : vente directe" : "Maj+clic : achat direct", ix, ty + 6, iw, Palette.MUTED);
            return;
        }
        final int footH = footHeight(entry, sell);
        final int footTop = bottom - 4 - footH;
        // The upper part scrolls; the foot stays
        final int my = Ui.inside(mouseX, mouseY, x, top, width, footTop - top) ? mouseY : Integer.MIN_VALUE;
        sheetScroll = Math.max(0, Math.min(sheetScroll, sheetHeight - (footTop - 2 - top)));
        graphics.enableScissor(x, top + 1, x + width, footTop - 2);
        final LayoutClip clip = clip(top + 1, footTop - 2);
        final int start = top + 4 - sheetScroll;
        final int end = entry != null ? sheetTop(graphics, ix, start, iw, entry) : sellTop(graphics, ix, start, iw, sell);
        clip.restore();
        graphics.disableScissor();
        sheetHeight = end - start + 4;
        scrollbar(graphics, x + width - 3, top + 1, footTop - 2, sheetScroll, sheetHeight);
        graphics.fill(x + 3, footTop - 1, x + width - 3, footTop, Palette.RULE);
        if (entry != null)
        {
            buyFoot(graphics, mouseX, mouseY, ix, footTop + 2, iw, entry);
        }
        else
        {
            sellFoot(graphics, mouseX, mouseY, ix, footTop + 2, iw, sell);
        }
    }

    private int footHeight(@Nullable final CatalogEntry entry, @Nullable final SellSlot sell)
    {
        final boolean qty = entry != null ? showsQuantity(entry) : sell != null && sellQuantity(sell);
        return (qty ? 16 : 0) + PriceButton.H + 2 + 16;
    }

    private static boolean showsQuantity(final CatalogEntry entry)
    {
        return !entry.service() && entry.maxCount() > 1 && !entry.soldOut();
    }

    private boolean sellQuantity(final SellSlot sell)
    {
        return !sell.wholeSlot() && sellMax(sell) > 1;
    }

    private int sheetTop(final GuiGraphics graphics, final int x, final int y, final int width, final CatalogEntry entry)
    {
        int ty = pedestal(graphics, x, y, width, entry);
        ty = ItemSheet.wrapped(graphics, font, Component.literal(entry.title()), x, ty, width, 0xFF000000 | entry.rarete().nomParchemin()) + 2;
        if (!entry.detail().isEmpty())
        {
            ty = small(graphics, entry.detail(), x, ty, width, Palette.MUTED) + 3;
        }
        ty = sheetExtra(graphics, x, ty, width, entry);
        final boolean tooltip = sheetTooltip(entry);
        if (tooltip)
        {
            ty = ItemSheet.tooltipBlock(graphics, font, x, ty, width, ItemSheet.realTooltip(entry.stack(), entry.rarete()));
        }
        final List<Component> delta = tooltip ? ItemSheet.delta(entry.stack()) : List.of();
        for (final Component line : delta)
        {
            ty = ItemSheet.wrapped(graphics, font, line, x, ty, width, Palette.INK);
        }
        if (!delta.isEmpty())
        {
            ty += 3;
        }
        if (entry.restockMinutes() > 0)
        {
            ty = small(graphics, "Réassort : " + entry.restockMinutes() + " min après la dernière vente", x, ty, width, Palette.MUTED) + 2;
        }
        return ty;
    }

    private int sellTop(final GuiGraphics graphics, final int x, final int y, final int width, final SellSlot sell)
    {
        final Rarete rarete = Raretes.of(sell.stack());
        int ty = ItemSheet.pedestal(graphics, font, x, y, width, sell.stack(), rarete, "", false, mode() == 2 ? 3 : 2);
        ty = ItemSheet.wrapped(graphics, font, sell.stack().getHoverName(), x, ty, width, 0xFF000000 | rarete.nomParchemin()) + 2;
        for (final String line : sellLines(sell))
        {
            ty = small(graphics, line, x, ty, width, Palette.MUTED) + 1;
        }
        return ty + 2;
    }

    /** −, the count, +, MAX; returns the y below. */
    private int quantity(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final String label,
      final int max)
    {
        lots = Math.max(1, Math.min(lots, Math.max(1, max)));
        final int controls = 13 + 22 + 13 + 3 + 26;
        int bx = x;
        if (font.width(label) + 4 + controls <= width)
        {
            graphics.drawString(font, label, x, y + 3, Palette.MUTED, false);
            bx = x + width - controls;
        }
        else
        {
            bx = x + (width - controls) / 2;
        }
        step(graphics, mouseX, mouseY, bx, y, 13, "−", lots > 1, () -> lots = Math.max(1, lots - 1));
        final String n = String.valueOf(lots);
        graphics.drawString(font, n, bx + 13 + (22 - font.width(n)) / 2, y + 3, Palette.INK, false);
        step(graphics, mouseX, mouseY, bx + 35, y, 13, "+", lots < max, () -> lots = Math.min(Math.max(1, max), lots + 1));
        step(graphics, mouseX, mouseY, bx + 51, y, 26, "MAX", lots < max, () -> lots = Math.max(1, max));
        return y + 16;
    }

    private void step(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final String label,
      final boolean enabled, final Runnable action)
    {
        final boolean over = enabled && Ui.inside(mouseX, mouseY, x, y, width, 13);
        final int fill = !enabled ? Palette.PAPER_DARK : over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
        Ui.plate(graphics, x, y, x + width, y + 13, fill, Palette.RULE, fill);
        graphics.drawString(font, label, x + (width - font.width(label) + 1) / 2, y + 3, enabled ? Palette.INK : Palette.MUTED, false);
        if (enabled)
        {
            addHit(x, y, width, 13, action);
        }
    }

    private void buyFoot(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final CatalogEntry entry)
    {
        int ty = y;
        final int max = maxLots(entry);
        if (showsQuantity(entry))
        {
            ty = quantity(graphics, mouseX, mouseY, x, ty, width, entry.stack().getCount() > 1 ? "Lots" : "Quantité", max);
        }
        else
        {
            lots = 1;
        }
        ty = buyButton(graphics, mouseX, mouseY, x, ty, width, entry) + 2;
        final CitePurse purse = purse();
        final long total = entry.price() * lots;
        if (entry.soldOut())
        {
            small(graphics, entry.restockMinutes() > 0 ? "Revient sous " + entry.restockMinutes() + " min" : "Épuisé : reviens plus tard.", x, ty, width, Palette.RED);
        }
        else if (!entry.enabled() && !entry.why().isEmpty())
        {
            small(graphics, entry.why(), x, ty, width, Palette.RED);
        }
        else if (!purse.canPay(total))
        {
            small(graphics, "Il te manque " + Wallet.format(purse.missing(total)), x, ty, width, Palette.RED);
        }
        else
        {
            BankShare.draw(graphics, font, x, ty, width, purse, total, Palette.MUTED);
            small(graphics, "Il te restera " + Wallet.format(purse.left(total)), x, ty + BankShare.height(purse, total), width, Palette.MUTED);
        }
    }

    /** The main button of an article; returns the y below. */
    private int buyButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final CatalogEntry entry)
    {
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, PriceButton.H);
        if (entry.soldOut())
        {
            Ui.button(graphics, font, x, y, width, PriceButton.H, "Épuisé", Ui.ButtonStyle.PRIMARY, false, false);
            return y + PriceButton.H;
        }
        final long total = entry.price() * lots;
        final CitePurse purse = purse();
        final boolean ok = entry.enabled() && purse.canPay(total) && !busy();
        PriceButton.draw(graphics, font, x, y, width, PriceButton.H, verb(entry), total, purse, ok, over);
        buyAnchor(x, y, width, PriceButton.H, Integer.MIN_VALUE, Integer.MAX_VALUE);
        if (ok)
        {
            final int count = lots;
            addHit(x, y, width, PriceButton.H, () -> once(() -> {
                buy(entry, count);
                lots = 1;
            }));
        }
        else if (over && !entry.why().isEmpty())
        {
            hint = entry.why();
        }
        return y + PriceButton.H;
    }

    private void sellFoot(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final SellSlot sell)
    {
        int ty = y;
        final int max = sellMax(sell);
        if (sellQuantity(sell))
        {
            ty = quantity(graphics, mouseX, mouseY, x, ty, width, "Lots", max);
        }
        else
        {
            lots = 1;
        }
        ty = sellButton(graphics, mouseX, mouseY, x, ty, width, sell, max) + 2;
        if (max == 0)
        {
            small(graphics, "Il t'en faut " + sell.lot() + ".", x, ty, width, Palette.RED);
        }
    }

    private int sellButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final SellSlot sell,
      final int max)
    {
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, PriceButton.H);
        final int units = sell.wholeSlot() ? sell.stack().getCount() : sell.lot() * lots;
        PriceButton.draw(graphics, font, x, y, width, PriceButton.H, "Vendre " + units, sell.price() * lots, 0, max > 0, true, over);
        if (max > 0)
        {
            final int count = lots;
            addHit(x, y, width, PriceButton.H, () -> once(() -> {
                sell(sell, count);
                lots = 1;
            }));
        }
        return y + PriceButton.H;
    }

    /** Narrow layout: the selection's quantity and button under the articles; returns its height (0 when nothing is selected). */
    private int renderNarrowBar(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int bottom, final int width)
    {
        final CatalogEntry entry = selectedEntry();
        final SellSlot sell = selectedSell();
        if (entry == null && sell == null)
        {
            return 0;
        }
        final int own = entry != null ? buyBarExtraHeight(entry, width - 6) : 0;
        final int share = entry != null && !entry.soldOut() && entry.enabled() ? BankShare.height(purse(), entry.price() * lots) : 0;
        final int extra = own + share;
        final int y = bottom - 21;
        Ui.plate(graphics, x, y - 1 - extra, x + width, bottom, Palette.PANEL, Palette.RULE, Palette.PANEL);
        if (own > 0)
        {
            buyBarExtra(graphics, x + 3, y - extra, width - 6, own, entry);
        }
        if (share > 0)
        {
            BankShare.draw(graphics, font, x + 3, y - share + 1, width - 6, purse(), entry.price() * lots, Palette.MUTED);
        }
        int bx = x + 3;
        final boolean qty = entry != null ? showsQuantity(entry) : sellQuantity(sell);
        if (qty)
        {
            final int max = entry != null ? maxLots(entry) : sellMax(sell);
            quantity(graphics, mouseX, mouseY, bx, y + 3, 77, "", max);
            bx += 80;
        }
        final int bw = x + width - 3 - bx;
        if (entry != null)
        {
            buyButton(graphics, mouseX, mouseY, bx, y + 1, bw, entry);
            if (Ui.inside(mouseX, mouseY, bx, y + 1, bw, PriceButton.H) && hint == null)
            {
                final CitePurse purse = purse();
                final long total = entry.price() * lots;
                hint = purse.canPay(total) ? "Il te restera " + Wallet.format(purse.left(total)) : purse.refusal(total);
            }
        }
        else
        {
            sellButton(graphics, mouseX, mouseY, bx, y + 1, bw, sell, sellMax(sell));
        }
        return 23 + extra;
    }

    // ---------------------------------------------------------------- drawing helpers

    /** A slot's plate: gold edge when selected, darker when it cannot be used. */
    private static void slotPlate(final GuiGraphics graphics, final int x, final int y, final int width, final boolean dim, final boolean over, final boolean on)
    {
        final int fill = dim ? Palette.PAPER_DARK : over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
        Ui.plate(graphics, x, y, x + width, y + 22, fill, on ? Palette.SELECTED : over ? Palette.EDGE : Palette.RULE, fill);
        if (on)
        {
            graphics.renderOutline(x + 1, y + 1, width - 2, 20, Palette.SELECTED);
        }
    }

    /** A pale veil over what is drawn there (items render in depth: the veil goes above them). */
    private static void veil(final GuiGraphics graphics, final int x, final int y, final int width, final int height)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250);
        graphics.fill(x, y, x + width, y + height, 0x99DCC48E);
        graphics.pose().popPose();
    }

    /**
     * A price under a slot, centred on cx: coin and full figure at three quarters, else the compact figure, else the
     * compact figure without the coin. {@code over} replaces the colour when not -1.
     */
    private void smallPrice(final GuiGraphics graphics, final long price, final boolean earning, final int cx, final int y, final int maxW, final int color,
      final int over)
    {
        final String sign = earning ? "+" : "";
        final String[] figures = {sign + Wallet.format(price), sign + InterregneHud.compact(price)};
        final int ink = over == -1 ? color : over;
        for (int pass = 0; pass < 3; pass++)
        {
            final String figure = figures[Math.min(pass, 1)];
            final boolean coin = pass < 2;
            final float textW = font.width(figure) * 0.75F;
            final float total = textW + (coin ? 7 : 0);
            if (total <= maxW || pass == 2)
            {
                float px = cx - total / 2F;
                if (coin)
                {
                    Ui.coinTight(graphics, Math.round(px), y, 6);
                    px += 7;
                }
                scaled(graphics, figure, px, y, 0.75F, ink);
                return;
            }
        }
    }

    private void scaled(final GuiGraphics graphics, final String text, final float x, final float y, final float scale, final int color)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    /**
     * One line that never runs out of its width: full size when it fits, three quarters otherwise, cut only when even
     * that is too long. Returns the width drawn.
     */
    private int line(final GuiGraphics graphics, final String text, final int x, final int y, final int width, final int color)
    {
        final int full = font.width(text);
        if (full <= width)
        {
            graphics.drawString(font, text, x, y, color, false);
            return full;
        }
        if (full * 0.75F <= width)
        {
            scaled(graphics, text, x, y + 1, 0.75F, color);
            return Math.round(full * 0.75F);
        }
        final String cut = Ui.fit(font, text, Math.round(width / 0.75F));
        scaled(graphics, cut, x, y + 1, 0.75F, color);
        return Math.round(font.width(cut) * 0.75F);
    }

    /** Small text (three quarters) wrapped to the width; returns the y below. */
    private int small(final GuiGraphics graphics, final String text, final int x, final int y, final int width, final int color)
    {
        int ty = y;
        for (final FormattedCharSequence line : font.split(Component.literal(text), Math.round(width / 0.75F)))
        {
            graphics.pose().pushPose();
            graphics.pose().translate(x, ty, 0);
            graphics.pose().scale(0.75F, 0.75F, 1);
            graphics.drawString(font, line, 0, 0, color, false);
            graphics.pose().popPose();
            ty += 7;
        }
        return ty;
    }

    private int centred(final GuiGraphics graphics, final String text, final int x, final int y, final int width, final int color)
    {
        int ty = y;
        for (final FormattedCharSequence line : font.split(Component.literal(text), width))
        {
            graphics.drawString(font, line, x + (width - font.width(line)) / 2, ty, color, false);
            ty += 10;
        }
        return ty;
    }

    // ---------------------------------------------------------------- input

    /** The visible part of a scrolled region, for click targets drawn in it. */
    private final class LayoutClip
    {
        private final int top;
        private final int bottom;

        private LayoutClip(final int top, final int bottom)
        {
            this.top = clipTop;
            this.bottom = clipBottom;
            clipTop = top;
            clipBottom = bottom;
        }

        private void restore()
        {
            clipTop = top;
            clipBottom = bottom;
        }
    }

    private LayoutClip clip(final int top, final int bottom)
    {
        return new LayoutClip(top, bottom);
    }

    private void addHit(final int x, final int y, final int width, final int height, final Runnable action)
    {
        final int hitTop = Math.max(y, clipTop);
        final int hitBottom = Math.min(y + height, clipBottom);
        if (hitBottom > hitTop)
        {
            hits.add(new Hit(x, hitTop, width, hitBottom - hitTop, action));
        }
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        if (search != null && search.isVisible() && search.isMouseOver(mouseX, mouseY))
        {
            setFocused(search);
            search.setFocused(true);
            return search.mouseClicked(mouseX, mouseY, 0);
        }
        if (search != null)
        {
            search.setFocused(false);
        }
        for (final Hit hit : List.copyOf(hits))
        {
            if (Ui.inside(mouseX, mouseY, hit.x(), hit.y(), hit.width(), hit.height()))
            {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                hit.action().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        // While typing a search, letters must not trigger key bindings
        if (search != null && search.isFocused() && keyCode != 256)
        {
            return search.keyPressed(keyCode, scanCode, modifiers) || search.canConsumeInput();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(final char codePoint, final int modifiers)
    {
        if (search != null && search.isFocused())
        {
            return search.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        final int delta = (int) (scrollY * 12);
        if (mouseX >= sheetLeft)
        {
            sheetScroll -= delta;
        }
        else if (mouseX < tabsRight)
        {
            tabScroll -= delta;
        }
        else
        {
            scroll -= delta;
        }
        return true;
    }
}
