package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.network.Net;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The vendors of the city who do more than sell a catalogue: the commissaire-priseur (the Empire buys anything of value
 * at a fixed price and sells it back dearer). Repairs and horses are sold by the smith's and the stable-master's shop
 * windows alone ({@code SudShops}).
 * Each is a {@link Service}; the vendor's right-click opens its window instead of the shop's, and every click comes
 * back here as a {@link ServiceActionPayload}, checked on the server (vendor alive and within reach, line still
 * there, price still the one quoted, purse paid through the Wallet).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Services
{
    /**
     * One service window and what its clicks do. Both methods run on the server thread, the distance already checked.
     */
    public interface Service
    {
        ServiceStatePayload state(ServerPlayer player, ShopkeeperEntity vendor, String name, @Nullable String notice, boolean ok);

        Result act(ServerPlayer player, ShopkeeperEntity vendor, ServiceActionPayload action);
    }

    public record Result(@Nullable String notice, boolean ok)
    {
    }

    public static final Map<String, Service> BY_VENDOR = Map.of(
      "commissaire_priseur", new AuctionHouse());

    private Services()
    {
    }

    @SubscribeEvent
    public static void setup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> BY_VENDOR.keySet().forEach(vendor -> ShopBehaviour.register(vendor, new ShopBehaviour()
        {
            @Override
            public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor1)
            {
                open(player, vendor1, null, true);
                return true;
            }
        })));
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(ServiceActionPayload.TYPE, ServiceActionPayload.STREAM_CODEC, Services::onAction);
        Robes.register(r);
        Net.toClient(r, ServiceStatePayload.TYPE, ServiceStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.ServiceScreen.receive(p));
    }

    public static void open(final ServerPlayer player, final ShopkeeperEntity vendor, @Nullable final String notice, final boolean ok)
    {
        final Service service = BY_VENDOR.get(vendor.vendor());
        if (service != null)
        {
            PacketDistributor.sendToPlayer(player, service.state(player, vendor, vendor.getName().getString(), notice, ok));
        }
    }

    public static void onAction(final ServiceActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final Entity entity = player.serverLevel().getEntity(payload.entity());
        if (!(entity instanceof ShopkeeperEntity vendor) || !vendor.isAlive() || player.distanceToSqr(vendor) > ShopService.REACH_SQ)
        {
            return;
        }
        final Service service = BY_VENDOR.get(vendor.vendor());
        if (service == null)
        {
            return;
        }
        // A double click: the first click's answer is on its way, the second is dropped without a word (CIT-03)
        if (DoubleAchat.repete(player, "service " + vendor.getId() + " " + payload.action() + " " + payload.index() + " " + payload.quote()))
        {
            return;
        }
        final Result result = service.act(player, vendor, payload);
        open(player, vendor, result.notice(), result.ok());
    }
}
