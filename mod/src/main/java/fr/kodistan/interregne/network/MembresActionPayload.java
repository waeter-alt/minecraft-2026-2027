package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Client to server: a move on the town's members. The server checks everything again and answers with a
 * {@link MembresReponsePayload}.
 *
 * @param cible        the player invited or sent away (INVITER, RENVOYER), null otherwise
 * @param invitationId the invitation answered (ACCEPTER, DECLINER, PLUS_TARD), 0 otherwise
 */
public record MembresActionPayload(Action action, @Nullable UUID cible, int invitationId) implements CustomPacketPayload
{
    public enum Action
    {
        INVITER, ACCEPTER, DECLINER, PLUS_TARD, QUITTER, RENVOYER,
        /** Reserved for the tutorial (« Je joue seul »), block B. */
        JOUER_SEUL;

        static Action of(final int ordinal)
        {
            final Action[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : JOUER_SEUL;
        }
    }

    public static final Type<MembresActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "membres_action"));

    public static final StreamCodec<FriendlyByteBuf, MembresActionPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeVarInt(p.action().ordinal());
          MembresCodec.writeUuid(buf, p.cible());
          buf.writeVarInt(p.invitationId());
      },
      buf -> new MembresActionPayload(Action.of(buf.readVarInt()), MembresCodec.readUuid(buf), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
