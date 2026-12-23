package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Server to client: one notice (parchment toast at the top of the screen, never the chat). Kept on the server for an
 * offline player and replayed at login.
 *
 * @param genre     what happened (named so because {@code type()} belongs to CustomPacketPayload), one of the {@code T_*} constants (the client picks the icon from it)
 * @param sujet     the player the notice is about (head shown), null if none
 * @param sujetNom  their name, "" if none
 * @param titre     first line, exact text of the mock-up
 * @param detail    second line, may be ""
 * @param bon       good news (green) rather than neutral or bad
 */
public record MembresAvisPayload(String genre, @Nullable UUID sujet, String sujetNom, String titre, String detail, boolean bon,
                                 String texValeur, String texSignature) implements CustomPacketPayload
{
    public static final String T_REJOINT = "rejoint";
    public static final String T_DECLINE = "decline";
    /** To the player who declined, once no other invitation is left in the letter. */
    public static final String T_DECLINEE = "declinee";
    public static final String T_ENVOYEE = "envoyee";
    public static final String T_GARDEE = "gardee";
    public static final String T_PREAVIS = "preavis";
    public static final String T_QUITTE_BIENTOT = "quitte_bientot";
    public static final String T_PARTI = "parti";
    public static final String T_QUITTE = "quitte";
    public static final String T_RENVOYE = "renvoye";

    public static final Type<MembresAvisPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "membres_avis"));

    public static final StreamCodec<FriendlyByteBuf, MembresAvisPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeUtf(p.genre(), 64);
          MembresCodec.writeUuid(buf, p.sujet());
          buf.writeUtf(p.sujetNom(), MembresCodec.TEXTE);
          buf.writeUtf(p.titre(), MembresCodec.TEXTE);
          buf.writeUtf(p.detail(), MembresCodec.TEXTE);
          buf.writeBoolean(p.bon());
          buf.writeUtf(p.texValeur(), MembresCodec.TEXTURES);
          buf.writeUtf(p.texSignature(), MembresCodec.TEXTURES);
      },
      buf -> new MembresAvisPayload(buf.readUtf(64), MembresCodec.readUuid(buf), buf.readUtf(MembresCodec.TEXTE), buf.readUtf(MembresCodec.TEXTE),
        buf.readUtf(MembresCodec.TEXTE), buf.readBoolean(), buf.readUtf(MembresCodec.TEXTURES), buf.readUtf(MembresCodec.TEXTURES)));

    public MembresAvisPayload
    {
        genre = MembresCodec.texte(genre);
        sujetNom = MembresCodec.texte(sujetNom);
        titre = MembresCodec.texte(titre);
        detail = MembresCodec.texte(detail);
        texValeur = MembresCodec.texte(texValeur);
        texSignature = MembresCodec.texte(texSignature);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
