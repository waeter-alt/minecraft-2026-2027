package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * The casino's server side: a spin of the slot machine or of the roulette, paid through the Wallet. Nothing the client says
 * is trusted: the croupier must be there and within reach, the stake one of {@link #STAKES}, the roulette bet a real
 * one, the purse able to pay. The stake is taken first, the winnings given after: no Couronne is made or lost beyond
 * them, and the jackpot item is given once, in the spin that won it. The result is drawn here and paid at once: the
 * window only plays it back.
 */
public final class CasinoService
{
    public static final String VENDOR = "croupier";

    public static final int SLOTS    = 1;
    public static final int ROULETTE = 2;

    /** The stakes of the window's chips, in Couronnes. */
    public static final long[] STAKES = {5, 25, 100, 500};

    /** Ticks a player waits between two spins: long enough for the window to play the last one back. */
    public static final int COOLDOWN = 30;

    private static final Map<UUID, Long> LAST_SPIN = new HashMap<>();

    private CasinoService()
    {
    }

    /**
     * One spin, as the server settles it.
     *
     * @param reels   the three reels (slot machine), empty for the roulette;
     * @param number  the pocket (roulette), -1 for the slot machine;
     * @param jackpot the item that fell, EMPTY if none.
     */
    public record Outcome(boolean ok, String notice, int game, int[] reels, int number, long stake, long payout, ItemStack jackpot)
    {
        static Outcome refused(final String notice)
        {
            return new Outcome(false, notice, 0, new int[0], -1, 0, 0, ItemStack.EMPTY);
        }
    }

    public static void onAction(final CasinoActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final Entity entity = player.serverLevel().getEntity(payload.entity());
        if (!(entity instanceof ShopkeeperEntity vendor) || !vendor.isAlive() || !VENDOR.equals(vendor.vendor()) || player.distanceToSqr(vendor) > ShopService.REACH_SQ)
        {
            return;
        }
        final long now = player.serverLevel().getGameTime();
        final Long last = LAST_SPIN.get(player.getUUID());
        if (last != null && now - last < COOLDOWN && now >= last)
        {
            return;
        }
        final Outcome outcome = play(player, vendor, payload.game(), payload.stake(), payload.bet(), payload.pick(), new java.util.Random(player.getRandom().nextLong()));
        if (outcome.ok())
        {
            LAST_SPIN.put(player.getUUID(), now);
        }
        send(player, vendor, outcome, List.of());
    }

    /**
     * Right-click on the croupier: the window, with the prizes of the jackpot.
     */
    public static void open(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        send(player, vendor, new Outcome(true, "", 0, new int[0], -1, 0, 0, ItemStack.EMPTY), GrosLots.showcase());
    }

    private static void send(final ServerPlayer player, final ShopkeeperEntity vendor, final Outcome o, final List<ItemStack> prizes)
    {
        PacketDistributor.sendToPlayer(player, new CasinoStatePayload(vendor.getId(), vendor.getName().getString(), o.game(), o.reels(), o.number(), o.stake(), o.payout(),
          o.notice(), o.ok(), o.jackpot(), prizes));
    }

    /**
     * One spin, the distance already checked. {@code pick} is the number of a single-number roulette bet.
     */
    public static Outcome play(final ServerPlayer player, final ShopkeeperEntity vendor, final int game, final int stakeIndex, final int bet, final int pick,
      final RandomGenerator random)
    {
        if (stakeIndex < 0 || stakeIndex >= STAKES.length || (game != SLOTS && game != ROULETTE))
        {
            return Outcome.refused("Mise inconnue.");
        }
        final Roulette.Bet roulette = game == ROULETTE ? Roulette.Bet.of(bet) : null;
        if (game == ROULETTE && (roulette == null || (roulette == Roulette.Bet.PLEIN && (pick < 0 || pick >= Roulette.POCKETS))))
        {
            return Outcome.refused("Pari inconnu.");
        }
        final long stake = STAKES[stakeIndex];
        final PlayerMainInvWrapper purse = new PlayerMainInvWrapper(player.getInventory());
        final long have = Wallet.value(purse);
        if (!Wallet.pay(purse, stake, change -> player.drop(change, false)))
        {
            return Outcome.refused("Il vous manque " + Wallet.format(stake - have) + " Couronnes.");
        }

        long payout;
        int[] reels = new int[0];
        int number = -1;
        ItemStack jackpot = ItemStack.EMPTY;
        if (game == SLOTS)
        {
            final Slots.Spin spin = Slots.spin(random);
            reels = spin.ordinals();
            payout = stake * spin.multiplier();
            if (spin.jackpot())
            {
                jackpot = GrosLots.pick(random);
            }
        }
        else
        {
            number = Roulette.spin(random);
            payout = Roulette.payout(roulette, pick, number, stake);
        }
        if (payout > 0)
        {
            Wallet.give(purse, payout, coins -> player.drop(coins, false));
        }
        String notice;
        if (!jackpot.isEmpty())
        {
            final ItemStack rest = jackpot.copy();
            player.getInventory().add(rest);
            if (!rest.isEmpty())
            {
                player.drop(rest, false);
            }
            notice = "GROS LOT ! " + jackpot.getHoverName().getString() + " et " + Wallet.couronnes(payout, null) + ".";
        }
        else if (payout > stake)
        {
            notice = "Gagné : +" + Wallet.couronnes(payout - stake, null) + ".";
        }
        else if (payout == stake)
        {
            notice = "Mise rendue.";
        }
        else if (payout > 0)
        {
            notice = "Presque : " + Wallet.couronnes(payout, null) + " rendues.";
        }
        else
        {
            notice = "Perdu : -" + Wallet.couronnes(stake, null) + ".";
        }
        return new Outcome(true, notice, game, reels, number, stake, payout, jackpot);
    }
}
