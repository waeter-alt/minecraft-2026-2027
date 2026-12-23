package fr.kodistan.interregne.economy;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * A purchase in the imperial city, the only way to pay there: carried gold first, the Imperial Bank for the rest, its
 * withdrawal fee on top ({@link CitePurse}). Outside the city, {@link TreasuryPayment} pays from the regional treasury.
 * Remembers each part so it can be refunded exactly where it came from.
 */
public record CitePayment(long fromPurse, long fromBank, long fee)
{
    public static final CitePayment FREE = new CitePayment(0, 0, 0);

    /**
     * Pay this price, or nothing at all.
     *
     * @return the payment, or null, changing nothing, when purse and account, fee included, fall short.
     */
    @Nullable
    public static CitePayment pay(final ServerPlayer player, final long price)
    {
        if (price <= 0)
        {
            return FREE;
        }
        final CitePurse purse = CitePurse.of(player);
        if (!purse.canPay(price))
        {
            return null;
        }
        final CitePayment payment = new CitePayment(price - purse.fromBank(price), purse.fromBank(price), purse.fee(price));
        // The account first: it refuses without touching anything, and the carried gold was counted just above
        if (payment.fromBank > 0)
        {
            if (!ImperialBank.get(player.server).withdraw(player.getUUID(), payment.fromBank))
            {
                return null;
            }
            WalletSync.send(player);
        }
        Wallet.pay(inventory(player), payment.fromPurse, stack -> player.drop(stack, false));
        return payment;
    }

    /**
     * Gives back part of the price (a purchase cut short): the player ends as if only the rest had been bought, so the bank's
     * part comes back first, with its fee.
     */
    public void refund(final ServerPlayer player, final long amount)
    {
        final long kept = Math.max(0, fromPurse + fromBank - Math.max(0, amount));
        final long keptPurse = Math.min(fromPurse, kept);
        final long keptBank = kept - keptPurse;
        final long toBank = fromBank + fee - keptBank - (keptBank == fromBank ? fee : ImperialBank.feeFor(keptBank));
        if (toBank > 0)
        {
            ImperialBank.get(player.server).credit(player.getUUID(), toBank);
            WalletSync.send(player);
        }
        if (fromPurse > keptPurse)
        {
            Wallet.give(inventory(player), fromPurse - keptPurse, stack -> player.drop(stack, false));
        }
    }

    /** « (banque : 400, frais : 8) » after what was bought, or nothing when the carried gold paid it all. */
    public String note()
    {
        return fromBank == 0 ? "" : " (banque : " + Wallet.format(fromBank) + (fee > 0 ? ", frais : " + Wallet.format(fee) : "") + ")";
    }

    private static IItemHandler inventory(final ServerPlayer player)
    {
        return new PlayerMainInvWrapper(player.getInventory());
    }
}
