package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server to client: one row per town of the Overworld, for the "Villes" page and the town pickers of the other pages.
 */
public record AdminVillesPayload(List<VilleRow> villes) implements CustomPacketPayload
{
    public static final int MAX = 200;

    /**
     * @param thLevel    town hall level, 0 without one
     * @param tresor     Couronnes in the town's treasury
     * @param capacite   what the treasury can hold
     * @param membres    players of the town (owner included)
     * @param enGuerre   in a war (as attacker or defender, notice included)
     * @param bouclierS  seconds of shield left, 0 without one
     * @param chantiers  building sites running
     * @param places     player places (members allowed), admins' bonus included
     * @param malades    citizens sick now
     * @param affames    citizens hungry now (saturation under MineColonies' low mark)
     * @param gens       the members, owner first
     */
    public record VilleRow(int id, String nom, String owner, int thLevel, long influence, long tresor, long capacite, int membres,
                           int citoyens, boolean enGuerre, long bouclierS, int chantiers, int places, int malades, int affames, List<Membre> gens)
    {
        public static final int MAX_GENS = 16;

        public VilleRow
        {
            nom = Wire.clip(nom, 40);
            owner = Wire.clip(owner, 16);
            gens = Wire.clip(gens, MAX_GENS);
        }

        static void write(final FriendlyByteBuf buf, final VilleRow r)
        {
            buf.writeVarInt(r.id());
            buf.writeUtf(r.nom(), 40);
            buf.writeUtf(r.owner(), 16);
            buf.writeVarInt(r.thLevel());
            buf.writeVarLong(r.influence());
            buf.writeVarLong(r.tresor());
            buf.writeVarLong(r.capacite());
            buf.writeVarInt(r.membres());
            buf.writeVarInt(r.citoyens());
            buf.writeBoolean(r.enGuerre());
            buf.writeVarLong(r.bouclierS());
            buf.writeVarInt(r.chantiers());
            buf.writeVarInt(r.places());
            buf.writeVarInt(r.malades());
            buf.writeVarInt(r.affames());
            Wire.writeList(buf, r.gens(), Membre::write);
        }

        static VilleRow read(final FriendlyByteBuf buf)
        {
            return new VilleRow(buf.readVarInt(), buf.readUtf(40), buf.readUtf(16), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(),
              buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
              buf.readVarInt(), Wire.readList(buf, MAX_GENS, Membre::read));
        }
    }

    /** A member of a town. */
    public record Membre(java.util.UUID uuid, String nom)
    {
        public Membre
        {
            nom = Wire.clip(nom, 16);
        }

        static void write(final FriendlyByteBuf buf, final Membre m)
        {
            net.minecraft.core.UUIDUtil.STREAM_CODEC.encode(buf, m.uuid());
            buf.writeUtf(m.nom(), 16);
        }

        static Membre read(final FriendlyByteBuf buf)
        {
            return new Membre(net.minecraft.core.UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(16));
        }
    }

    public static final Type<AdminVillesPayload> TYPE = Wire.type("villes");

    public AdminVillesPayload
    {
        villes = Wire.clip(villes, MAX);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminVillesPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> Wire.writeList(buf, p.villes(), VilleRow::write),
      buf -> new AdminVillesPayload(Wire.readList(buf, MAX, VilleRow::read)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
