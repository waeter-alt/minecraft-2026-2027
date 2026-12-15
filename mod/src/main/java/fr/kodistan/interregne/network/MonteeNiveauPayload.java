package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to client: the player's skill tree went up (docs/rpg-niveau.md). One payload per window, every category that
 * went up in it merged. {@code pointsGagnes} is the "+N" of the plate, {@code pointsNonDepenses} the unspent points of
 * all unlocked categories once the announcement is over.
 */
public record MonteeNiveauPayload(List<Montee> montees, int pointsGagnes, int pointsNonDepenses) implements CustomPacketPayload
{
    /** One skill tree category (Puffish id, e.g. skill_tree_rpgs:class_skills) and its levels before and after. */
    public record Montee(ResourceLocation categorie, int avant, int apres)
    {
        public static final StreamCodec<ByteBuf, Montee> STREAM_CODEC = StreamCodec.composite(
          ResourceLocation.STREAM_CODEC, Montee::categorie,
          ByteBufCodecs.VAR_INT, Montee::avant,
          ByteBufCodecs.VAR_INT, Montee::apres,
          Montee::new);
    }

    public static final Type<MonteeNiveauPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "montee_niveau"));

    public static final StreamCodec<ByteBuf, MonteeNiveauPayload> STREAM_CODEC = StreamCodec.composite(
      Montee.STREAM_CODEC.apply(ByteBufCodecs.list()), MonteeNiveauPayload::montees,
      ByteBufCodecs.VAR_INT, MonteeNiveauPayload::pointsGagnes,
      ByteBufCodecs.VAR_INT, MonteeNiveauPayload::pointsNonDepenses,
      MonteeNiveauPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
