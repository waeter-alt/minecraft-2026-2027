package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server to client: the sites running in one town. {@code pos} goes back as the {@code n} of
 * {@link fr.kodistan.interregne.admin.AdminAction#FINIR_CHANTIER}.
 */
public record AdminChantiersPayload(int ville, List<ChantierRow> chantiers) implements CustomPacketPayload
{
    public static final int MAX = 64;

    public static final byte BATIMENT  = 0;
    public static final byte DEMOLITION = 1;
    public static final byte MURAILLE  = 2;
    public static final byte ROUTE     = 3;

    /**
     * @param pos        {@code BlockPos.asLong()} of the site's anchor
     * @param genre      {@link #BATIMENT}, {@link #DEMOLITION}, {@link #MURAILLE} or {@link #ROUTE}
     * @param nom        the building's name, or "Muraille", "Route"
     * @param niveauVise level the site builds to (0 for walls and roads)
     * @param avancement 0 to 100
     * @param finissable "finish now" is allowed on it
     */
    public record ChantierRow(long pos, byte genre, String nom, int niveauVise, int avancement, boolean finissable)
    {
        public ChantierRow
        {
            nom = Wire.clip(nom, 40);
        }

        static void write(final FriendlyByteBuf buf, final ChantierRow r)
        {
            buf.writeLong(r.pos());
            buf.writeByte(r.genre());
            buf.writeUtf(r.nom(), 40);
            buf.writeVarInt(r.niveauVise());
            buf.writeVarInt(r.avancement());
            buf.writeBoolean(r.finissable());
        }

        static ChantierRow read(final FriendlyByteBuf buf)
        {
            return new ChantierRow(buf.readLong(), buf.readByte(), buf.readUtf(40), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
        }
    }

    public static final Type<AdminChantiersPayload> TYPE = Wire.type("chantiers");

    public AdminChantiersPayload
    {
        chantiers = Wire.clip(chantiers, MAX);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminChantiersPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> {
          buf.writeVarInt(p.ville());
          Wire.writeList(buf, p.chantiers(), ChantierRow::write);
      },
      buf -> new AdminChantiersPayload(buf.readVarInt(), Wire.readList(buf, MAX, ChantierRow::read)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
