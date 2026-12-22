package fr.kodistan.interregne.music;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: a mini-game of the city starts (or ends) for this player, and the track it asks for. Sent by
 * {@link MiniJeuMusique} only; the client plays it in a loop over every other music until told to stop.
 *
 * @param on    whether a game is in progress
 * @param track the track's name in the {@code minijeu} pool ({@code stand_de_tir}), empty when {@code on} is false
 */
public record MiniJeuMusicPayload(boolean on, String track) implements CustomPacketPayload
{
    public static final Type<MiniJeuMusicPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "minigame_music"));

    public static final StreamCodec<ByteBuf, MiniJeuMusicPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, MiniJeuMusicPayload::on,
      ByteBufCodecs.STRING_UTF8, MiniJeuMusicPayload::track,
      MiniJeuMusicPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
