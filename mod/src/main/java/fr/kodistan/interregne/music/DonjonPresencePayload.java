package fr.kodistan.interregne.music;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the player entered (or left) one of the three dungeons, which only the server knows (it reads where each
 * dungeon's portal leads). Sent on each change only.
 *
 * @param number the dungeon, 1 to 3, 0 outside the dungeons
 */
public record DonjonPresencePayload(int number) implements CustomPacketPayload
{
    public static final Type<DonjonPresencePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "donjon_music_presence"));

    public static final StreamCodec<ByteBuf, DonjonPresencePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, DonjonPresencePayload::number,
      DonjonPresencePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
