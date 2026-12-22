package fr.kodistan.interregne.dev;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.colony.buildings.modules.WorkerBuildingModule;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.MagicTransferPayload;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.warehouse.MagicNetwork;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Dev-only load and measures for the magic network's animation (mod/docs/reseau-magique.md): with
 * {@code reseau/request.properties} in the game directory, every working hut of the first colony always has something to
 * send, some deliveries are shown the other way, and {@code reseau/mesures.csv} gets one line every ten seconds: server
 * tick time, time spent in the network's own tick, packets and bytes the first player was sent for the animation.
 * <pre>
 * livraisons=10     (warehouse to hut transfers shown every ten seconds; -1: no transfer at all, the quiet baseline)
 * huttes=30         (huts given something to send every ten seconds, another few each time; default: all of them)
 * couleurs=1        (1: the 20 city colors side by side in the field, {@code PlancheCouleurs}; 2: the far half of the huts
 *                    plays another city, of another color)
 * </pre>
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ReseauBanc
{
    private static final int PERIOD = 200;
    private static final Item[] GOODS = {Items.OAK_LOG, Items.IRON_INGOT, Items.WHEAT, Items.COBBLESTONE, Items.LEATHER, Items.RED_WOOL, Items.COPPER_INGOT, Items.SUGAR_CANE};

    private static final AtomicLong PACKETS = new AtomicLong();
    private static final AtomicLong BYTES = new AtomicLong();
    private static final List<String> CSV = new ArrayList<>();
    private static MinecraftServer running;
    private static ServerPlayer counted;
    private static int deliveries;
    private static int senders;
    private static int colors;
    private static long ticks;
    private static long tickNanos;
    private static long networkNanos;
    private static long networkMax;

    private ReseauBanc()
    {
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        final Path request = server.getServerDirectory().resolve("reseau/request.properties");
        if (running != server)
        {
            if (server.getTickCount() % 20 != 0 || !Files.exists(request))
            {
                return;
            }
            try (var reader = Files.newBufferedReader(request, StandardCharsets.UTF_8))
            {
                final Properties props = new Properties();
                props.load(reader);
                deliveries = Integer.parseInt(props.getProperty("livraisons", "10").trim());
                senders = Integer.parseInt(props.getProperty("huttes", "1000").trim());
                colors = Integer.parseInt(props.getProperty("couleurs", "0").trim());
            }
            catch (final IOException e)
            {
                InterregneMod.LOGGER.error("Banc du réseau", e);
                return;
            }
            running = server;
            ticks = 0;
            CSV.clear();
            CSV.add("tick,tick_ms,reseau_ms,reseau_ms_max,paquets_par_s,octets_par_s,huttes");
        }
        for (final IColony colony : Huts.colonies())
        {
            if (colony.getWorld() instanceof ServerLevel level)
            {
                run(server, colony, level);
                return;
            }
        }
    }

    private static void run(final MinecraftServer server, final IColony colony, final ServerLevel level)
    {
        if (!server.getPlayerList().getPlayers().isEmpty() && server.getPlayerList().getPlayers().get(0) != counted)
        {
            counted = server.getPlayerList().getPlayers().get(0);
            counted.connection.getConnection().channel().pipeline().addLast("interregne_banc", new Counter(level));
        }
        ticks++;
        tickNanos += server.getTickTimesNanos()[(server.getTickCount() + 99) % 100];
        networkNanos += MagicNetwork.lastTickNanos();
        networkMax = Math.max(networkMax, MagicNetwork.lastTickNanos());

        final IBuilding warehouse = Huts.warehouse(colony);
        final List<IBuilding> all = colony.getBuildingManager().getBuildings().values().stream()
                                       .filter(b -> b != warehouse && b.hasModule(WorkerBuildingModule.class))
                                       .filter(b -> level.isLoaded(b.getPosition()) && b.getTileEntity() != null).toList();
        final List<IBuilding> huts = warehouse == null || counted == null ? all : PlancheCouleurs.run(colors, ticks, counted, colony, warehouse.getPosition(), all);
        if (warehouse != null && level.isLoaded(warehouse.getPosition()) && warehouse.getTileEntity() != null && !huts.isEmpty() && deliveries >= 0)
        {
            if (ticks % PERIOD == 1)
            {
                feed(colony, huts);
            }
            if (deliveries > 0 && ticks % Math.max(1, PERIOD / deliveries) == 0)
            {
                final IBuilding hut = huts.get((int) (ticks * 7 / Math.max(1, PERIOD / deliveries) % huts.size()));
                MagicNetwork.show(level, colony, warehouse.getPosition(), hut.getPosition(), warehouse.getPosition(),
                  List.of(new ItemStack(GOODS[(int) (ticks % GOODS.length)], 6), new ItemStack(Items.BREAD, 3)));
            }
        }
        if (ticks % PERIOD == 0)
        {
            CSV.add(String.format(Locale.ROOT, "%d,%.3f,%.4f,%.3f,%.1f,%.0f,%d", ticks, tickNanos / 1e6 / PERIOD, networkNanos / 1e6 / PERIOD, networkMax / 1e6,
              PACKETS.getAndSet(0) / (PERIOD / 20.0), BYTES.getAndSet(0) / (PERIOD / 20.0), huts.size()));
            tickNanos = 0;
            networkNanos = 0;
            networkMax = 0;
            try
            {
                Files.write(server.getServerDirectory().resolve("reseau/mesures.csv"), CSV, StandardCharsets.UTF_8);
            }
            catch (final IOException e)
            {
                InterregneMod.LOGGER.error("Banc du réseau", e);
            }
        }
    }

    /** Three kinds of goods in every hut, and the racks emptied of them so that the warehouse never fills up. */
    private static void feed(final IColony colony, final List<IBuilding> huts)
    {
        final IItemHandler racks = CrateStores.warehouseRacks(colony);
        for (int slot = 0; racks != null && slot < racks.getSlots(); slot++)
        {
            for (final Item good : GOODS)
            {
                if (racks.getStackInSlot(slot).is(good))
                {
                    racks.extractItem(slot, 64, false);
                }
            }
        }
        for (int n = 0; n < Math.min(senders, huts.size()); n++)
        {
            final int i = (int) ((ticks / PERIOD * senders + n) * 7 % huts.size());
            final IItemHandler hut = huts.get(i).getItemHandlerCap();
            for (int kind = 0; hut != null && kind < 3; kind++)
            {
                ItemHandlerHelper.insertItemStacked(hut, new ItemStack(GOODS[(i + kind * 3) % GOODS.length], 5 - kind), false);
            }
        }
    }

    /** Counts what the animation costs the connection, encoded as it would be for a distant player. */
    private static final class Counter extends ChannelOutboundHandlerAdapter
    {
        private final ServerLevel level;

        private Counter(final ServerLevel level)
        {
            this.level = level;
        }

        @Override
        public void write(final ChannelHandlerContext context, final Object message, final ChannelPromise promise) throws Exception
        {
            if (message instanceof ClientboundLevelParticlesPacket particles)
            {
                final RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
                ClientboundLevelParticlesPacket.STREAM_CODEC.encode(buffer, particles);
                PACKETS.incrementAndGet();
                BYTES.addAndGet(buffer.readableBytes() + 2);
                buffer.release();
            }
            else if (message instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof MagicTransferPayload transfer)
            {
                final RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
                buffer.writeResourceLocation(transfer.type().id());
                MagicTransferPayload.STREAM_CODEC.encode(buffer, transfer);
                PACKETS.incrementAndGet();
                BYTES.addAndGet(buffer.readableBytes() + 2);
                buffer.release();
            }
            super.write(context, message, promise);
        }
    }
}
