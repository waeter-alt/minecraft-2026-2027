package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the kit picked in the kit menu. Never trusted: the server checks the context, the window, the
 * cooldown and the Influence before anything (ArenaKitParts.onChoice).
 *
 * @param kit     id of the kit wanted
 * @param context where the menu was opened from
 */
public record ArenaKitChoicePayload(String kit, ArenaKitsPayload.Context context) implements CustomPacketPayload
{
    public static final Type<ArenaKitChoicePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_kit_choice"));

    public static final StreamCodec<ByteBuf, ArenaKitChoicePayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.STRING_UTF8.encode(buf, p.kit());
        ByteBufCodecs.VAR_INT.encode(buf, p.context().ordinal());
    }, buf -> new ArenaKitChoicePayload(ByteBufCodecs.STRING_UTF8.decode(buf),
      ArenaKitsPayload.Context.values()[Math.floorMod(ByteBufCodecs.VAR_INT.decode(buf), ArenaKitsPayload.Context.values().length)]));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
