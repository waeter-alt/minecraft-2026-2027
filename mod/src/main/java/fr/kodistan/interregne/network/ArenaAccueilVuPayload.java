package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: this player went through the arena's welcome, or left it with Escape. Never again for them. */
public record ArenaAccueilVuPayload() implements CustomPacketPayload
{
    public static final Type<ArenaAccueilVuPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_accueil_vu"));

    public static final StreamCodec<ByteBuf, ArenaAccueilVuPayload> STREAM_CODEC = StreamCodec.unit(new ArenaAccueilVuPayload());

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
