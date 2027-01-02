package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: what the player asks for on the builds' screen, or with « Reprendre mon équipement » in the
 * inventory. Never trusted; the answer is an {@link ArenaBuildStatePayload}, refused or not.
 *
 * @param build the build's id, empty for {@code RETIRER}
 */
public record ArenaBuildActionPayload(Action action, String build) implements CustomPacketPayload
{
    public enum Action
    {
        DEBLOQUER, AMELIORER, EQUIPER, RETIRER
    }

    /** Longest build id read from a client. */
    private static final int MAX_ID = 64;

    public static final Type<ArenaBuildActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_build_action"));

    public static final StreamCodec<ByteBuf, ArenaBuildActionPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.action().ordinal());
        ByteBufCodecs.stringUtf8(MAX_ID).encode(buf, p.build());
    }, buf -> new ArenaBuildActionPayload(Action.values()[Math.floorMod(ByteBufCodecs.VAR_INT.decode(buf), Action.values().length)],
      ByteBufCodecs.stringUtf8(MAX_ID).decode(buf)));

    /** Takes off the lent build: the player's own equipment comes back. */
    public static ArenaBuildActionPayload retirer()
    {
        return new ArenaBuildActionPayload(Action.RETIRER, "");
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
