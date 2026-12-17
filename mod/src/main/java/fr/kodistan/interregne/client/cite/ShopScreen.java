package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopActionPayload;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopStatePayload;
import fr.kodistan.interregne.cite.sud.SudShops;
import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.client.ui.CatalogEntry;
import fr.kodistan.interregne.client.ui.CatalogScreen;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rarete.Rarete;
import fr.kodistan.interregne.rarete.Raretes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A city vendor's shop on the common {@link CatalogScreen}: the vendor's offers on their shelves, a « Revendre » tab
 * (« Encaisser » at the casino's changer) when the vendor buys things back, and what the player just sold here, which
 * they may buy back at the price received. Every click goes to the server, which answers with the new state.
 */
public class ShopScreen extends CatalogScreen
{
    private ShopStatePayload state;
    private List<CatalogEntry> offers = List.of();
    private List<CatalogEntry> buyback = List.of();

    protected ShopScreen(final ShopStatePayload state)
    {
        super(Component.literal(state.name()));
        accept(state);
    }

    private void accept(final ShopStatePayload payload)
    {
        answered();
        state = payload;
        offers = entries(payload.offers());
        buyback = entries(payload.buyback());
    }

    private static List<CatalogEntry> entries(final List<ShopStatePayload.Row> rows)
    {
        final List<CatalogEntry> entries = new ArrayList<>();
        for (final ShopStatePayload.Row row : rows)
        {
            final ItemStack item = row.item();
            final String title = (item.getCount() > 1 ? item.getCount() + " × " : "") + ShopCatalog.label(item);
            final Rarete rarete = Raretes.of(item);
            entries.add(new CatalogEntry(row.index(), item, title, row.price(), row.stock(), row.category(), rarete, row.service(), row.detail(),
              row.restockMinutes(), row.maxCount(), true, ""));
        }
        return entries;
    }

    /** The stable-master's shop is the stables window (horse preview and stats); every other vendor's, the plain one. */
    private static ShopScreen of(final ShopStatePayload payload)
    {
        return SudShops.STABLE.equals(payload.vendor()) ? new StableScreen(payload) : new ShopScreen(payload);
    }

    public static void receive(final ShopStatePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ShopScreen open && open.state.entity() == payload.entity())
        {
            open.accept(payload);
            return;
        }
        mc.setScreen(of(payload));
    }

    // ---------------------------------------------------------------- CatalogScreen

    @Override
    protected List<CatalogEntry> offers()
    {
        return offers;
    }

    @Override
    protected List<CatalogEntry> buybackLines()
    {
        return buyback;
    }

    @Nullable
    @Override
    protected String sellTabLabel()
    {
        if (buyback.isEmpty())
        {
            return null;
        }
        return "croupier".equals(state.vendor()) ? "Encaisser" : "Revendre";
    }

    @Override
    protected SellSlot appraise(final int slot, final ItemStack stack)
    {
        for (final CatalogEntry line : buyback)
        {
            if (ItemStack.isSameItemSameComponents(stack, line.stack()))
            {
                return new SellSlot(slot, stack, line.price(), line.stack().getCount(), line.actionId(), false);
            }
        }
        return new SellSlot(slot, stack, 0, 1, -1, false);
    }

    @Override
    protected int sellMax(final SellSlot slot)
    {
        return Math.min(64, held(slot.stack()) / Math.max(1, slot.lot()));
    }

    @Override
    protected List<String> sellLines(final SellSlot slot)
    {
        return List.of("Rachète par lots de " + slot.lot(), Wallet.format(slot.price()) + " le lot", "Vous en avez " + held(slot.stack()));
    }

    @Override
    protected String bagTitle()
    {
        return "Votre sac : en vert ce qu'il rachète";
    }

    @Override
    protected long sellAllTotal()
    {
        if (state.entity() >= 0)
        {
            return state.sellAllTotal();
        }
        // UiShot: no server, the total is worked out here as the server would
        final long[] prices = buyback.stream().mapToLong(CatalogEntry::price).toArray();
        final int[] lots = ShopService.sellAllLots(buyback.stream().map(CatalogEntry::stack).toList(), prices, this::held);
        long total = 0;
        for (int i = 0; i < lots.length; i++)
        {
            total += prices[i] * lots[i];
        }
        return total;
    }

    @Override
    protected List<ShopStatePayload.Recent> recent()
    {
        return state.recent();
    }

    @Override
    protected String notice()
    {
        return state.notice();
    }

    @Override
    protected boolean noticeOk()
    {
        return state.ok();
    }

    @Override
    protected String vendor()
    {
        return state.vendor();
    }

    @Override
    protected void buy(final CatalogEntry entry, final int count)
    {
        send(ShopActionPayload.BUY, entry.actionId(), count, ShopActionPayload.NO_QUOTE);
    }

    @Override
    protected void sell(final SellSlot slot, final int lots)
    {
        send(ShopActionPayload.SELL, slot.actionId(), lots, ShopActionPayload.NO_QUOTE);
    }

    @Override
    protected void sellAll()
    {
        send(ShopActionPayload.SELL_ALL, 0, 1, ShopActionPayload.NO_QUOTE);
    }

    @Override
    protected void buyBack(final ShopStatePayload.Recent sale)
    {
        send(ShopActionPayload.BUY_BACK, sale.id(), 1, sale.price());
    }

    private void send(final int action, final int index, final int count, final long quote)
    {
        if (state.entity() >= 0)
        {
            PacketDistributor.sendToServer(new ShopActionPayload(state.entity(), action, index, count, quote));
        }
    }

    // ---------------------------------------------------------------- UiShot

    /**
     * UiShot (screen=boutique): a shop with fake lines, on its buy or its buy-back tab.
     */
    /**
     * The offers can be sorted by category (the tutorial's first-open guide points at one).
     */
    public boolean hasCategories()
    {
        return !categories().isEmpty();
    }

    /**
     * The vendor buys things back (« vendre » tab).
     */
    public boolean hasBuyback()
    {
        return !buyback.isEmpty();
    }

    @Override
    protected void tabAnchor(final String key, final boolean current, final int x, final int y, final int width, final int height, final int clipTop,
      final int clipBottom)
    {
        // The last tab that would change what shows: the selling tab when there is one, else a category
        if (!current)
        {
            Anchors.mark(Anchors.SHOP_CATEGORY, x, y, width, height, clipTop, clipBottom);
        }
    }

    @Override
    protected void tabChosen(final String key)
    {
        Signals.fire(Signals.SHOP_CATEGORY, SELL.equals(key) ? "revendre" : key.isEmpty() ? "tout" : key);
    }

    @Override
    protected void buyAnchor(final int x, final int y, final int width, final int height, final int clipTop, final int clipBottom)
    {
        Anchors.mark(Anchors.SHOP_BUY, x, y, width, height, clipTop, clipBottom);
    }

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
        final ShopScreen screen = new ShopScreen(new ShopStatePayload(-1, "Colporteur", offers, rachat, "Acheté : 4 × Pain.", true, "colporteur", List.of(), 0));
        if (buyback)
        {
            fakeBag(screen.buyback);
            screen.showTab(SELL);
        }
        Minecraft.getInstance().setScreen(screen);
    }

    /**
     * UiShot (screen=boutique:&lt;vendeur&gt;): the vendor's real catalogue, read from the mod's own data, on « Tout » (or
     * its nth shelf), on its selling tab with a faked bag, with an article selected ({@code sheet}), or with recent sales
     * to buy back ({@code recent}).
     */
    public static void openForUiShot(final String vendor, final int categoryIndex, final boolean selling, final boolean sheet, final boolean recent)
    {
        openForUiShot(vendor, categoryIndex, selling, sheet, recent, -1);
    }

    /** Same, with the catalogue's line {@code article} selected (-1: none). */
    public static void openForUiShot(final String vendor, final int categoryIndex, final boolean selling, final boolean sheet, final boolean recent,
      final int article)
    {
        final Minecraft mc = Minecraft.getInstance();
        final String path = "/data/interregne/" + ShopCatalogs.FOLDER + "/" + vendor + ".json";
        try (var in = ShopScreen.class.getResourceAsStream(path))
        {
            if (in == null || mc.level == null)
            {
                InterregneMod.LOGGER.warn("UiShot : pas de catalogue {}", vendor);
                return;
            }
            final com.google.gson.JsonObject json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
              .getAsJsonObject();
            final ShopCatalog catalog = ShopCatalog.parse(vendor, json, mc.level.registryAccess(), w -> InterregneMod.LOGGER.warn("UiShot : {}", w));
            final List<ShopStatePayload.Row> offers = new ArrayList<>();
            for (final ShopCatalog.Offer offer : catalog.offers())
            {
                final CustomData data = offer.item().get(DataComponents.CUSTOM_DATA);
                final boolean service = (data != null && data.contains("service")) || "Services".equalsIgnoreCase(offer.category());
                // A horse goes one per click, as the stables' behaviour tells the real window
                final boolean horse = SudShops.STABLE.equals(vendor) && offer.index() < SudShops.HORSES.size();
                offers.add(new ShopStatePayload.Row(offer.index(), offer.item(), offer.price(), offer.stock(), offer.category(), service, "", offer.restockMinutes(),
                  service || horse ? 1 : 64));
                if (!net.minecraft.client.resources.language.I18n.exists(offer.item().getDescriptionId()))
                {
                    InterregneMod.LOGGER.warn("UiShot : {} sans nom traduit ({})", offer.item().getDescriptionId(), vendor);
                }
            }
            final List<ShopStatePayload.Row> rachat = new ArrayList<>();
            for (final ShopCatalog.Offer line : catalog.buyback())
            {
                rachat.add(new ShopStatePayload.Row(line.index(), line.item(), line.price(), -1, line.category(), false, "", 0, 64));
            }
            final List<ShopStatePayload.Recent> sales = new ArrayList<>();
            if (recent)
            {
                int id = 1;
                for (final ShopCatalog.Offer line : catalog.buyback().subList(0, Math.min(3, catalog.buyback().size())))
                {
                    sales.add(new ShopStatePayload.Recent(id, line.item().copyWithCount(Math.min(64, line.item().getCount() * 2)), line.item().getCount() * 2,
                      line.price() * 2));
                    id++;
                }
                if (sales.isEmpty() && !catalog.offers().isEmpty())
                {
                    final ShopCatalog.Offer first = catalog.offers().getFirst();
                    sales.add(new ShopStatePayload.Recent(1, first.item().copy(), first.item().getCount(), first.price() / 2));
                }
            }
            final String notice = recent && !sales.isEmpty() ? "Vendu : " + sales.getFirst().units() + " × " + sales.getFirst().item().getHoverName().getString() + "." : "";
            final ShopScreen screen = of(new ShopStatePayload(-1, catalog.displayName(), offers, rachat, notice, true, vendor, sales, 0));
            final List<String> categories = screen.categories();
            if (categoryIndex >= 0 && categoryIndex < categories.size())
            {
                screen.showTab(categories.get(categoryIndex));
            }
            if (selling && !screen.buyback.isEmpty())
            {
                fakeBag(screen.buyback);
                screen.showTab(SELL);
                screen.preselectSlot(9);
            }
            if (sheet && !screen.offers.isEmpty())
            {
                screen.preselect(showcase(screen.offers).actionId());
            }
            if (article >= 0)
            {
                screen.preselect(article);
            }
            if (screen instanceof StableScreen stable)
            {
                // A still preview: every size of the capture shows the horse at the same angle
                stable.holdStill();
            }
            mc.setScreen(screen);
        }
        catch (final java.io.IOException e)
        {
            InterregneMod.LOGGER.warn("UiShot : catalogue {} illisible", vendor, e);
        }
    }

    /** The article a sheet capture shows: the rarest piece of gear, else the rarest article, else the first. */
    private static CatalogEntry showcase(final List<CatalogEntry> entries)
    {
        CatalogEntry best = entries.getFirst();
        for (final CatalogEntry entry : entries)
        {
            final boolean gear = Raretes.estEquipement(entry.stack().getItem());
            final boolean bestGear = Raretes.estEquipement(best.stack().getItem());
            if (gear && !bestGear || gear == bestGear && entry.rarete().ordinal() > best.rarete().ordinal())
            {
                best = entry;
            }
        }
        return best;
    }

    /** A bag for the selling tab: some of what the vendor buys back (enough for a few lots), and things it does not. */
    private static void fakeBag(final List<CatalogEntry> buyback)
    {
        final List<ItemStack> bag = new ArrayList<>();
        for (int i = 0; i < 36; i++)
        {
            bag.add(ItemStack.EMPTY);
        }
        int slot = 9;
        for (final CatalogEntry line : buyback.subList(0, Math.min(4, buyback.size())))
        {
            bag.set(slot++, line.stack().copyWithCount(Math.min(line.stack().getMaxStackSize(), line.stack().getCount() * 3)));
        }
        bag.set(slot++, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 37));
        bag.set(slot, new ItemStack(net.minecraft.world.item.Items.TORCH, 12));
        bag.set(0, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        bag.set(1, new ItemStack(net.minecraft.world.item.Items.BREAD, 9));
        DevOverrides.bag = bag;
    }
}
