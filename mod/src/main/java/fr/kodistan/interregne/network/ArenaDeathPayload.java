package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Server to client: the player's arena death state. Dead: the camera rises above {@code death}, the respawn screen counts
 * {@code ticks} down and shows the four {@code spawns} on a map of the arena box ({@code boxMin} to {@code boxMax}), with
 * {@code chosen} preselected; {@code killer} is empty for a death nobody gets credit for. Not dead: respawned, or out of
 * the arena: the camera comes back to the player and the screen closes.
 */
public record ArenaDeathPayload(boolean dead, int ticks, Vec3 death, List<BlockPos> spawns, int chosen, BlockPos boxMin, BlockPos boxMax,
  String killer) implements CustomPacketPayload
{
    public static final Type<ArenaDeathPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_death"));

    public static final ArenaDeathPayload ALIVE = new ArenaDeathPayload(false, 0, Vec3.ZERO, List.of(), 0, BlockPos.ZERO, BlockPos.ZERO, "");

    private static final StreamCodec<ByteBuf, List<BlockPos>> SPAWNS = BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(8));

    public static final StreamCodec<ByteBuf, ArenaDeathPayload> STREAM_CODEC = StreamCodec.of((buf, payload) -> {
        ByteBufCodecs.BOOL.encode(buf, payload.dead());
        ByteBufCodecs.VAR_INT.encode(buf, payload.ticks());
        buf.writeDouble(payload.death().x);
        buf.writeDouble(payload.death().y);
        buf.writeDouble(payload.death().z);
        SPAWNS.encode(buf, payload.spawns());
        ByteBufCodecs.VAR_INT.encode(buf, payload.chosen());
        BlockPos.STREAM_CODEC.encode(buf, payload.boxMin());
        BlockPos.STREAM_CODEC.encode(buf, payload.boxMax());
        ByteBufCodecs.STRING_UTF8.encode(buf, payload.killer());
    }, buf -> new ArenaDeathPayload(ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), SPAWNS.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      BlockPos.STREAM_CODEC.decode(buf), BlockPos.STREAM_CODEC.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
