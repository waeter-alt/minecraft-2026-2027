package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to the player who hit: a blow landed on an arena player (mod/docs/arenes-gameplay.md, 5, item 7). The client
 * draws the hit marker on the crosshair and plays the short « tac », or the « ding » of a kill.
 *
 * @param amount the damage dealt, after armour
 */
public record ArenaHitPayload(Kind kind, float amount) implements CustomPacketPayload
{
    /** Sent by its rank: new kinds go at the end. */
    public enum Kind
    {
        NORMAL,
        CRITICAL,
        KILL
    }

    public static final Type<ArenaHitPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_hit"));

    public static final StreamCodec<ByteBuf, ArenaHitPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.kind().ordinal());
        ByteBufCodecs.FLOAT.encode(buf, p.amount());
    }, buf -> new ArenaHitPayload(Kind.values()[Math.floorMod(ByteBufCodecs.VAR_INT.decode(buf), Kind.values().length)],
      ByteBufCodecs.FLOAT.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
