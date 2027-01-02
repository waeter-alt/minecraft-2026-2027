package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to one player who has just appeared in an arena for the first time: play the welcome. The places are in the
 * arena's file, which the client has in the mod.
 *
 * @param cote  the side of the room the player stands in
 * @param plan  0 to play it; 1 to 6 for a capture: that shot alone, frozen (6 is the plunge)
 * @param instant the frozen shot's time, in hundredths of a second
 */
public record ArenaAccueilPayload(String arena, String cote, int plan, int instant) implements CustomPacketPayload
{
    public static final Type<ArenaAccueilPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_accueil"));

    public static final StreamCodec<ByteBuf, ArenaAccueilPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.STRING_UTF8, ArenaAccueilPayload::arena,
      ByteBufCodecs.STRING_UTF8, ArenaAccueilPayload::cote,
      ByteBufCodecs.VAR_INT, ArenaAccueilPayload::plan,
      ByteBufCodecs.VAR_INT, ArenaAccueilPayload::instant,
      ArenaAccueilPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
