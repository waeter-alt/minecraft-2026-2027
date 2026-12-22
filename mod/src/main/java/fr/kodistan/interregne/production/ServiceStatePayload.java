package fr.kodistan.interregne.production;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: a service hut's state for its window, as {@link ServiceDesk#state} writes it.
 */
public record ServiceStatePayload(CompoundTag state) implements CustomPacketPayload
{
    public static final Type<ServiceStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "service_etat"));

    public static final StreamCodec<ByteBuf, ServiceStatePayload> STREAM_CODEC = ByteBufCodecs.COMPOUND_TAG.map(ServiceStatePayload::new, ServiceStatePayload::state);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
