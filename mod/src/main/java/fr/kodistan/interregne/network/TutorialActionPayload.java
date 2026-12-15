package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: what the player did in the tutorial. The server checks everything ({@code Tutorial.handle}): a visit
 * only counts for the player's current step, so a forged packet cannot skip steps.
 *
 * @param kind what happened
 * @param id   the step id for {@link Kind#VISIT}, the first-open id for {@link Kind#SEEN}, empty otherwise
 */
public record TutorialActionPayload(Kind kind, String id) implements CustomPacketPayload
{
    public enum Kind
    {
        /**
         * The player made the visit of a step (hub pages, Dépôt or Mine window…).
         */
        VISIT,
        /**
         * A first-open tutorial is done (or left): it never shows again.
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
         * "Rejouer les visites guidées": the player's visits and first-open tutorials are forgotten.
         */
        REPLAY,
        /**
         * The end message was shown (10 s, or closed by opening a screen): the visit of the last step.
         */
        FIN_LUE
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

    public static TutorialActionPayload visit(final String stepId)
    {
        return new TutorialActionPayload(Kind.VISIT, stepId);
    }

    public static TutorialActionPayload seen(final String firstOpenId)
    {
        return new TutorialActionPayload(Kind.SEEN, firstOpenId);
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
