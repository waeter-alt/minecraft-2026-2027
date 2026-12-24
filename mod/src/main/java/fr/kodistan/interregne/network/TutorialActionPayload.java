package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: what the player did in the tutorial. The server checks everything ({@code Tutorial.handle}): an
 * opening only counts for a building type the course asks.
 *
 * @param kind what happened
 * @param id   the building type for {@link Kind#OUVRIR}, the tip id for {@link Kind#SEEN}, empty otherwise
 */
public record TutorialActionPayload(Kind kind, String id) implements CustomPacketPayload
{
    public enum Kind
    {
        /**
         * The player opened the window of a building of this type himself (id = building type).
         */
        OUVRIR,
        /**
         * A tip was seen (or closed): it never shows again for this player (id = tip id).
         */
        SEEN,
        /**
         * "Passer le tuto": nothing shows any more for this player; the colony keeps progressing.
         */
        SKIP,
        /**
         * "Reprendre le tuto" after skipping it.
         */
        RESUME,
        /**
         * "Revoir les conseils": the player's windows opened and tips seen are forgotten, the tutorial shows again.
         */
        REPLAY,
        /**
         * The end card « Et maintenant ? » was read.
         */
        FIN_LUE,
        /**
         * « Je joue seul »: the town's « binome » objective is done without an invitation.
         */
        SEUL,
        /**
         * « Je suis prêt », to the rival's messenger: its assault starts.
         */
        PRET
    }

    private static final int MAX_ID = 64;

    public static final Type<TutorialActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tutorial_action"));

    public static final StreamCodec<FriendlyByteBuf, TutorialActionPayload> STREAM_CODEC = StreamCodec.of(
      (buf, payload) -> {
          buf.writeEnum(payload.kind());
          buf.writeUtf(payload.id(), MAX_ID);
      },
      buf -> new TutorialActionPayload(buf.readEnum(Kind.class), buf.readUtf(MAX_ID)));

    public TutorialActionPayload
    {
        id = id == null ? "" : id;
    }

    public static TutorialActionPayload ouvrir(final String buildingType)
    {
        return new TutorialActionPayload(Kind.OUVRIR, buildingType);
    }

    public static TutorialActionPayload seen(final String tipId)
    {
        return new TutorialActionPayload(Kind.SEEN, tipId);
    }

    public static TutorialActionPayload of(final Kind kind)
    {
        return new TutorialActionPayload(kind, "");
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
