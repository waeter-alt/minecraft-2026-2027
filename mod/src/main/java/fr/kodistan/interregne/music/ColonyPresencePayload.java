package fr.kodistan.interregne.music;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the player walked into (or out of) a colony's zone. Sent on each change only. Unlike the colony
 * sign ({@code ColonyEntryPayload}), which shows once and never says when the player leaves, the music needs both.
 *
 * @param inColony whether the player is now in a colony's zone
 * @param name     that colony's name (shown by the debug command), empty outside
 */
public record ColonyPresencePayload(boolean inColony, String name) implements CustomPacketPayload
{
    public static final Type<ColonyPresencePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "colony_music_presence"));

    public static final StreamCodec<ByteBuf, ColonyPresencePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, ColonyPresencePayload::inColony,
      ByteBufCodecs.STRING_UTF8, ColonyPresencePayload::name,
      ColonyPresencePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
