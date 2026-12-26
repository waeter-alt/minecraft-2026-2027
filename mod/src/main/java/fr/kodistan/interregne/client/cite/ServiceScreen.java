package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.services.ServiceActionPayload;
import fr.kodistan.interregne.cite.services.ServiceStatePayload;
import fr.kodistan.interregne.cite.services.ServiceStatePayload.Row;
import fr.kodistan.interregne.cite.shop.ShopStatePayload;
import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.client.ui.CatalogEntry;
import fr.kodistan.interregne.client.ui.CatalogScreen;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rarete.Raretes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The auction house (Hôtel des Ventes) on the common {@link CatalogScreen}: what the Empire resells, one unit per click,
 * and a « Vendre à l'Empire » tab with the bag, each slot at the Empire's fixed price. « Tout vendre » takes only the
 * bag (never the hotbar) and only what the Empire lists, and asks a second click. The price is inside the button; every
 * click goes to the server, which checks it all again (the price seen is sent with it) and answers with the new state.
 */
public final class ServiceScreen extends CatalogScreen
{
    private ServiceStatePayload state;
    private List<CatalogEntry> offers = List.of();

    private ServiceScreen(final ServiceStatePayload state)
    {
        super(Component.literal(state.name()));
        accept(state);
    }

    private void accept(final ServiceStatePayload payload)
    {
        answered();
        state = payload;
        final List<CatalogEntry> entries = new ArrayList<>();
        for (final Row row : payload.first())
        {
            entries.add(new CatalogEntry(row.index(), row.item(), row.title(), row.price(), -1, "", Raretes.of(row.item()), false, row.detail(), 0, 1,
              row.enabled(), row.why()));
        }
        offers = entries;
    }

