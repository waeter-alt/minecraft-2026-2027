package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client, to the victim and those who see it: a giant's hammer stunned an entity
 * (docs/oneshot/arenes-geant-conception.md, 2.1). {@code ticks = 0} ends it early (death, leaving, {@code clear}): the
 * client wipes blur, vignette, forced pose and input lock at once.
 *
 * @param entityId the stunned entity
 * @param ticks    stun left, 0 to end it
 * @param tier     {@code GiantNumbers.Tier} ordinal
 * @param lying    knocked to the ground
 */
public record ArenaStunPayload(int entityId, int ticks, int tier, boolean lying) implements CustomPacketPayload
{
    public static final Type<ArenaStunPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_stun"));

    public static final StreamCodec<ByteBuf, ArenaStunPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ArenaStunPayload::entityId,
      ByteBufCodecs.VAR_INT, ArenaStunPayload::ticks,
      ByteBufCodecs.VAR_INT, ArenaStunPayload::tier,
      ByteBufCodecs.BOOL, ArenaStunPayload::lying,
      ArenaStunPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
