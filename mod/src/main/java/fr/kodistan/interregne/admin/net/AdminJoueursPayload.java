package fr.kodistan.interregne.admin.net;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.UUID;

/**
 * Server to client: the players online, then the known members of the towns who are offline.
 */
public record AdminJoueursPayload(List<JoueurRow> joueurs) implements CustomPacketPayload
{
    public static final int MAX = 300;

    /**
     * @param ville     the player's town name, "" without one
     * @param orPorte   Couronnes in the main inventory, -1 when offline (shown "—")
     * @param banque    Imperial Bank balance
     * @param lieu      "Cité", "Arène : Jungle", "Donjon 1", "Monde"… ("" when offline)
     * @param attenteS  seconds left of his wait after leaving a town, 0 without one
     */
    public record JoueurRow(UUID uuid, String nom, String ville, boolean enLigne, long orPorte, long banque, boolean intendant, String lieu, long attenteS)
    {
        public JoueurRow
        {
            nom = Wire.clip(nom, 16);
            ville = Wire.clip(ville, 40);
            lieu = Wire.clip(lieu, 24);
        }

        static void write(final FriendlyByteBuf buf, final JoueurRow r)
        {
            UUIDUtil.STREAM_CODEC.encode(buf, r.uuid());
            buf.writeUtf(r.nom(), 16);
            buf.writeUtf(r.ville(), 40);
            buf.writeBoolean(r.enLigne());
            buf.writeLong(r.orPorte());
            buf.writeVarLong(r.banque());
            buf.writeBoolean(r.intendant());
            buf.writeUtf(r.lieu(), 24);
            buf.writeVarLong(r.attenteS());
        }

        static JoueurRow read(final FriendlyByteBuf buf)
        {
            return new JoueurRow(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(16), buf.readUtf(40), buf.readBoolean(), buf.readLong(),
              buf.readVarLong(), buf.readBoolean(), buf.readUtf(24), buf.readVarLong());
        }
    }

    public static final Type<AdminJoueursPayload> TYPE = Wire.type("joueurs");

    public AdminJoueursPayload
    {
        joueurs = Wire.clip(joueurs, MAX);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminJoueursPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> Wire.writeList(buf, p.joueurs(), JoueurRow::write),
      buf -> new AdminJoueursPayload(Wire.readList(buf, MAX, JoueurRow::read)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
