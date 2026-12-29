package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.AlerteGenre;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Server to client: what waits at the Intendance of a town the player belongs to, and the problem to announce now, if any.
 *
 * @param calme   no assault touches the town: a banner may show
 * @param malades sick citizens
 * @param affames hungry citizens
 * @param outils  workers waiting for a tool the Intendance sells
 * @param total   the rows of the Intendance's page: what the G key opens it for
 * @param genre   what to announce, or null
 * @param nombre  how many citizens or workers the announcement is about
 */
public record AlertesPayload(int ville, boolean calme, int malades, int affames, int outils, int total, @Nullable AlerteGenre genre, int nombre)
  implements CustomPacketPayload
{
    public static final Type<AlertesPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "alertes"));

    public static final StreamCodec<FriendlyByteBuf, AlertesPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeVarInt(p.ville());
          buf.writeBoolean(p.calme());
          buf.writeVarInt(p.malades());
          buf.writeVarInt(p.affames());
          buf.writeVarInt(p.outils());
          buf.writeVarInt(p.total());
          buf.writeVarInt(p.genre() == null ? 0 : p.genre().ordinal() + 1);
          buf.writeVarInt(p.nombre());
      },
      buf -> new AlertesPayload(buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
        genre(buf.readVarInt()), buf.readVarInt()));

    @Nullable
    private static AlerteGenre genre(final int code)
    {
        return code < 1 || code > AlerteGenre.values().length ? null : AlerteGenre.values()[code - 1];
    }

    /** How many still have this problem. */
    public int compte(final AlerteGenre quoi)
    {
        return switch (quoi)
        {
            case MALADE -> malades;
            case FAIM -> affames;
            case OUTIL -> outils;
        };
    }

    /** The badge: only what has a banner, never an ordinary supply nor a rare item. */
    public int pastille()
    {
        return malades + affames + outils;
    }

    public AlertesPayload annoncer(@Nullable final AlerteGenre quoi, final int combien)
    {
        return new AlertesPayload(ville, calme, malades, affames, outils, total, quoi, combien);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
