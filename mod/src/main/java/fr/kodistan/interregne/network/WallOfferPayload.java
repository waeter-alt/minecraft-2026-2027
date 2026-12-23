package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to client: the towns (keys as RegionalTreasury.keyOf) whose free first wall is used up. Every other town still
 * has it, one without any wall included, which {@link WallSyncPayload} never speaks of.
 */
public record WallOfferPayload(List<String> used) implements CustomPacketPayload
{
    public static final Type<WallOfferPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "wall_offer"));

    public static final StreamCodec<ByteBuf, WallOfferPayload> STREAM_CODEC =
      ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).map(WallOfferPayload::new, WallOfferPayload::used);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
