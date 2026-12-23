package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the shooter is held on the pas de tir ({@code locked}, at x, y, z looking down the lane at {@code yaw}),
 * or set free again. While held, the client cancels walking, jumping and sneaking and keeps the first-person view.
 */
public record ArcheryLockPayload(boolean locked, double x, double y, double z, float yaw) implements CustomPacketPayload
{
    public static final ArcheryLockPayload FREE = new ArcheryLockPayload(false, 0, 0, 0, 0);

    public static final Type<ArcheryLockPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_tir_lock"));

    public static final StreamCodec<ByteBuf, ArcheryLockPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, ArcheryLockPayload::locked,
      ByteBufCodecs.DOUBLE, ArcheryLockPayload::x,
      ByteBufCodecs.DOUBLE, ArcheryLockPayload::y,
      ByteBufCodecs.DOUBLE, ArcheryLockPayload::z,
      ByteBufCodecs.FLOAT, ArcheryLockPayload::yaw,
      ArcheryLockPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
