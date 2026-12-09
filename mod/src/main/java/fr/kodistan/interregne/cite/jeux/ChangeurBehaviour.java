package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.economy.CoinItem;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The croupier of the casino is its changer: the tables of Kirri's Casino take single Couronnes, so he sells them against any
 * other coin, at par, and buys them back the same way. His window is the usual shop window, with his offers priced as what they
 * are worth; no Couronne is made or lost.
 * <p>
 * Buying more single Couronnes must not melt the ones the player already holds ready for the tables (the Wallet's change would
 * pack them into bigger coins): the price is taken from the bigger coins first, and from the single ones only for what is missing.
 */
public final class ChangeurBehaviour implements ShopBehaviour
{
    public static final String VENDOR = "croupier";

    @Override
    public boolean pay(final ServerPlayer player, final IItemHandler purse, final long price)
    {
        long big = 0;
        for (int slot = 0; slot < purse.getSlots(); slot++)
        {
            big += bigValue(purse.getStackInSlot(slot));
        }
        if (big < price)
        {
            return ShopBehaviour.super.pay(player, purse, price);
        }
        for (int slot = 0; slot < purse.getSlots(); slot++)
        {
            final ItemStack stack = purse.getStackInSlot(slot);
            if (bigValue(stack) > 0)
            {
                purse.extractItem(slot, stack.getCount(), false);
            }
        }
        Wallet.give(purse, big - price, change -> player.drop(change, false));
        return true;
    }

    private static long bigValue(final ItemStack stack)
    {
        return stack.getItem() instanceof CoinItem coin && coin.value() > 1 ? coin.value() * stack.getCount() : 0;
    }
}
