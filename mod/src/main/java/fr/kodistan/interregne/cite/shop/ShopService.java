package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.Net;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The server side of a vendor's shop: what the window shows, buying or selling a line some lots at a time, selling
 * everything the vendor buys, buying back a recent sale. Nothing the client says is trusted: the vendor must be there and
 * within reach, the line in its catalogue, the money in the player's purse (paid through the Wallet, change given back,
 * all lots at once or none), the stock left, the quoted price still the one asked.
 */
public final class ShopService
{
    /** Reach to a vendor, squared: a little more than arm's length, so a counter can stand between. */
    public static final double REACH_SQ = 6.0 * 6.0;

    private ShopService()
    {
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(ShopActionPayload.TYPE, ShopActionPayload.STREAM_CODEC, ShopService::onAction);
        Net.toClient(r, ShopStatePayload.TYPE, ShopStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.ShopScreen.receive(p));
    }

    public static void onAction(final ShopActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final Entity entity = player.serverLevel().getEntity(payload.entity());
        if (!(entity instanceof ShopkeeperEntity vendor) || !vendor.isAlive() || player.distanceToSqr(vendor) > REACH_SQ)
        {
            return;
        }
        // A double click: the first click's answer is on its way, the second is dropped without a word (CIT-03)
        if (DoubleAchat.repete(player, "boutique " + vendor.getId() + " " + payload.action() + " " + payload.index() + " " + payload.count() + " " + payload.quote()))
        {
            return;
        }
        final Result result = switch (payload.action())
        {
            case ShopActionPayload.BUY -> buy(player, vendor, payload.index(), payload.count());
            case ShopActionPayload.SELL -> sell(player, vendor, payload.index(), payload.count());
            case ShopActionPayload.SELL_ALL -> sellAll(player, vendor);
            case ShopActionPayload.BUY_BACK -> buyBack(player, vendor, payload.index(), payload.quote());
            default -> new Result(null, true);
        };
        // A sale that carried the buyer away (a horse, ridden out to the street) closes the shop window behind them
        if (player.distanceToSqr(vendor) > REACH_SQ)
        {
            player.closeContainer();
            if (result.notice() != null)
            {
                player.displayClientMessage(Component.literal(result.notice()), true);
            }
            return;
        }
        open(player, vendor, result.notice(), result.ok());
    }

    public record Result(@Nullable String notice, boolean ok)
    {
    }

    public static void open(final ServerPlayer player, final ShopkeeperEntity vendor, @Nullable final String notice, final boolean ok)
    {
        final ShopCatalog catalog = ShopCatalogs.get(vendor.vendor());
        final List<ShopStatePayload.Row> offers = new ArrayList<>();
        final List<ShopStatePayload.Row> buyback = new ArrayList<>();
        String name = vendor.getName().getString();
        long sellAll = 0;
        if (catalog != null)
        {
            name = catalog.displayName();
            final ShopBehaviour behaviour = ShopBehaviour.of(vendor.vendor());
            final ShopStock stock = ShopStock.get(player.server);
            final long now = player.serverLevel().getGameTime();
            for (final ShopCatalog.Offer offer : catalog.offers())
            {
                offers.add(new ShopStatePayload.Row(offer.index(), offer.item(), behaviour.price(player, vendor, offer), stock.left(vendor.vendor(), offer, now), offer.category(),
                  behaviour.service(offer), behaviour.detail(player, vendor, offer), offer.restockMinutes(), maxCount(behaviour, player, vendor, offer)));
            }
            for (final ShopCatalog.Offer offer : catalog.buyback())
            {
                buyback.add(new ShopStatePayload.Row(offer.index(), offer.item(), offer.price(), -1, offer.category(), false, "", 0, 64));
            }
            sellAll = sellAllTotal(player, catalog);
        }
        final String shown = notice != null ? notice : catalog == null ? "Ce marchand n'a encore rien à vendre." : "";
        PacketDistributor.sendToPlayer(player, new ShopStatePayload(vendor.getId(), name, offers, buyback, shown, ok && catalog != null, vendor.vendor(),
          RecentSales.shown(player, vendor.vendor()), sellAll));
    }

