package fr.kodistan.interregne.region;

import fr.kodistan.interregne.economy.CitePayment;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.OpenMarketPayload;
import fr.kodistan.interregne.network.RegionActionPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Entrepôts de la Couronne: buy any crate dear, sell it cheap. Prices follow the Empire's stock of each crate
 * (see {@link ImperialMarket}).
 * <p>
 * Two blocks share it. {@code marche_imperial} is a dock: placing or using it makes it a destination of the caravans
 * ({@link MarketSites}). {@code comptoir_entrepots}, the counter inside the city's warehouses, is not: a colony near
 * the city would otherwise get an imperial road traced through the ramparts to it.
 */
public class MarketBlock extends Block
{
    private static final double REACH_SQ = 8 * 8;

    /**
     * Most crates traded in one click.
     */
    private static final int MAX_BATCH = Crates.STACK_SIZE;

    private final boolean dock;

    public MarketBlock(final Properties properties, final boolean dock)
    {
        super(properties);
        this.dock = dock;
    }

    /** Whether caravans may arrive here. */
    public boolean dock()
    {
        return dock;
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit)
    {
        if (player instanceof ServerPlayer serverPlayer)
        {
            if (dock)
            {
                // A market placed before the registry existed gets known the first time it is used
                MarketSites.get(serverPlayer.server).add(pos.immutable());
            }
            open(serverPlayer, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(final BlockState state, final Level level, final BlockPos pos, final BlockState oldState, final boolean movedByPiston)
    {
        if (dock && level instanceof net.minecraft.server.level.ServerLevel serverLevel && !state.is(oldState.getBlock()))
        {
            MarketSites.get(serverLevel.getServer()).add(pos.immutable());
        }
    }

    public static void onAction(final RegionActionPayload payload, final ServerPlayer player)
    {
        // Distance first: a position from the client read before it loads (and generates) a chunk anywhere (CIT-05)
        if (player.distanceToSqr(payload.block().getCenter()) > REACH_SQ
              || !(player.level().getBlockState(payload.block()).getBlock() instanceof MarketBlock)
              || payload.crate() < 0 || payload.crate() >= Crate.values().length)
        {
            return;
        }
        // A packet sent at the instant of a death is handled on the corpse: what it gives lands in an inventory the respawn
        // throws away (SAB-A01)
        if (!player.isAlive())
        {
            return;
        }
        // A double click: both packets leave before the window refreshes, each a valid action; the second is dropped (SAB-A02)
        if (fr.kodistan.interregne.cite.shop.DoubleAchat.repete(player, "marche " + payload.block() + " " + payload.action() + " " + payload.crate() + " " + payload.amount()))
        {
            return;
        }
        final Crate crate = Crate.values()[payload.crate()];
        final int amount = Math.clamp(payload.amount(), 1, MAX_BATCH);
        final ImperialMarket market = ImperialMarket.get(player.server);
        final IItemHandler inventory = new PlayerMainInvWrapper(player.getInventory());

        if (payload.action() == RegionActionPayload.MARKET_BUY)
        {
            buy(player, market, inventory, crate, amount, dockAt(player, payload.block()));
        }
        else if (payload.action() == RegionActionPayload.MARKET_SELL)
        {
            sell(player, market, inventory, crate, amount);
        }
        sendWindow(player, payload.block());
    }

    private static void buy(final ServerPlayer player, final ImperialMarket market, final IItemHandler inventory, final Crate crate, final int wanted,
      final boolean dock)
    {
        final int amount = Math.min(wanted, market.stock(crate));
        if (amount <= 0)
        {
            player.sendSystemMessage(Component.literal("L'Empire n'a plus de " + crate.pluralName() + " à vendre.").withStyle(ChatFormatting.RED));
            return;
        }
        final long price = market.buyTotal(crate, amount);
        String note = "";
        if (!dock)
        {
            final CitePayment payment = CitePayment.pay(player, price);
            if (payment == null)
            {
                player.sendSystemMessage(Component.literal(crate.count(amount) + " pour " + Wallet.couronnes(price, null) + " : " + CitePurse.of(player).refusal(price))
                                           .withStyle(ChatFormatting.RED));
                return;
            }
            note = payment.note();
        }
        // On a dock: treasury first, then purse, as for buildings and contracts: a new colony's money sits in its treasury
        final com.minecolonies.api.colony.IColony colony = com.minecolonies.api.colony.IColonyManager.getInstance().getIColonyByOwner(player.level(), player);
        if (dock && fr.kodistan.interregne.economy.TreasuryPayment.pay(player, colony, price) == null)
        {
            final long treasury = colony == null ? 0 : fr.kodistan.interregne.economy.RegionalTreasury.get(player.server).balance(colony);
            player.sendSystemMessage(Component.literal("Il te faut " + Wallet.couronnes(price, null) + " pour " + crate.count(amount) + " (tu en as "
                                                         + Wallet.format(Wallet.value(inventory) + treasury) + ", Trésor compris).").withStyle(ChatFormatting.RED));
            return;
        }
        market.setStock(crate, market.stock(crate) - amount);
        final ItemStack rest = ItemHandlerHelper.insertItemStacked(inventory, crate.stack(amount), false);
        if (!rest.isEmpty())
        {
            player.drop(rest, false);
        }
        player.sendSystemMessage(Component.literal("Acheté : " + crate.count(amount) + " pour " + Wallet.couronnes(price, null) + note + ".").withStyle(ChatFormatting.GOLD));
        player.playNotifySound(SoundEvents.VILLAGER_YES, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    private static void sell(final ServerPlayer player, final ImperialMarket market, final IItemHandler inventory, final Crate crate, final int wanted)
    {
        final int amount = Math.min(wanted, CrateStores.count(inventory, crate));
        if (amount <= 0)
        {
            player.sendSystemMessage(Component.literal("Tu n'as aucune " + crate.displayName().toLowerCase() + " sur toi.").withStyle(ChatFormatting.RED));
            return;
        }
        final long price = market.sellTotal(crate, amount);
        final int taken = CrateStores.extract(inventory, crate, amount);
        final long paid = taken == amount ? price : market.sellTotal(crate, taken);
        market.setStock(crate, market.stock(crate) + taken);
        Wallet.give(inventory, paid, stack -> player.drop(stack, false));
        player.sendSystemMessage(Component.literal("Vendu : " + crate.count(taken) + " pour " + Wallet.couronnes(paid, null) + ".").withStyle(ChatFormatting.GOLD));
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 0.8F);
    }

    /**
     * Opens the window of the market at {@code pos} for the player, as a click on it does (the warehouse clerk uses it).
     */
    public static void open(final ServerPlayer player, final BlockPos pos)
    {
        sendWindow(player, pos);
        player.level().playSound(null, pos, SoundEvents.VILLAGER_TRADE, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    private static void sendWindow(final ServerPlayer player, final BlockPos pos)
    {
        final ImperialMarket market = ImperialMarket.get(player.server);
        final IItemHandler inventory = new PlayerMainInvWrapper(player.getInventory());
        final int types = Crate.values().length;
        final int[] buy = new int[types];
        final int[] sell = new int[types];
        final int[] stock = new int[types];
        final int[] carried = new int[types];
        for (final Crate crate : Crate.values())
        {
            buy[crate.ordinal()] = market.buyPrice(crate);
            sell[crate.ordinal()] = market.sellPrice(crate);
            stock[crate.ordinal()] = market.stock(crate);
            carried[crate.ordinal()] = CrateStores.count(inventory, crate);
        }
        final boolean dock = dockAt(player, pos);
        PacketDistributor.sendToPlayer(player,
          new OpenMarketPayload(pos, buy, sell, stock, carried, dock ? Wallet.value(inventory) + treasuryOf(player) : 0, !dock));
    }

    /** Whether this market is a dock, paid from the regional treasury; the counter inside the city is paid by its own rule. */
    private static boolean dockAt(final ServerPlayer player, final BlockPos pos)
    {
        return player.level().getBlockState(pos).getBlock() instanceof MarketBlock block && block.dock;
    }

    /** What the player's colony treasury adds to a purchase on a dock: buying spends it first. */
    private static long treasuryOf(final ServerPlayer player)
    {
        final com.minecolonies.api.colony.IColony colony = com.minecolonies.api.colony.IColonyManager.getInstance().getIColonyByOwner(player.level(), player);
        return colony == null ? 0 : fr.kodistan.interregne.economy.RegionalTreasury.get(player.server).balance(colony);
    }
}
