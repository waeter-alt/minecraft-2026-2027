package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to the giant and those who see it (docs/oneshot/arenes-geant-conception.md, 2.1 and 3): what the giant just
 * did, for its animations, its glowing fists and the block wave. The charge of a giant one sees is counted on the client
 * from the CHARGE it received.
 *
 * @param entityId the giant
 * @param kind     {@link #SWEEP}, {@link #CHARGE}, {@link #CANCEL}, {@link #SLAM} or {@link #BREATH}
 * @param side     sweep: {@code GiantNumbers.SIDE_RIGHT} or {@code SIDE_LEFT}
 * @param variant  sweep: which of the side's animations
 * @param tier     slam: {@code GiantNumbers.Tier} ordinal
 * @param charge   slam: the charge, 0 to 1
 * @param x        slam: where the wave starts (the giant's feet)
 * @param yaw      slam: the wave's direction
 */
public record ArenaGiantPayload(int entityId, int kind, int side, int variant, int tier, float charge, double x, double y, double z, float yaw)
  implements CustomPacketPayload
{
    public static final int SWEEP = 0;
    public static final int CHARGE = 1;
    public static final int CANCEL = 2;
    public static final int SLAM = 3;
    public static final int BREATH = 4;

    public static final Type<ArenaGiantPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_giant"));

    public static final StreamCodec<ByteBuf, ArenaGiantPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.entityId());
        ByteBufCodecs.VAR_INT.encode(buf, p.kind());
        ByteBufCodecs.VAR_INT.encode(buf, p.side());
        ByteBufCodecs.VAR_INT.encode(buf, p.variant());
        ByteBufCodecs.VAR_INT.encode(buf, p.tier());
        ByteBufCodecs.FLOAT.encode(buf, p.charge());
        ByteBufCodecs.DOUBLE.encode(buf, p.x());
        ByteBufCodecs.DOUBLE.encode(buf, p.y());
        ByteBufCodecs.DOUBLE.encode(buf, p.z());
        ByteBufCodecs.FLOAT.encode(buf, p.yaw());
    }, buf -> new ArenaGiantPayload(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.FLOAT.decode(buf), ByteBufCodecs.DOUBLE.decode(buf),
      ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.FLOAT.decode(buf)));

    /** A payload with only a kind (CHARGE, CANCEL, BREATH). */
    public static ArenaGiantPayload of(final int entityId, final int kind)
    {
        return new ArenaGiantPayload(entityId, kind, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