    public static void receive(final ServiceStatePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ServiceScreen open && open.state.entity() == payload.entity())
        {
            open.accept(payload);
            return;
        }
        mc.setScreen(new ServiceScreen(payload));
    }

    private boolean auction()
    {
        return state.vendor().equals("commissaire_priseur");
    }

    /**
     * The Hôtel des ventes' window (the tutorial's first-open guide is for it).
     */
    public boolean isAuction()
    {
        return auction();
    }

    /**
     * On the « Vendre à l'Empire » tab.
     */
    public boolean sellingTab()
    {
        return auction() && onSellTab();
    }

    @Override
    protected void tabAnchor(final String key, final boolean current, final int x, final int y, final int width, final int height, final int clipTop,
      final int clipBottom)
    {
        if (SELL.equals(key) && !current)
        {
            Anchors.mark(Anchors.HDV_TAB_SELL, x, y, width, height, clipTop, clipBottom);
        }
    }

    @Override
    protected void tabChosen(final String key)
    {
        Signals.fire(Signals.SERVICE_TAB, SELL.equals(key) ? "vendre" : "acheter");
    }

    @Override
    protected void buyAnchor(final int x, final int y, final int width, final int height, final int clipTop, final int clipBottom)
    {
        Anchors.mark(Anchors.HDV_BUY, x, y, width, height, clipTop, clipBottom);
    }

    @Nullable
    private Row sellRow(final int slot)
    {
        for (final Row row : state.second())
        {
            if (row.index() == slot)
            {
                return row;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- CatalogScreen

    @Override
    protected List<CatalogEntry> offers()
    {
        return offers;
    }

    @Nullable
    @Override
    protected String sellTabLabel()
    {
        return auction() ? "Vendre à l'Empire" : null;
    }

    @Override
    protected SellSlot appraise(final int slot, final ItemStack stack)
    {
        final Row row = sellRow(slot);
        if (row == null || !ItemStack.isSameItem(row.item(), stack))
        {
            return new SellSlot(slot, stack, 0, 1, slot, true);
        }
        return new SellSlot(slot, stack, row.price(), stack.getCount(), slot, true);
    }

    @Override
    protected int sellMax(final SellSlot slot)
    {
        return slot.wanted() ? 1 : 0;
    }

    @Override
    protected List<String> sellLines(final SellSlot slot)
    {
        final Row row = sellRow(slot.slot());
        final List<String> lines = new ArrayList<>();
        if (row != null && !row.detail().isEmpty())
        {
            lines.add(row.detail());
        }
        return lines;
    }

    @Override
    protected String bagTitle()
    {
        return null;
    }

    @Override
    protected long sellAllTotal()
    {
        return state.sellAllTotal();
    }

    @Override
    protected boolean sellAllConfirm()
    {
        return true;
    }

    @Override
    protected String sellAllNote()
    {
        return "Hors barre d'action, seulement ce que l'Empire répertorie.";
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
        send(ServiceActionPayload.BUY_LOT, entry.actionId(), entry.price());
    }

    @Override
    protected void sell(final SellSlot slot, final int lots)
    {
        send(ServiceActionPayload.SELL_SLOT, slot.actionId(), slot.price());
    }

    @Override
    protected void sellAll()
    {
        send(ServiceActionPayload.SELL_ALL, 0, state.sellAllTotal());
    }

    @Override
    protected void buyBack(final ShopStatePayload.Recent sale)
    {
        send(ServiceActionPayload.BUY_BACK, sale.id(), sale.price());
    }

    private void send(final int action, final int index, final long quote)
    {
        if (state.entity() >= 0)
        {
            PacketDistributor.sendToServer(new ServiceActionPayload(state.entity(), action, index, quote));
        }
    }

    // ---------------------------------------------------------------- UiShot

    /**
     * UiShot (screen=services): the auction house with fake lines, on its buy tab ({@code hdv-achat}) or its selling tab
     * ({@code hdv-vente}), with a lot selected ({@code sheet}) or recent sales to buy back ({@code recent}).
     */
    public static void openForUiShot(final String which, final boolean sheet, final boolean recent)
    {
        final boolean sceptre = which.equals("hdv-vente-sceptre");
        final boolean selling = sceptre || which.equals("hdv-vente");
        final List<Integer> none = List.of();
        final List<Row> resale = List.of(
          new Row(1, new ItemStack(Items.DIAMOND), "Diamant", "En stock : 6", 32, true, "", none, 0),
          new Row(2, new ItemStack(Items.IRON_INGOT), "Lingot de fer", "En stock : 140", 4, true, "", none, 0),
          new Row(3, new ItemStack(Items.AMETHYST_SHARD), "Éclat d'améthyste", "En stock : 1", 72, true, "", none, 0),
          new Row(4, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), "Pomme d'or enchantée", "En stock : 2", 400, true, "", none, 0),
          new Row(5, new ItemStack(Items.DIAMOND_CHESTPLATE), "Plastron en diamant", "En stock : 1", 1_850, true, "", none, 0),
          new Row(6, new ItemStack(Items.SADDLE), "Selle", "En stock : 3", 60, true, "", none, 0));
        // The bag: wheat and emeralds in the bag, a book, and a sword in the hotbar (sold one by one only)
        final List<ItemStack> bag = new ArrayList<>();
        for (int i = 0; i < 36; i++)
        {
            bag.add(ItemStack.EMPTY);
        }
        bag.set(9, new ItemStack(Items.WHEAT, 48));
        bag.set(10, new ItemStack(Items.EMERALD, 12));
        bag.set(11, new ItemStack(Items.BOOK));
        bag.set(12, new ItemStack(Items.COBBLESTONE, 64));
        bag.set(13, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("structurize", "sceptergold"))));
        bag.set(0, new ItemStack(Items.IRON_SWORD));
        DevOverrides.bag = bag;
        final List<Row> sellable = List.of(
          new Row(9, bag.get(9).copy(), "48 × Blé", "1 la pièce", 48, true, "", none, 0),
          new Row(10, bag.get(10).copy(), "12 × Émeraude", "8 la pièce", 96, true, "", none, 0),
          new Row(11, bag.get(11).copy(), "Livre", "", 1, true, "", none, 0),
          new Row(13, bag.get(13).copy(), bag.get(13).getHoverName().getString(), "", 1, true, "", none, 0),
          new Row(0, bag.get(0).copy(), "Épée en fer", "", 12, true, "", none, 0));
        final List<ShopStatePayload.Recent> sales = recent
          ? List.of(new ShopStatePayload.Recent(7, new ItemStack(Items.WHEAT, 48), 48, 48), new ShopStatePayload.Recent(8, new ItemStack(Items.EMERALD, 12), 12, 96))
          : List.of();
        final String notice = sceptre ? "Vendu : 1 × " + bag.get(13).getHoverName().getString() + " pour " + Wallet.couronnes(1, null) + "." : recent ? "Vendu : 48 × Blé pour " + Wallet.format(48) + " couronnes." : "";
        final ServiceScreen screen = new ServiceScreen(new ServiceStatePayload(-1, "commissaire_priseur", "Commissaire-priseur", resale, sellable, notice, true,
          sales, 144));
        if (selling)
        {
            screen.showTab(SELL);
            if (sheet)
            {
                screen.preselectSlot(sceptre ? 13 : 10);
            }
        }
        else if (sheet)
        {
            screen.preselect(5);
        }
        Minecraft.getInstance().setScreen(screen);
    }
}
