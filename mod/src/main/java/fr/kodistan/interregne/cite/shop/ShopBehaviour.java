package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * What makes a vendor more than a catalogue: the portal keeper who sends you to a dungeon, the croupier who deals,
 * a price that depends on the player… Register one per vendor id from its work site
 * ({@code ShopBehaviour.register("croupier", new Croupier())}); a vendor without one just sells its catalogue.
 * Every method runs on the server, after the distance check, and the payment still goes through
 * {@link ShopService} and the Wallet.
 */
public interface ShopBehaviour
{
    ShopBehaviour NONE = new ShopBehaviour()
    {
    };

    /**
     * Right-click on the vendor: true when the behaviour handled it itself, and the shop window does not open.
     */
    default boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        return false;
    }

    /**
     * The price this player pays for an offer (the catalogue's by default).
     */
    default long price(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
    {
        return offer.price();
    }

    /**
     * Takes the price from the purse, the change given back; false, the purse untouched, when it cannot pay. A vendor that
     * must not touch some of the player's coins (the changer's single Couronnes) takes them his own way.
     */
    default boolean pay(final ServerPlayer player, final IItemHandler purse, final long price)
    {
        return Wallet.pay(purse, price, change -> player.drop(change, false));
    }

    /**
     * Why this player may not buy this offer now, or null.
     */
    @Nullable
    default String refuse(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
    {
        return null;
    }

    /**
     * What the player gets once paid: the catalogue's item by default. Return EMPTY when the behaviour delivered
     * something else itself (a teleport, a service).
     */
    default ItemStack deliver(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
    {
        return offer.item().copy();
    }

    Map<String, ShopBehaviour> BY_VENDOR = new HashMap<>();

    static void register(final String vendor, final ShopBehaviour behaviour)
    {
        BY_VENDOR.put(vendor, behaviour);
    }

    static ShopBehaviour of(final String vendor)
    {
        return BY_VENDOR.getOrDefault(vendor, NONE);
    }
}
