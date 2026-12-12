package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: the spawn point picked on the respawn screen, an index into the arena's spawns. */
public record ArenaSpawnChoicePayload(int spawn) implements CustomPacketPayload
{
    public static final Type<ArenaSpawnChoicePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_spawn_choice"));

    public static final StreamCodec<ByteBuf, ArenaSpawnChoicePayload> STREAM_CODEC =
      StreamCodec.composite(ByteBufCodecs.VAR_INT, ArenaSpawnChoicePayload::spawn, ArenaSpawnChoicePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
