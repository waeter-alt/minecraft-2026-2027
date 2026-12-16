package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server to client: one page of the event journal, most recent first.
 *
 * @param page  0 = the most recent page
 * @param total entries matching the filter, all pages together
 */
public record AdminJournalPayload(int page, int total, byte filtre, List<Entry> entries) implements CustomPacketPayload
{
    public static final int PAR_PAGE = 40;

    /** Filters of {@link AdminRequestPayload#filtre()}: everything, or one family of entry types. */
    public static final byte FILTRE_TOUT      = 0;
    public static final byte FILTRE_INFLUENCE = 1;
    public static final byte FILTRE_GUERRES   = 2;
    public static final byte FILTRE_MORTS     = 3;
    public static final byte FILTRE_ADMIN     = 4;

    /** Entry types (stored, never renumber). */
    public static final byte INFLUENCE       = 0;
    public static final byte GUERRE_DECLAREE = 1;
    public static final byte GUERRE_FINIE    = 2;
    public static final byte ALLIANCE        = 3;
    public static final byte MORT_JCJ        = 4;
    public static final byte MORT_ARENE      = 5;
    public static final byte ADMIN           = 6;

    /**
     * @param epochMillis when, real clock (shown in Paris time)
     * @param gameDay     the Overworld day number
     */
    public record Entry(long epochMillis, int gameDay, byte type, String texte)
    {
        public static final int TEXTE_MAX = 120;

        public Entry
        {
            texte = Wire.clip(texte, TEXTE_MAX);
        }

        static void write(final FriendlyByteBuf buf, final Entry e)
        {
            buf.writeLong(e.epochMillis());
            buf.writeVarInt(e.gameDay());
            buf.writeByte(e.type());
            buf.writeUtf(e.texte(), TEXTE_MAX);
        }

        static Entry read(final FriendlyByteBuf buf)
        {
            return new Entry(buf.readLong(), buf.readVarInt(), buf.readByte(), buf.readUtf(TEXTE_MAX));
        }
    }

    public static final Type<AdminJournalPayload> TYPE = Wire.type("journal");

    public AdminJournalPayload
    {
        entries = Wire.clip(entries, PAR_PAGE);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminJournalPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> {
          buf.writeVarInt(p.page());
          buf.writeVarInt(p.total());
          buf.writeByte(p.filtre());
          Wire.writeList(buf, p.entries(), Entry::write);
      },
      buf -> new AdminJournalPayload(buf.readVarInt(), buf.readVarInt(), buf.readByte(), Wire.readList(buf, PAR_PAGE, Entry::read)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
