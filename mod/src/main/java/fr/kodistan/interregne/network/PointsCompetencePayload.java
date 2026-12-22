package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the skill points the player has not spent yet, all unlocked categories together, for the badge's
 * counter (docs/rpg-niveau.md). Sent at login, then only when it changes.
 */
public record PointsCompetencePayload(int nonDepenses) implements CustomPacketPayload
{
    public static final Type<PointsCompetencePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "points_competence"));

    public static final StreamCodec<ByteBuf, PointsCompetencePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, PointsCompetencePayload::nonDepenses,
      PointsCompetencePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
