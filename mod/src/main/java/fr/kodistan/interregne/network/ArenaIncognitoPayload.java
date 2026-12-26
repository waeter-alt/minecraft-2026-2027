package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to client, to an admin in an arena: whether the others see him now. */
public record ArenaIncognitoPayload(boolean hidden) implements CustomPacketPayload
{
    public static final Type<ArenaIncognitoPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_incognito"));

    public static final StreamCodec<ByteBuf, ArenaIncognitoPayload> STREAM_CODEC =
      ByteBufCodecs.BOOL.map(ArenaIncognitoPayload::new, ArenaIncognitoPayload::hidden);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
