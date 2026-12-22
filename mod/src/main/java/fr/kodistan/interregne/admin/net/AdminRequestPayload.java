package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: "send me this page". Answers, one payload each:
 * <ul>
 *   <li>{@link #TESTS}: {@link AdminChantiersPayload} of the town whose id is {@code arg} (nothing when {@code arg} is empty);</li>
 *   <li>{@link #ARENE}: {@link AdminArenePayload};</li>
 *   <li>{@link #GUERRES}: {@link AdminGuerresPayload};</li>
 *   <li>{@link #DONJONS}: {@link AdminDonjonsPayload};</li>
 *   <li>{@link #VILLES}: {@link AdminVillesPayload};</li>
 *   <li>{@link #JOUEURS}: {@link AdminJoueursPayload};</li>
 *   <li>{@link #JOURNAL}: {@link AdminJournalPayload} of page {@code pageJournal} (0 = the most recent), filtered by
 *       {@code filtre} ({@link AdminJournalPayload#FILTRE_TOUT} or one of its {@code FILTRE_*});</li>
 *   <li>{@link #SERVEUR}: {@link AdminOpenPayload} (the header);</li>
 *   <li>{@link #ECONOMIE}: {@link AdminEconomiePayload}.</li>
 * </ul>
 * A request out of bounds is dropped; one from a player who is not an operator gets nothing at all.
 */
public record AdminRequestPayload(byte page, String arg, int pageJournal, byte filtre) implements CustomPacketPayload
{
    public static final byte TESTS   = 0;
    public static final byte ARENE   = 1;
    public static final byte GUERRES = 2;
    public static final byte DONJONS = 3;
    public static final byte VILLES  = 4;
    public static final byte JOUEURS = 5;
    public static final byte JOURNAL = 6;
    public static final byte SERVEUR = 7;
    public static final byte ECONOMIE = 8;

    public static final Type<AdminRequestPayload> TYPE = Wire.type("request");

    public AdminRequestPayload
    {
        arg = Wire.clip(arg, 64);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminRequestPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> {
          buf.writeByte(p.page());
          buf.writeUtf(p.arg(), 64);
          buf.writeVarInt(p.pageJournal());
          buf.writeByte(p.filtre());
      },
      buf -> new AdminRequestPayload(buf.readByte(), buf.readUtf(64), buf.readVarInt(), buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
