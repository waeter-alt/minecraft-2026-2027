package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server to client: the three dungeon portals, their queue and who is inside.
 */
public record AdminDonjonsPayload(List<DonjonRow> donjons) implements CustomPacketPayload
{
    public static final int MAX       = fr.kodistan.interregne.cite.eglise.PortalDefs.DUNGEONS;
    public static final int MAX_NOMS  = 64;

    /**
     * @param defId       donjon_1…donjon_4
     * @param destination where the portal leads ("" when not set)
     * @param dediee      the destination is a dimension of its own, so "players inside" means something
     * @param file        the queue, in order
     * @param dedans      names of the players in the destination dimension (empty unless {@code dediee})
     */
    public record DonjonRow(String defId, String nom, String destination, boolean dediee, List<FileRow> file, List<String> dedans)
    {
        public DonjonRow
        {
            defId = Wire.clip(defId, 16);
            nom = Wire.clip(nom, 40);
            destination = Wire.clip(destination, 60);
            file = Wire.clip(file, MAX_NOMS);
            dedans = Wire.clip(dedans == null ? null : dedans.stream().map(s -> Wire.clip(s, 16)).toList(), MAX_NOMS);
        }

        static void write(final FriendlyByteBuf buf, final DonjonRow r)
        {
            buf.writeUtf(r.defId(), 16);
            buf.writeUtf(r.nom(), 40);
            buf.writeUtf(r.destination(), 60);
            buf.writeBoolean(r.dediee());
            Wire.writeList(buf, r.file(), FileRow::write);
            Wire.writeList(buf, r.dedans(), (b, s) -> b.writeUtf(s, 16));
        }

        static DonjonRow read(final FriendlyByteBuf buf)
        {
            return new DonjonRow(buf.readUtf(16), buf.readUtf(40), buf.readUtf(60), buf.readBoolean(), Wire.readList(buf, MAX_NOMS, FileRow::read),
              Wire.readList(buf, MAX_NOMS, b -> b.readUtf(16)));
        }
    }

    /** A player in a queue and how long he has waited, in seconds. */
    public record FileRow(String nom, long attenteS)
    {
        public FileRow
        {
            nom = Wire.clip(nom, 16);
        }

        static void write(final FriendlyByteBuf buf, final FileRow r)
        {
            buf.writeUtf(r.nom(), 16);
            buf.writeVarLong(r.attenteS());
        }

        static FileRow read(final FriendlyByteBuf buf)
        {
            return new FileRow(buf.readUtf(16), buf.readVarLong());
        }
    }

    public static final Type<AdminDonjonsPayload> TYPE = Wire.type("donjons");

    public AdminDonjonsPayload
    {
        donjons = Wire.clip(donjons, MAX);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminDonjonsPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> Wire.writeList(buf, p.donjons(), DonjonRow::write),
      buf -> new AdminDonjonsPayload(Wire.readList(buf, MAX, DonjonRow::read)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
