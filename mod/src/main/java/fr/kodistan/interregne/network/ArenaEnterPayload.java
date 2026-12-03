package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client, to the player entering an arena: which one. The client shows its name in big (T5), plays the
 * entry voice {@code entree_<arena>} if the private pack has it (T6), and switches to the arena music.
 *
 * @param arena id of the arena file (data/interregne/arene/&lt;id&gt;.json)
 * @param name  its name as players read it
 * @param kind  {@code fermee} or {@code ouverte} (golden pedestal or airdrops)
 */
public record ArenaEnterPayload(String arena, String name, String kind) implements CustomPacketPayload
{
    public static final Type<ArenaEnterPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_enter"));

    public static final StreamCodec<ByteBuf, ArenaEnterPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.STRING_UTF8, ArenaEnterPayload::arena,
      ByteBufCodecs.STRING_UTF8, ArenaEnterPayload::name,
      ByteBufCodecs.STRING_UTF8, ArenaEnterPayload::kind,
      ArenaEnterPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
