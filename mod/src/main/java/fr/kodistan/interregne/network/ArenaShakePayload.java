package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client, to the players near a raging one: a heavy step shakes the camera (mod/docs/mode-pvp.md, 5.4). The
 * client scales it by the vanilla screen effect option.
 *
 * @param intensity strength of the shake, in degrees at its start
 * @param ticks     how long it fades out over
 */
public record ArenaShakePayload(float intensity, int ticks) implements CustomPacketPayload
{
    public static final Type<ArenaShakePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_shake"));

    public static final StreamCodec<ByteBuf, ArenaShakePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.FLOAT, ArenaShakePayload::intensity,
      ByteBufCodecs.VAR_INT, ArenaShakePayload::ticks,
      ArenaShakePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
