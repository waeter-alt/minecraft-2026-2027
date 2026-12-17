package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server to client: the arena of the day, how it was chosen, every arena, and the events of the open one.
 *
 * @param mode           {@link #MODE_AUTO} (calendar), {@link #MODE_FORCEE} or {@link #MODE_FERMEE}
 * @param forcee         the arena forced, "" unless {@link #MODE_FORCEE}
 * @param ouverte        the arena open right now, "" when none
 * @param statut         {@link #STATUT_OUVERTE}, {@link #STATUT_POSE}, {@link #STATUT_ECHEC} or {@link #STATUT_FERMEE}
 * @param portailBranche the church portal leads to the open arena
 */
public record AdminArenePayload(byte mode, String forcee, String ouverte, byte statut, boolean portailBranche, List<ArenaRow> arenes,
                                List<EventRow> evenements) implements CustomPacketPayload
{
    public static final byte MODE_AUTO   = 0;
    public static final byte MODE_FORCEE = 1;
    public static final byte MODE_FERMEE = 2;

    public static final byte STATUT_OUVERTE = 0;
    public static final byte STATUT_POSE    = 1;
    public static final byte STATUT_ECHEC   = 2;
    public static final byte STATUT_FERMEE  = 3;

    public static final int MAX = 16;

    /** An arena: can it open right now (built, imported), and how many players play in it. */
    public record ArenaRow(String id, String nom, boolean ouvrable, int joueurs)
    {
        public ArenaRow
        {
            id = Wire.clip(id, 32);
            nom = Wire.clip(nom, 40);
        }

        static void write(final FriendlyByteBuf buf, final ArenaRow r)
        {
            buf.writeUtf(r.id(), 32);
            buf.writeUtf(r.nom(), 40);
            buf.writeBoolean(r.ouvrable());
            buf.writeVarInt(r.joueurs());
        }

        static ArenaRow read(final FriendlyByteBuf buf)
        {
            return new ArenaRow(buf.readUtf(32), buf.readUtf(40), buf.readBoolean(), buf.readVarInt());
        }
    }

    /**
     * A periodic event of the open arena's gimmick.
     *
     * @param nom   French name shown to the admin (the id when none is known)
     * @param phase "" at rest, else WARNING, ACTIVE (the names of {@code ArenaEventClock.Phase})
     */
    public record EventRow(String id, String nom, String phase)
    {
        public EventRow
        {
            id = Wire.clip(id, 32);
            nom = Wire.clip(nom, 40);
            phase = Wire.clip(phase, 16);
        }

        static void write(final FriendlyByteBuf buf, final EventRow r)
        {
            buf.writeUtf(r.id(), 32);
            buf.writeUtf(r.nom(), 40);
            buf.writeUtf(r.phase(), 16);
        }

        static EventRow read(final FriendlyByteBuf buf)
        {
            return new EventRow(buf.readUtf(32), buf.readUtf(40), buf.readUtf(16));
        }
    }

    public static final Type<AdminArenePayload> TYPE = Wire.type("arene");

    public AdminArenePayload
    {
        forcee = Wire.clip(forcee, 32);
        ouverte = Wire.clip(ouverte, 32);
        arenes = Wire.clip(arenes, MAX);
        evenements = Wire.clip(evenements, MAX);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminArenePayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> {
          buf.writeByte(p.mode());
          buf.writeUtf(p.forcee(), 32);
          buf.writeUtf(p.ouverte(), 32);
          buf.writeByte(p.statut());
          buf.writeBoolean(p.portailBranche());
          Wire.writeList(buf, p.arenes(), ArenaRow::write);
          Wire.writeList(buf, p.evenements(), EventRow::write);
      },
      buf -> new AdminArenePayload(buf.readByte(), buf.readUtf(32), buf.readUtf(32), buf.readByte(), buf.readBoolean(),
        Wire.readList(buf, MAX, ArenaRow::read), Wire.readList(buf, MAX, EventRow::read)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
