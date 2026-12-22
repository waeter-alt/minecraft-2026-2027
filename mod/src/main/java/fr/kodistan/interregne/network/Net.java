package fr.kodistan.interregne.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class Net
{
    /**
     * Registers a server-to-client payload whose handler only runs on a client.
     * Pass a lambda ({@code p -> ClientWalls.put(p)}), never a method reference: a method reference to a
     * client class is linked at registration time and would load that class on a dedicated server.
     */
    public static <T extends CustomPacketPayload> void toClient(
      final PayloadRegistrar registrar,
      final CustomPacketPayload.Type<T> type,
      final StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
      final Consumer<T> onClient)
    {
        registrar.playToClient(type, codec, (payload, context) -> {
            if (FMLEnvironment.dist.isClient())
            {
                onClient.accept(payload);
            }
        });
    }

    private static final Map<CustomPacketPayload.Type<?>, Consumer<?>> CLIENT_HANDLERS = new ConcurrentHashMap<>();

    /**
     * Same as {@link #toClient}, but the client side is handed over by a client class through {@link #onClient}, at its
     * own registration. For a lot whose client half is written apart from its server half (rpg/niveau): the server
     * class never names the client one. A payload that arrives before any handler is set is dropped.
     */
    public static <T extends CustomPacketPayload> void toClientDelegated(
      final PayloadRegistrar registrar,
      final CustomPacketPayload.Type<T> type,
      final StreamCodec<? super RegistryFriendlyByteBuf, T> codec)
    {
        toClient(registrar, type, codec, payload -> {
            @SuppressWarnings("unchecked")
            final Consumer<T> handler = (Consumer<T>) CLIENT_HANDLERS.get(type);
            if (handler != null)
            {
                handler.accept(payload);
            }
        });
    }

    /**
     * Client side of {@link #toClientDelegated}: what to do with that payload on this client.
     */
    public static <T extends CustomPacketPayload> void onClient(final CustomPacketPayload.Type<T> type, final Consumer<T> handler)
    {
        CLIENT_HANDLERS.put(type, handler);
    }

    private Net()
    {
    }
}