    private static int maxCount(final ShopBehaviour behaviour, final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
    {
        return Math.max(1, Math.min(MAX_LOTS, behaviour.maxCount(player, vendor, offer)));
    }

    /** The most lots of one line a single click may buy or sell. */
    public static final int MAX_LOTS = 64;

    /**
     * One purchase of offer {@code index}, the distance already checked.
     */
    public static Result buy(final ServerPlayer player, final ShopkeeperEntity vendor, final int index)
    {
        return buy(player, vendor, index, 1);
    }

    /**
     * {@code count} lots of offer {@code index}, the distance already checked: capped by what the vendor allows at once and
     * by the stock left, paid in one go (all or nothing), the vendor's refusal asked again before every lot past the first
     * (the lots it then refuses are paid back).
     */
    public static Result buy(final ServerPlayer player, final ShopkeeperEntity vendor, final int index, final int wanted)
    {
        final ShopCatalog catalog = ShopCatalogs.get(vendor.vendor());
        final ShopCatalog.Offer offer = catalog == null ? null : catalog.offer(index);
        if (offer == null)
        {
            return new Result("Cette offre n'existe plus.", false);
        }
        final ShopBehaviour behaviour = ShopBehaviour.of(vendor.vendor());
        final String refusal = behaviour.refuse(player, vendor, offer);
        if (refusal != null)
        {
            return new Result(refusal, false);
        }
        final ShopStock stock = ShopStock.get(player.server);
        final long now = player.serverLevel().getGameTime();
        final int left = stock.left(vendor.vendor(), offer, now);
        if (left == 0)
        {
            return new Result("Épuisé : revenez plus tard.", false);
        }
        int count = Math.max(1, Math.min(wanted, maxCount(behaviour, player, vendor, offer)));
        if (left > 0)
        {
            count = Math.min(count, left);
        }
        final long unit = behaviour.price(player, vendor, offer);
        final long price = unit * count;
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(player.getInventory());
        final long have = Wallet.value(purse);
        if (!behaviour.pay(player, purse, price))
        {
            return new Result("Il vous manque " + Wallet.format(price - have) + " Couronnes.", false);
        }
        boolean dropped = false;
        String stopped = null;
        int done = 0;
        for (; done < count; done++)
        {
            if (done > 0)
            {
                stopped = behaviour.refuse(player, vendor, offer);
                if (stopped != null)
                {
                    break;
                }
            }
            stock.take(vendor.vendor(), offer, now);
            final ItemStack bought = behaviour.deliver(player, vendor, offer);
            if (!bought.isEmpty())
            {
                final ItemStack rest = bought.copy();
                player.getInventory().add(rest);
                if (!rest.isEmpty())
                {
                    player.drop(rest, false);
                    dropped = true;
                }
            }
        }
        if (done < count)
        {
            Wallet.give(purse, unit * (count - done), coins -> player.drop(coins, false));
        }
        final String what = (offer.item().getCount() * done) + " × " + ShopCatalog.label(offer.item());
        final String tail = stopped != null ? " " + stopped : "";
        if (dropped)
        {
            return new Result("Inventaire plein : " + what + " posé à vos pieds." + tail, true);
        }
        return new Result("Acheté : " + what + "." + tail, true);
    }

    /**
     * One sale of buy-back line {@code index}: the exact item (same components) in the quantity asked.
     */
    public static Result sell(final ServerPlayer player, final ShopkeeperEntity vendor, final int index)
    {
        return sell(player, vendor, index, 1);
    }

    /**
     * {@code count} sales of buy-back line {@code index} at once: the player must have them all, or nothing is sold.
     */
    public static Result sell(final ServerPlayer player, final ShopkeeperEntity vendor, final int index, final int count)
    {
        final ShopCatalog catalog = ShopCatalogs.get(vendor.vendor());
        final ShopCatalog.Offer line = catalog == null ? null : catalog.buyback(index);
        if (line == null)
        {
            return new Result("Ce marchand ne rachète plus cela.", false);
        }
        final int lots = Math.max(1, Math.min(count, MAX_LOTS));
        final int wanted = line.item().getCount() * lots;
        final int have = have(player, line.item());
        if (have < wanted)
        {
            return new Result("Il vous en faut " + wanted + " (vous en avez " + have + ").", false);
        }
        final long paid = sellUnits(player, vendor, line, wanted, lots);
        return new Result("Vendu : " + wanted + " × " + line.item().getHoverName().getString() + " pour " + Wallet.format(paid) + " Couronnes.", true);
    }

    /**
     * Sells, on every buy-back line, as many whole lots as the player has: one notice for the lot.
     */
    public static Result sellAll(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        final ShopCatalog catalog = ShopCatalogs.get(vendor.vendor());
        if (catalog == null)
        {
            return new Result("Ce marchand ne rachète rien.", false);
        }
        final List<ShopCatalog.Offer> lines = catalog.buyback();
        final int[] lots = sellAllLots(lines.stream().map(ShopCatalog.Offer::item).toList(), lines.stream().mapToLong(ShopCatalog.Offer::price).toArray(),
          item -> have(player, item));
        long total = 0;
        for (int i = 0; i < lines.size(); i++)
        {
            if (lots[i] > 0)
            {
                total += sellUnits(player, vendor, lines.get(i), lots[i] * lines.get(i).item().getCount(), lots[i]);
            }
        }
        if (total == 0)
        {
            return new Result("Vous n'avez rien que ce marchand rachète.", false);
        }
        return new Result("Tout vendu : +" + Wallet.format(total) + " Couronnes.", true);
    }

    /** What « Tout vendre » would pay this player now, exactly what {@link #sellAll} pays. */
    public static long sellAllTotal(final ServerPlayer player, final ShopCatalog catalog)
    {
        final List<ShopCatalog.Offer> lines = catalog.buyback();
        final long[] prices = lines.stream().mapToLong(ShopCatalog.Offer::price).toArray();
        final int[] lots = sellAllLots(lines.stream().map(ShopCatalog.Offer::item).toList(), prices, item -> have(player, item));
        long total = 0;
        for (int i = 0; i < lots.length; i++)
        {
            total += prices[i] * lots[i];
        }
        return total;
    }

    /**
     * Lots « Tout vendre » sells on each buy-back line ({@code items} and {@code prices} in catalogue order). When two lines
     * buy the same item, its stack goes to the line paying most per unit (the first on a tie) and the other lines get none:
     * otherwise the stack would be counted once per line in the total while only selling once.
     */
    public static int[] sellAllLots(final List<ItemStack> items, final long[] prices, final ToIntFunction<ItemStack> have)
    {
        final int[] lots = new int[items.size()];
        for (int i = 0; i < items.size(); i++)
        {
            final ItemStack item = items.get(i);
            boolean best = true;
            for (int j = 0; j < items.size() && best; j++)
            {
                final ItemStack other = items.get(j);
                if (j != i && ItemStack.isSameItemSameComponents(other, item))
                {
                    // price per unit compared without division: prices[j] / other.count against prices[i] / item.count
                    final long theirs = prices[j] * item.getCount();
                    final long mine = prices[i] * other.getCount();
                    best = !(theirs > mine || theirs == mine && j < i);
                }
            }
            lots[i] = best ? have.applyAsInt(item) / Math.max(1, item.getCount()) : 0;
        }
        return lots;
    }

    /**
     * Buys back recent sale {@code id} for exactly what the player received: refused when the sale is gone (expired, or
     * pushed out by newer ones) or when {@code quote} is not its price.
     */
    public static Result buyBack(final ServerPlayer player, final ShopkeeperEntity vendor, final int id, final long quote)
    {
        final RecentSales.Sale sale = RecentSales.find(player, vendor.vendor(), id);
        // A sale with a lot went onto the auction house shelves: only AuctionHouse may buy it back, since it takes the units
        // off the lot first. Handing them over here would leave them on sale too.
        if (sale == null || sale.lot() != -1)
        {
            return new Result("Cette vente n'est plus rachetable.", false);
        }
        if (sale.price() != quote)
        {
            return new Result("Le prix vient de changer.", false);
        }
        final ShopBehaviour behaviour = ShopBehaviour.of(vendor.vendor());
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(player.getInventory());
        final long have = Wallet.value(purse);
        if (!behaviour.pay(player, purse, sale.price()))
        {
            return new Result("Il vous manque " + Wallet.format(sale.price() - have) + " Couronnes.", false);
        }
        RecentSales.forget(player, vendor.vendor(), id);
        give(player, sale.stacks());
        return new Result("Racheté : " + sale.units() + " × " + sale.item().getHoverName().getString() + ".", true);
    }

    /** Hands stacks over, what does not fit dropped at the player's feet. */
    public static void give(final ServerPlayer player, final List<ItemStack> stacks)
    {
        for (final ItemStack stack : stacks)
        {
            final ItemStack rest = stack.copy();
            player.getInventory().add(rest);
            if (!rest.isEmpty())
            {
                player.drop(rest, false);
            }
        }
    }

    /** How many of this exact item (same components) the player carries in the bag and the hotbar. */
    private static int have(final ServerPlayer player, final ItemStack item)
    {
        int have = 0;
        for (final ItemStack stack : player.getInventory().items)
        {
            if (ItemStack.isSameItemSameComponents(stack, item))
            {
                have += stack.getCount();
            }
        }
        return have;
    }

    /** Takes {@code units} of the line's item, pays {@code lots} times its price, remembers the sale; returns the price. */
    private static long sellUnits(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer line, final int units, final int lots)
    {
        final List<ItemStack> items = player.getInventory().items;
        int left = units;
        for (int slot = 0; slot < items.size() && left > 0; slot++)
        {
            final ItemStack stack = items.get(slot);
            if (ItemStack.isSameItemSameComponents(stack, line.item()))
            {
                final int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        final long price = line.price() * lots;
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), price, coins -> player.drop(coins, false));
        RecentSales.record(player, vendor.vendor(), line.item(), units, price, -1);
        return price;
    }
}
