package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server to client: every war declared, then every town under a shield.
 */
public record AdminGuerresPayload(List<GuerreRow> guerres, List<BouclierRow> boucliers, List<AllianceRow> alliances) implements CustomPacketPayload
{
    public static final int MAX_ALLIANCES = 100;

    public static final int MAX_GUERRES   = 100;
    public static final int MAX_BOUCLIERS = 200;

    /** {@code arriveeS}: troops that wait for the player before his tutorial rival. */
    public static final long ATTEND = -1;

    /**
     * @param a         attacker town id
     * @param b         defender town id
     * @param arriveeS  seconds before the troops arrive, or {@link #ATTEND}
     * @param assaut    an assault of a on b is running
     * @param chronoS   seconds left of that assault (0 without one)
     * @param capture   capture progress of that assault, 0 to 100
     */
    public record GuerreRow(int a, int b, String nomA, String nomB, long arriveeS, boolean assaut, long chronoS, int capture)
    {
        public GuerreRow
        {
            nomA = Wire.clip(nomA, 40);
            nomB = Wire.clip(nomB, 40);
        }

        /** Only for {@code AdminPayloadCodecTest}, still written for the wars with a notice. */
        @Deprecated
        public GuerreRow(final int a, final int b, final String nomA, final String nomB, final boolean ouverte, final int arriveeS, final boolean assaut,
          final int chronoS, final int capture, final boolean peutAssaillir)
        {
            this(a, b, nomA, nomB, (long) arriveeS, assaut, (long) chronoS, capture);
        }

        /** The troops are still on the road. */
        public boolean marche()
        {
            return !assaut;
        }

        static void write(final FriendlyByteBuf buf, final GuerreRow r)
        {
            buf.writeVarInt(r.a());
            buf.writeVarInt(r.b());
            buf.writeUtf(r.nomA(), 40);
            buf.writeUtf(r.nomB(), 40);
            buf.writeVarLong(r.arriveeS() + 1);
            buf.writeBoolean(r.assaut());
            buf.writeVarLong(r.chronoS());
            buf.writeVarInt(r.capture());
        }

        static GuerreRow read(final FriendlyByteBuf buf)
        {
            return new GuerreRow(buf.readVarInt(), buf.readVarInt(), buf.readUtf(40), buf.readUtf(40), buf.readVarLong() - 1,
              buf.readBoolean(), buf.readVarLong(), buf.readVarInt());
        }
    }

    /** A town and its shield, in seconds left. */
    public record BouclierRow(int ville, String nom, long secondes)
    {
        public BouclierRow
        {
            nom = Wire.clip(nom, 40);
        }

        static void write(final FriendlyByteBuf buf, final BouclierRow r)
        {
            buf.writeVarInt(r.ville());
            buf.writeUtf(r.nom(), 40);
            buf.writeVarLong(r.secondes());
        }

        static BouclierRow read(final FriendlyByteBuf buf)
        {
            return new BouclierRow(buf.readVarInt(), buf.readUtf(40), buf.readVarLong());
        }
    }

    /** Two allied towns. */
    public record AllianceRow(int a, int b, String nomA, String nomB)
    {
        public AllianceRow
        {
            nomA = Wire.clip(nomA, 40);
            nomB = Wire.clip(nomB, 40);
        }

        static void write(final FriendlyByteBuf buf, final AllianceRow r)
        {
            buf.writeVarInt(r.a());
            buf.writeVarInt(r.b());
            buf.writeUtf(r.nomA(), 40);
            buf.writeUtf(r.nomB(), 40);
        }

        static AllianceRow read(final FriendlyByteBuf buf)
        {
            return new AllianceRow(buf.readVarInt(), buf.readVarInt(), buf.readUtf(40), buf.readUtf(40));
        }
    }

    public static final Type<AdminGuerresPayload> TYPE = Wire.type("guerres");

    public AdminGuerresPayload
    {
        guerres = Wire.clip(guerres, MAX_GUERRES);
        boucliers = Wire.clip(boucliers, MAX_BOUCLIERS);
        alliances = Wire.clip(alliances, MAX_ALLIANCES);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminGuerresPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> {
          Wire.writeList(buf, p.guerres(), GuerreRow::write);
          Wire.writeList(buf, p.boucliers(), BouclierRow::write);
          Wire.writeList(buf, p.alliances(), AllianceRow::write);
      },
      buf -> new AdminGuerresPayload(Wire.readList(buf, MAX_GUERRES, GuerreRow::read), Wire.readList(buf, MAX_BOUCLIERS, BouclierRow::read),
        Wire.readList(buf, MAX_ALLIANCES, AllianceRow::read)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
