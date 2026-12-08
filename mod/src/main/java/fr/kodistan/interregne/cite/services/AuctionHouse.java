package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.cite.services.ServiceStatePayload.Row;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.Wallet;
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
 * whoever is at the counter.
 */
final class AuctionHouse implements Services.Service
{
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
        return new ServiceStatePayload(vendor.getId(), vendor.vendor(), name, resale, sellable, notice == null ? "" : notice, ok);
    }

    @Override
    public Services.Result act(final ServerPlayer player, final ShopkeeperEntity vendor, final ServiceActionPayload action)
    {
        return switch (action.action())
        {
            case ServiceActionPayload.BUY_LOT -> buy(player, action.index(), action.quote());
            case ServiceActionPayload.SELL_SLOT -> sell(player, action.index(), action.quote());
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
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(player.getInventory());
        final long have = Wallet.value(purse);
        if (!Wallet.pay(purse, price, change -> player.drop(change, false)))
        {
            return new Services.Result("Il vous manque " + Wallet.format(price - have) + " Couronnes.", false);
        }
        final ItemStack bought = stock.takeOne(lotId);
        final String what = bought.getHoverName().getString();
        final ItemStack rest = bought.copy();
        player.getInventory().add(rest);
        if (!rest.isEmpty())
        {
            player.drop(rest, false);
            return new Services.Result("Inventaire plein : " + what + " posé à vos pieds.", true);
        }
        return new Services.Result("Acheté : " + what + ".", true);
    }

    private static Services.Result sell(final ServerPlayer player, final int slot, final long quote)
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
        final ItemStack sold = stack.copy();
        inventory.items.set(slot, ItemStack.EMPTY);
        ResaleStock.get(player.server).add(sold);
        Wallet.give(new PlayerMainInvWrapper(inventory), price, coins -> player.drop(coins, false));
        return new Services.Result("Vendu : " + sold.getCount() + " × " + sold.getHoverName().getString() + " pour " + Wallet.format(price) + " Couronnes.", true);
    }
}
