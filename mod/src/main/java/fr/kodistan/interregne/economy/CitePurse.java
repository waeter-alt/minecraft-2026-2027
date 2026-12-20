package fr.kodistan.interregne.economy;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

/**
 * What a player can spend in the imperial city: the gold carried, then the Imperial Bank for what is missing, whose
 * withdrawal fee falls on the bank's part only. The regional treasury is never counted. The server pays with it
 * ({@link CitePayment}) and the windows show it, so both always agree on what can be bought.
 */
public record CitePurse(long carried, long bank)
{
    public static CitePurse of(final ServerPlayer player)
    {
        return new CitePurse(Wallet.value(new PlayerMainInvWrapper(player.getInventory())), ImperialBank.get(player.server).balance(player.getUUID()));
    }

    /** Carried gold and account together, fees apart. */
    public long total()
    {
        return carried + bank;
    }

    /** The part of this price the bank pays: what the carried gold does not cover, at most the account. */
    public long fromBank(final long price)
    {
        return Math.min(bank, Math.max(0, price - carried));
    }

    public long fee(final long price)
    {
        return ImperialBank.feeFor(fromBank(price));
    }

    /** What leaves the player's reserves for this price, fee included. */
    public long due(final long price)
    {
        return price + fee(price);
    }

    public boolean canPay(final long price)
    {
        return total() >= due(price);
    }

    /** How much more carried gold would make this price payable; 0 when it already is. */
    public long missing(final long price)
    {
        return Math.max(0, due(price) - total());
    }

    /** What is left after this purchase; only meaningful when it can be paid. */
    public long left(final long price)
    {
        return total() - due(price);
    }

    /** The price to show against {@link #total()}: with the fee when the fee alone is what cannot be paid. */
    public long shown(final long price)
    {
        return !canPay(price) && total() >= price ? due(price) : price;
    }

    /** The most units at this price, up to {@code max}, that can be paid at once. */
    public int affordable(final long unit, final int max)
    {
        int count = max;
        while (count > 0 && !canPay(unit * count))
        {
            count--;
        }
        return count;
    }

    /** « Il te manque 608 Couronnes, frais de banque compris. » */
    public String refusal(final long price)
    {
        final long missing = missing(price);
        return "Il te manque " + Wallet.format(missing) + (missing > 1 ? " Couronnes" : " Couronne") + (fee(price) > 0 ? ", frais de banque compris." : ".");
    }
}
