package fr.kodistan.interregne.warehouse;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Pickup;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.minecolonies.api.util.IItemHandlerCapProvider;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.core.colony.requestsystem.management.IStandardRequestManager;
import com.minecolonies.core.colony.requestsystem.resolvers.DeliverymenRequestResolver;
import com.minecolonies.core.tileentities.TileEntityWareHouse;
import fr.kodistan.interregne.economy.CoinItem;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.MagicTransferPayload;
import fr.kodistan.interregne.production.Huts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The warehouse's magic network: instead of a courier walking it over, a delivery or pickup lands after a short
 * delay, straight from rack to hut or hut to rack; players see a circle of light open above each of the two roofs.
 * Mirrors what MineColonies' courier does (gather, force into the hut, dump into the racks) minus the walk.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class MagicNetwork
{
    /**
     * Retries while one end sits in an unloaded chunk, before giving the request back as failed.
     */
    private static final int MAX_ATTEMPTS = 20;
    private static final int RETRY_TICKS  = 100;

    /**
     * A transfer waiting to land.
     */
    private static final class Transfer
    {
        private final IColony   colony;
        private final IToken<?> token;
        private final BlockPos  warehouse;
        private long            dueAt;
        private int             attempts;

        private Transfer(final IColony colony, final IToken<?> token, final BlockPos warehouse, final long dueAt)
        {
            this.colony = colony;
            this.token = token;
            this.warehouse = warehouse;
            this.dueAt = dueAt;
        }
    }

    private static final List<Transfer> QUEUE = new ArrayList<>();

    /**
     * A hut whose surplus the sweep takes away.
     */
    private record Stop(IColony colony, BlockPos hut)
    {
    }

    private static final SweepRota<Stop> ROTA = new SweepRota<>();

    /**
     * A transfer as the players will see it.
     */
    private record Shown(BlockPos from, BlockPos to, List<ItemStack> goods)
    {
    }

    private record City(ServerLevel level, int colony, BlockPos warehouse)
    {
    }

    /**
     * Which transfers of each city are shown, and when. Decided here, so that all its players see the same circles.
     */
    private static final Map<City, CircleTurns<BlockPos, Shown>> CIRCLES = new HashMap<>();

    private static long now;
    private static long lastTickNanos;

    private MagicNetwork()
    {
    }

    public static boolean enabled()
    {
        try
        {
            return Config.MAGIC_NETWORK.get();
        }
        catch (final IllegalStateException e)
        {
            return false;
        }
    }

    /**
     * Take over a delivery or pickup the warehouse would have queued for its couriers.
     */
    public static void schedule(final IRequestManager manager, final IRequest<?> request, final BlockPos warehouse)
    {
        QUEUE.add(new Transfer(manager.getColony(), request.getId(), warehouse, now + Config.TRANSFER_TICKS.get()));
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final long start = System.nanoTime();
        tick();
        lastTickNanos = System.nanoTime() - start;
    }

    /** What the network's last tick cost the server, for the bench ({@code dev/ReseauBanc}). */
    public static long lastTickNanos()
    {
        return lastTickNanos;
    }

    private static void tick()
    {
        now++;
        sweep(enabled() ? Config.SWEEP_SECONDS.get() * 20 : 0);
        openCircles();
        if (QUEUE.isEmpty())
        {
            return;
        }
        for (final Transfer transfer : new ArrayList<>(QUEUE))
        {
            if (transfer.dueAt > now)
            {
                continue;
            }
            boolean done = true;
            try
            {
                done = land(transfer);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Magic network transfer failed", e);
                finish(transfer, false);
            }
            if (done)
            {
                QUEUE.remove(transfer);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        // Unfinished transfers are saved as IN_PROGRESS requests and queued again at the next start (reprendre). Failing them
        // here made MineColonies assign them again at once, into this very queue: the game crashed on quitting.
        QUEUE.clear();
        ROTA.clear();
        CIRCLES.clear();
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        QUEUE.clear();
        if (!enabled())
        {
            return;
        }
        for (final IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            try
            {
                reprendre(colony);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Magic network: transfers of {} not resumed", colony.getName(), e);
            }
        }
    }

    /**
     * Queues again the transfers a stop (or a crash) left on the way: nothing but this queue would ever move them.
     *
     * @return how many
     */
    public static int reprendre(final IColony colony)
    {
        if (!(colony.getRequestManager() instanceof IStandardRequestManager manager))
        {
            return 0;
        }
        int repris = 0;
        for (final IRequest<?> request : List.copyOf(manager.getRequestIdentitiesDataStore().getIdentities().values()))
        {
            if (request.getState() == RequestState.IN_PROGRESS && (request.getRequest() instanceof Delivery || request.getRequest() instanceof Pickup)
                  && QUEUE.stream().noneMatch(t -> t.token.equals(request.getId()))
                  && manager.getResolverForRequest(request.getId()) instanceof DeliverymenRequestResolver<?> resolver)
            {
                schedule(manager, request, resolver.getLocation().getInDimensionLocation());
                repris++;
            }
        }
        return repris;
    }

    /** Transfers of this town on the way (GameTests). */
    public static int enRoute(final IColony colony)
    {
        return (int) QUEUE.stream().filter(t -> t.colony.getID() == colony.getID()).count();
    }

    /**
     * @return true once the transfer is settled (done or given up), false to retry later.
     */
    private static boolean land(final Transfer transfer)
    {
        final IRequestManager manager = transfer.colony.getRequestManager();
        final IRequest<?> request = manager.getRequestForToken(transfer.token);
        if (request == null || request.getState() != RequestState.IN_PROGRESS)
        {
            // Cancelled or settled elsewhere meanwhile
            return true;
        }

        final Boolean success;
        if (request.getRequest() instanceof Delivery delivery)
        {
            success = deliver(transfer, delivery);
        }
        else if (request.getRequest() instanceof Pickup)
        {
            success = pickup(transfer, request.getRequester().getLocation().getInDimensionLocation());
        }
        else
        {
            success = false;
        }

        if (success == null)
        {
            if (++transfer.attempts >= MAX_ATTEMPTS)
            {
                finish(transfer, false);
                return true;
            }
            transfer.dueAt = now + RETRY_TICKS;
            return false;
        }
        finish(transfer, success);
        return true;
    }

    private static void finish(final Transfer transfer, final boolean success)
    {
        final IRequestManager manager = transfer.colony.getRequestManager();
        final IRequest<?> request = manager.getRequestForToken(transfer.token);
        if (request != null && request.getState() == RequestState.IN_PROGRESS)
        {
            manager.updateRequestState(transfer.token, success ? RequestState.RESOLVED : RequestState.FAILED);
        }
    }

    /**
     * Rack (or hut) to hut. Null when one end is not loaded.
     */
    @Nullable
    private static Boolean deliver(final Transfer transfer, final Delivery delivery)
    {
        final ServerLevel level = (ServerLevel) transfer.colony.getWorld();
        final BlockPos startPos = delivery.getStart().getInDimensionLocation();
        final BlockPos targetPos = delivery.getTarget().getInDimensionLocation();
        if (!level.isLoaded(startPos) || !level.isLoaded(targetPos) || !level.isLoaded(transfer.warehouse))
        {
            return null;
        }

        final IItemHandler source = handlerAt(level, startPos);
        final IBuilding targetBuilding = transfer.colony.getBuildingManager().getBuilding(targetPos);
        final IItemHandler target = targetBuilding != null ? targetBuilding.getItemHandlerCap() : handlerAt(level, targetPos);
        if (target == null)
        {
            return false;
        }

        final ItemStack wanted = delivery.getStack();
        ItemStack moved = source == null ? ItemStack.EMPTY : extractMatching(source, wanted, wanted.getCount());
        final boolean fromStart = !moved.isEmpty();
        if (moved.getCount() < wanted.getCount())
        {
            // The racks sort themselves, so the item may have moved: look through the whole warehouse
            final IBuilding warehouse = transfer.colony.getBuildingManager().getBuilding(transfer.warehouse);
            final IItemHandler all = warehouse == null ? null : warehouse.getItemHandlerCap();
            if (all != null)
            {
                final ItemStack rest = extractMatching(all, wanted, wanted.getCount() - moved.getCount());
                if (moved.isEmpty())
                {
                    moved = rest;
                }
                else
                {
                    moved.grow(rest.getCount());
                }
            }
        }
        if (moved.isEmpty())
        {
            return false;
        }

        final List<ItemStack> goods = new ArrayList<>();
        note(goods, moved, moved.getCount());
        final ItemStack leftover = InventoryUtils.forceItemStackToItemHandler(target, moved,
          targetBuilding != null ? targetBuilding::isItemStackInRequest : stack -> true);
        if (!leftover.isEmpty())
        {
            giveBack(transfer, source, leftover);
            if (ItemStack.matches(leftover, moved))
            {
                // Nothing fit: the hut is full
                return false;
            }
        }

        // A rack is not a building of its own: the goods leave by the warehouse's roof
        final boolean hutToHut = fromStart && !startPos.equals(transfer.warehouse) && transfer.colony.getBuildingManager().getBuilding(startPos) != null;
        show(level, transfer.colony, hutToHut ? startPos : transfer.warehouse, targetPos, transfer.warehouse, goods);
        return true;
    }

    /**
     * Hut to warehouse racks, taking only what the hut does not need to keep. Null when one end is not loaded.
     */
    @Nullable
    private static Boolean pickup(final Transfer transfer, final BlockPos hutPos)
    {
        final ServerLevel level = (ServerLevel) transfer.colony.getWorld();
        if (!level.isLoaded(hutPos) || !level.isLoaded(transfer.warehouse))
        {
            return null;
        }
        final IBuilding hut = transfer.colony.getBuildingManager().getBuilding(hutPos);
        final IBuilding warehouse = transfer.colony.getBuildingManager().getBuilding(transfer.warehouse);
        if (hut == null || warehouse == null || !(warehouse.getTileEntity() instanceof TileEntityWareHouse storage))
        {
            return false;
        }
        moveSurplus(level, hut, storage, transfer.warehouse);
        return true;
    }

    /**
     * Move what a hut does not need to keep into the warehouse racks, one trip's worth (more for higher-level huts);
     * Couronnes stay where they are.
     *
     * @return true if anything moved.
     */
    private static boolean moveSurplus(final ServerLevel level, final IBuilding hut, final TileEntityWareHouse storage, final BlockPos warehousePos)
    {
        final IItemHandler handler = hut.getItemHandlerCap();
        if (handler == null)
        {
            return false;
        }
        final List<ItemStorage> kept = new ArrayList<>();
        final List<ItemStack> goods = new ArrayList<>();
        int budget = Math.max(1, hut.getBuildingLevel()) * Config.SWEEP_ITEMS_PER_LEVEL.get();
        for (int slot = 0; slot < handler.getSlots() && budget > 0; slot++)
        {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty() || stack.getItem() instanceof CoinItem)
            {
                continue;
            }
            final int amount = Math.min(budget, hut.buildingRequiresCertainAmountOfItem(stack, kept, false));
            if (amount <= 0)
            {
                continue;
            }
            final AbstractTileEntityRack rack = storage.getRackForStack(stack);
            if (rack == null)
            {
                // Warehouse full
                break;
            }
            final ItemStack taken = handler.extractItem(slot, amount, false);
            final ItemStack rest = ItemHandlerHelper.insertItemStacked(rack.getItemHandlerCap(), taken, false);
            if (!rest.isEmpty())
            {
                handler.insertItem(slot, rest, false);
            }
            budget -= taken.getCount() - rest.getCount();
            note(goods, taken, taken.getCount() - rest.getCount());
        }
        if (!goods.isEmpty())
        {
            hut.markDirty();
            show(level, hut.getColony(), hut.getPosition(), warehousePos, warehousePos, goods);
        }
        return !goods.isEmpty();
    }

    /**
     * MineColonies only schedules pickups days apart: sweep every worker hut's surplus into the warehouse regularly,
     * so production actually reaches the chest room. The huts take turns, each once per period, so that neither the
     * server nor the sky gets them all at once.
     */
    private static void sweep(final int period)
    {
        if (period <= 0)
        {
            ROTA.clear();
            return;
        }
        if (ROTA.over(period))
        {
            ROTA.begin(stops(), period);
        }
        for (Stop stop = ROTA.poll(); stop != null; stop = ROTA.poll())
        {
            try
            {
                sweep(stop);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Magic network sweep failed at {}", stop.hut(), e);
            }
        }
        ROTA.step();
    }

    private static List<Stop> stops()
    {
        final List<Stop> stops = new ArrayList<>();
        for (final IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            if (colony.getWorld() instanceof ServerLevel)
            {
                for (final IBuilding hut : colony.getBuildingManager().getBuildings().values())
                {
                    if (!(hut instanceof IWareHouse) && hut.hasModule(WorkerBuildingModule.class))
                    {
                        stops.add(new Stop(colony, hut.getPosition()));
                    }
                }
            }
        }
        // Always in the same order, so that a hut's turn comes back after one period
        stops.sort(Comparator.comparingInt((Stop stop) -> stop.colony().getID()).thenComparing(Stop::hut));
        return stops;
    }

    private static void sweep(final Stop stop)
    {
        final IBuilding hut = stop.colony().getBuildingManager().getBuilding(stop.hut());
        if (hut == null || !(stop.colony().getWorld() instanceof ServerLevel level) || !level.isLoaded(stop.hut()) || hut.getTileEntity() == null)
        {
            return;
        }
        final IBuilding warehouse = Huts.warehouse(stop.colony());
        if (warehouse != null && level.isLoaded(warehouse.getPosition()) && warehouse.getTileEntity() instanceof TileEntityWareHouse storage)
        {
            moveSurplus(level, hut, storage, warehouse.getPosition());
        }
    }

    @Nullable
    private static IItemHandler handlerAt(final ServerLevel level, final BlockPos pos)
    {
        final BlockEntity entity = level.getBlockEntity(pos);
        return entity instanceof IItemHandlerCapProvider provider ? provider.getItemHandlerCap() : null;
    }

    private static ItemStack extractMatching(final IItemHandler handler, final ItemStack template, final int amount)
    {
        ItemStack collected = ItemStack.EMPTY;
        for (int slot = 0; slot < handler.getSlots() && collected.getCount() < amount; slot++)
        {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty() || !ItemStackUtils.compareItemStacksIgnoreStackSize(template, stack, true, true))
            {
                continue;
            }
            final ItemStack taken = handler.extractItem(slot, amount - collected.getCount(), false);
            if (collected.isEmpty())
            {
                collected = taken;
            }
            else
            {
                collected.grow(taken.getCount());
            }
        }
        return collected;
    }

    /**
     * Put back what could not be delivered: into its source, else anywhere in the warehouse.
     */
    private static void giveBack(final Transfer transfer, @Nullable final IItemHandler source, final ItemStack stack)
    {
        ItemStack rest = source == null ? stack : ItemHandlerHelper.insertItemStacked(source, stack, false);
        if (!rest.isEmpty())
        {
            final IBuilding warehouse = transfer.colony.getBuildingManager().getBuilding(transfer.warehouse);
            if (warehouse != null && warehouse.getItemHandlerCap() != null)
            {
                rest = ItemHandlerHelper.insertItemStacked(warehouse.getItemHandlerCap(), rest, false);
            }
        }
        if (!rest.isEmpty())
        {
            InterregneMod.LOGGER.warn("Magic network: {} could not be put back and was dropped at the warehouse", rest);
            net.minecraft.world.Containers.dropItemStack(transfer.colony.getWorld(), transfer.warehouse.getX(), transfer.warehouse.getY() + 1, transfer.warehouse.getZ(), rest);
        }
    }

    /**
     * A transfer done, to be shown to the players when its hut's turn comes ({@link CircleTurns}).
     *
     * @param warehouse hut block of the warehouse, whose circle is the big one.
     * @param goods     what moved, as gathered by {@link #note}.
     */
    public static void show(final ServerLevel level, final IColony colony, final BlockPos from, final BlockPos to, final BlockPos warehouse,
      final List<ItemStack> goods)
    {
        final boolean reaches = !to.equals(warehouse);
        CIRCLES.computeIfAbsent(new City(level, colony.getID(), warehouse), city -> new CircleTurns<>()).offer(reaches ? to : from, reaches, new Shown(from, to, goods));
    }

    private static void openCircles()
    {
        for (final Iterator<Map.Entry<City, CircleTurns<BlockPos, Shown>>> it = CIRCLES.entrySet().iterator(); it.hasNext(); )
        {
            final Map.Entry<City, CircleTurns<BlockPos, Shown>> city = it.next();
            final CircleTurns.Turn<Shown> turn = city.getValue().poll(now, Config.CIRCLES_AT_ONCE.get());
            if (turn != null && turn.in() != null)
            {
                send(city.getKey(), turn.in(), 0);
            }
            if (turn != null && turn.out() != null)
            {
                send(city.getKey(), turn.out(), turn.in() == null ? 0 : CircleTurns.ROUND_TRIP_TICKS);
            }
            if (turn == null && city.getValue().idle(now))
            {
                it.remove();
            }
        }
    }

    /**
     * One packet to each player around either end, the client plays the rest.
     */
    private static void send(final City city, final Shown shown, final int delay)
    {
        final BlockPos from = shown.from();
        final BlockPos to = shown.to();
        final double range = Config.CIRCLE_VIEW_DISTANCE.get();
        MagicTransferPayload transfer = null;
        for (final ServerPlayer player : city.level().players())
        {
            if (player.distanceToSqr(from.getX(), from.getY(), from.getZ()) >= range * range && player.distanceToSqr(to.getX(), to.getY(), to.getZ()) >= range * range)
            {
                continue;
            }
            if (transfer == null)
            {
                final int heart = from.equals(city.warehouse()) ? MagicTransferPayload.FROM : to.equals(city.warehouse()) ? MagicTransferPayload.TO : MagicTransferPayload.NONE;
                transfer = new MagicTransferPayload(city.colony(), from, to, heart, delay, List.copyOf(shown.goods()));
            }
            PacketDistributor.sendToPlayer(player, transfer);
        }
    }

    /**
     * Adds goods to those a transfer will show: a few kinds, with their quantities. Copies only, never the stack itself.
     */
    public static void note(final List<ItemStack> goods, final ItemStack moved, final int count)
    {
        if (moved.isEmpty() || count <= 0)
        {
            return;
        }
        for (final ItemStack known : goods)
        {
            if (known.is(moved.getItem()))
            {
                known.grow(count);
                return;
            }
        }
        if (goods.size() < MagicTransferPayload.MAX_KINDS)
        {
            // The data of an item (a full backpack, a book) would swell the packet; a Domum Ornamentum block needs its own to look like itself
            final boolean dressed = BuiltInRegistries.ITEM.getKey(moved.getItem()).getNamespace().equals("domum_ornamentum");
            goods.add(dressed ? moved.copyWithCount(count) : new ItemStack(moved.getItem(), count));
        }
    }
}
