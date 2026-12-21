package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.cite.services.ServiceStatePayload.Row;
import fr.kodistan.interregne.cite.shop.RecentSales;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.CitePayment;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Hôtel des Ventes: the Empire buys anything of value off the player at a fixed price, and sells it again, dearer,
 * from a shared catalogue made of what it bought. Never a sale order between players: the price is the Empire's,
 * whoever is at the counter. A sale can be bought back for what it paid while the lot it went into still holds it
 * ({@link RecentSales}); « Tout vendre » only sells the bag (never the hotbar), only what the table names or tags, and
 * opens at most {@link #SELL_ALL_NEW_LOTS} new lots, so one player cannot empty their bag by accident or push every
 * other lot off the shared shelves.
 */
final class AuctionHouse implements Services.Service
{
    /** New lots one « Tout vendre » may open on the shared shelves. */
    static final int SELL_ALL_NEW_LOTS = 12;

    /** What « Tout vendre » would sell now: bag slots, their total, and whether the new-lot cap left some out. */
    private record Plan(List<Integer> slots, long total, boolean capped)
    {
    }

    /** Priced by the table itself (by item or by tag), not merely worth the default price. */
    private static boolean listed(final ItemStack stack)
    {
        final ServiceData.Buyback table = ServiceData.buyback();
        if (table.prices().containsKey(stack.getItem()))
        {
            return true;
        }
        for (final var tag : table.tags().keySet())
        {
            if (stack.is(tag))
            {
                return true;
            }
        }
        return false;
    }

    private static Plan plan(final ServerPlayer player)
    {
        final ResaleStock stock = ResaleStock.get(player.server);
        final List<ItemStack> items = player.getInventory().items;
        final List<ItemStack> opened = new ArrayList<>();
        final List<Integer> slots = new ArrayList<>();
        long total = 0;
        boolean capped = false;
        for (int slot = Inventory.getSelectionSize(); slot < items.size(); slot++)
        {
            final ItemStack stack = items.get(slot);
            if (slot == player.getInventory().selected || stack.isEmpty() || Appraisal.refusal(stack) != null || !listed(stack))
            {
                continue;
            }
            if (!stock.has(stack) && opened.stream().noneMatch(o -> ItemStack.isSameItemSameComponents(o, stack)))
            {
                if (opened.size() >= SELL_ALL_NEW_LOTS)
                {
                    capped = true;
                    continue;
                }
                opened.add(stack);
            }
            slots.add(slot);
            total += Appraisal.total(stack);
        }
        return new Plan(slots, total, capped);
    }

    @Override
    public ServiceStatePayload state(final ServerPlayer player, final ShopkeeperEntity vendor, final String name, @Nullable final String notice, final boolean ok)
    {
        final List<Row> resale = new ArrayList<>();
        for (final ResaleStock.Lot lot : ResaleStock.get(player.server).lots().reversed())
        {
            final ItemStack item = lot.item();
            resale.add(new Row(lot.id(), item, item.getHoverName().getString(), "En stock : " + lot.count(), Appraisal.resale(item), true, "", List.of(), 0));
        }
        final List<Row> sellable = new ArrayList<>();
        final List<ItemStack> items = player.getInventory().items;
        for (int slot = 0; slot < items.size(); slot++)
        {
            final ItemStack stack = items.get(slot);
            if (!stack.isEmpty() && Appraisal.refusal(stack) == null)
            {
                final String unit = stack.getCount() > 1 ? Wallet.format(Appraisal.unit(stack)) + " la pièce" : "";
                sellable.add(new Row(slot, stack.copy(), (stack.getCount() > 1 ? stack.getCount() + " × " : "") + stack.getHoverName().getString(), unit,
                  Appraisal.total(stack), true, "", List.of(), 0));
            }
        }
        return new ServiceStatePayload(vendor.getId(), vendor.vendor(), name, resale, sellable, notice == null ? "" : notice, ok,
          RecentSales.shown(player, vendor.vendor()), plan(player).total());
    }

    @Override
    public Services.Result act(final ServerPlayer player, final ShopkeeperEntity vendor, final ServiceActionPayload action)
    {
        return switch (action.action())
        {
            case ServiceActionPayload.BUY_LOT -> buy(player, action.index(), action.quote());
            case ServiceActionPayload.SELL_SLOT -> sell(player, vendor, action.index(), action.quote());
            case ServiceActionPayload.SELL_ALL -> sellAll(player, vendor, action.quote());
            case ServiceActionPayload.BUY_BACK -> buyBack(player, vendor, action.index(), action.quote());
            default -> new Services.Result(null, true);
        };
    }

    private static Services.Result buy(final ServerPlayer player, final int lotId, final long quote)
    {
        final ResaleStock stock = ResaleStock.get(player.server);
        final ResaleStock.Lot lot = stock.find(lotId);
        if (lot == null)
        {
            return new Services.Result("Quelqu'un vient de l'emporter.", false);
        }
        final long price = Appraisal.resale(lot.item());
        if (price != quote)
        {
            return new Services.Result("Le prix vient de changer.", false);
        }
        if (CitePayment.pay(player, price) == null)
        {
            return new Services.Result(CitePurse.of(player).refusal(price), false);
        }
        final ItemStack bought = stock.takeOne(lotId);
        // The spread between what the Empire paid and what it asks feeds the imperial Treasury
        final long margin = Math.max(0, price - Appraisal.unit(bought));
        Empire.get(player.server).addTreasury(margin);
        HdvLedger.get(player.server).sold(price, margin);
        final String what = bought.getHoverName().getString();
        final ItemStack rest = bought.copy();
        player.getInventory().add(rest);
        if (!rest.isEmpty())
        {
            player.drop(rest, false);
            return new Services.Result("Inventaire plein : " + what + " posé à tes pieds.", true);
        }
        return new Services.Result("Acheté : " + what + ".", true);
    }

    private static Services.Result sell(final ServerPlayer player, final ShopkeeperEntity vendor, final int slot, final long quote)
    {
        final Inventory inventory = player.getInventory();
        if (slot < 0 || slot >= inventory.items.size())
        {
            return new Services.Result("Cet objet n'est plus là.", false);
        }
        final ItemStack stack = inventory.items.get(slot);
        final String refusal = Appraisal.refusal(stack);
        if (refusal != null)
        {
            return new Services.Result(refusal, false);
        }
        final long price = Appraisal.total(stack);
        if (price != quote)
        {
            return new Services.Result("Le prix vient de changer.", false);
        }
        final ItemStack sold = shelve(player, vendor, slot, price);
        HdvLedger.get(player.server).bought(sold.getCount(), price);
        Wallet.give(new PlayerMainInvWrapper(inventory), price, coins -> player.drop(coins, false));
        return new Services.Result("Vendu : " + sold.getCount() + " × " + sold.getHoverName().getString() + " pour " + Wallet.format(price) + " Couronnes.", true);
    }

    /** Moves a slot's stack onto the shelves and remembers the sale with its lot; returns what was sold. */
    private static ItemStack shelve(final ServerPlayer player, final ShopkeeperEntity vendor, final int slot, final long price)
    {
        final Inventory inventory = player.getInventory();
        final ItemStack sold = inventory.items.get(slot).copy();
        inventory.items.set(slot, ItemStack.EMPTY);
        final int lot = ResaleStock.get(player.server).add(sold);
        RecentSales.record(player, vendor.vendor(), sold, sold.getCount(), price, lot);
        return sold;
    }

    private static Services.Result sellAll(final ServerPlayer player, final ShopkeeperEntity vendor, final long quote)
    {
        final Plan plan = plan(player);
        if (plan.slots().isEmpty())
        {
            return new Services.Result("Rien dans ton sac que l'Empire rachète en bloc : vends pièce par pièce.", false);
        }
        if (plan.total() != quote)
        {
            return new Services.Result("Le prix vient de changer.", false);
        }
        long units = 0;
        for (final int slot : plan.slots())
        {
            units += shelve(player, vendor, slot, Appraisal.total(player.getInventory().items.get(slot))).getCount();
        }
        HdvLedger.get(player.server).bought(units, plan.total());
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), plan.total(), coins -> player.drop(coins, false));
        final String tail = plan.capped() ? " Les étagères ne prennent pas plus de " + SELL_ALL_NEW_LOTS + " objets nouveaux d'un coup : le reste est resté dans ton sac." : "";
        return new Services.Result("Tout vendu : " + plan.slots().size() + " piles pour +" + Wallet.format(plan.total()) + " Couronnes." + tail, true);
    }

    /**
     * Buys back a recent sale for exactly what it paid: its units come off the lot they went into first, so nothing exists
     * twice; when that lot no longer holds them (bought by another player, cleared out), nothing is charged.
     */
    private static Services.Result buyBack(final ServerPlayer player, final ShopkeeperEntity vendor, final int id, final long quote)
    {
        final RecentSales.Sale sale = RecentSales.find(player, vendor.vendor(), id);
        if (sale == null)
        {
            return new Services.Result("Cette vente n'est plus rachetable.", false);
        }
        if (sale.price() != quote)
        {
            return new Services.Result("Le prix vient de changer.", false);
        }
        final CitePurse purse = CitePurse.of(player);
        if (!purse.canPay(sale.price()))
        {
            return new Services.Result(purse.refusal(sale.price()), false);
        }
        final ResaleStock stock = ResaleStock.get(player.server);
        if (!stock.take(sale.lot(), sale.item(), sale.units()))
        {
            RecentSales.forget(player, vendor.vendor(), id);
            return new Services.Result("Cette pile a déjà été revendue par l'Empire.", false);
        }
        if (CitePayment.pay(player, sale.price()) == null)
        {
            stock.add(sale.item().copyWithCount(sale.units()));
            return new Services.Result(purse.refusal(sale.price()), false);
        }
        RecentSales.forget(player, vendor.vendor(), id);
        ShopService.give(player, sale.stacks());
        return new Services.Result("Racheté : " + sale.units() + " × " + sale.item().getHoverName().getString() + ".", true);
    }
}
