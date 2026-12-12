package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the Influence of the player's colony, the change that produced it (0 for a plain refresh)
 * and that colony's id (-1 without a colony, then the Influence is 0).
 */
public record InfluenceSyncPayload(long influence, long delta, int colony) implements CustomPacketPayload
{
    public static final Type<InfluenceSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "influence_sync"));

    public static final StreamCodec<ByteBuf, InfluenceSyncPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_LONG, InfluenceSyncPayload::influence,
      ByteBufCodecs.VAR_LONG, InfluenceSyncPayload::delta,
      ByteBufCodecs.VAR_INT, InfluenceSyncPayload::colony,
      InfluenceSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
