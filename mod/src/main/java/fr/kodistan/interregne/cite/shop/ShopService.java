package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.Net;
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

/**
 * The server side of a vendor's shop: what the window shows, and buying or selling one line at a time. Nothing the
 * client says is trusted: the vendor must be there and within reach, the line in its catalogue, the money in the
 * player's purse (paid through the Wallet, change given back), the stock left.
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
        final Result result = switch (payload.action())
        {
            case ShopActionPayload.BUY -> buy(player, vendor, payload.index());
            case ShopActionPayload.SELL -> sell(player, vendor, payload.index());
            default -> new Result(null, true);
        };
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
        if (catalog != null)
        {
            name = catalog.displayName();
            final ShopBehaviour behaviour = ShopBehaviour.of(vendor.vendor());
            final ShopStock stock = ShopStock.get(player.server);
            final long now = player.serverLevel().getGameTime();
            for (final ShopCatalog.Offer offer : catalog.offers())
            {
                offers.add(new ShopStatePayload.Row(offer.index(), offer.item(), behaviour.price(player, vendor, offer), stock.left(vendor.vendor(), offer, now), offer.category()));
            }
            for (final ShopCatalog.Offer offer : catalog.buyback())
            {
                buyback.add(new ShopStatePayload.Row(offer.index(), offer.item(), offer.price(), -1));
            }
        }
        final String shown = notice != null ? notice : catalog == null ? "Ce marchand n'a encore rien à vendre." : "";
        PacketDistributor.sendToPlayer(player, new ShopStatePayload(vendor.getId(), name, offers, buyback, shown, ok && catalog != null));
    }

    /**
     * One purchase of offer {@code index}, the distance already checked.
     */
    public static Result buy(final ServerPlayer player, final ShopkeeperEntity vendor, final int index)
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
        if (stock.left(vendor.vendor(), offer, now) == 0)
        {
            return new Result("Épuisé : revenez plus tard.", false);
        }
        final long price = behaviour.price(player, vendor, offer);
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(player.getInventory());
        final long have = Wallet.value(purse);
        if (!Wallet.pay(purse, price, change -> player.drop(change, false)))
        {
            return new Result("Il vous manque " + Wallet.format(price - have) + " Couronnes.", false);
        }
        stock.take(vendor.vendor(), offer, now);
        final ItemStack bought = behaviour.deliver(player, vendor, offer);
        final String what = offer.item().getCount() + " × " + offer.item().getHoverName().getString();
        if (bought.isEmpty())
        {
            return new Result("Acheté : " + what + ".", true);
        }
        final ItemStack rest = bought.copy();
        player.getInventory().add(rest);
        if (!rest.isEmpty())
        {
            player.drop(rest, false);
            return new Result("Inventaire plein : " + what + " posé à vos pieds.", true);
        }
        return new Result("Acheté : " + what + ".", true);
    }

    /**
     * One sale of buy-back line {@code index}: the exact item (same components) in the quantity asked.
     */
    public static Result sell(final ServerPlayer player, final ShopkeeperEntity vendor, final int index)
    {
        final ShopCatalog catalog = ShopCatalogs.get(vendor.vendor());
        final ShopCatalog.Offer line = catalog == null ? null : catalog.buyback(index);
        if (line == null)
        {
            return new Result("Ce marchand ne rachète plus cela.", false);
        }
        final int wanted = line.item().getCount();
        final List<ItemStack> items = player.getInventory().items;
        int have = 0;
        for (final ItemStack stack : items)
        {
            if (ItemStack.isSameItemSameComponents(stack, line.item()))
            {
                have += stack.getCount();
            }
        }
        if (have < wanted)
        {
            return new Result("Il vous en faut " + wanted + " (vous en avez " + have + ").", false);
        }
        int left = wanted;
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
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), line.price(), coins -> player.drop(coins, false));
        return new Result("Vendu : " + wanted + " × " + line.item().getHoverName().getString() + " pour " + Wallet.format(line.price()) + " Couronnes.", true);
    }
}
