package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: opens the admin screen ({@code ouvrir}, from {@code /admin}) or refreshes its header (in answer to a
 * request of the {@code SERVEUR} page or to an action).
 *
 * @param paused         the game pause is on
 * @param pausedBy       who put it on ("" when off)
 * @param arenaOpen      id of the open arena, "" when none
 * @param arenaMode      {@link AdminArenePayload#MODE_AUTO}, {@link AdminArenePayload#MODE_FORCEE} or {@link AdminArenePayload#MODE_FERMEE}
 * @param wars           wars declared (notice or open)
 * @param online         players online
 * @param testeur        the reader is in test player mode
 * @param passage        the reader may still found one more town (test player mode, pass not used yet)
 * @param arriveeCite    an arrival point of the city was set (otherwise the world spawn)
 * @param dimeEnCours    a tithe is running
 * @param dimeDefaut     towns that have not delivered it yet (settling now takes Influence from them)
 * @param ouvrir         sent by {@code /admin}: opens the window; otherwise only refreshes it (an answer never reopens a
 *                       window just closed, whatever the server's lag, ADM-03)
 * @param estrade        seats of the stands of « Public assis », -1 when its box is not set
 * @param assis          players seated by « Public assis », -1 when it is off
 */
public record AdminOpenPayload(boolean paused, String pausedBy, String arenaOpen, byte arenaMode, int wars, int online,
                               boolean testeur, boolean passage, boolean arriveeCite, boolean dimeEnCours,
                               int dimeDefaut, boolean ouvrir, int estrade, int assis) implements CustomPacketPayload
{
    public static final Type<AdminOpenPayload> TYPE = Wire.type("open");

    public AdminOpenPayload
    {
        pausedBy = Wire.clip(pausedBy, 16);
        arenaOpen = Wire.clip(arenaOpen, 32);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminOpenPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> {
          buf.writeBoolean(p.paused());
          buf.writeUtf(p.pausedBy(), 16);
          buf.writeUtf(p.arenaOpen(), 32);
          buf.writeByte(p.arenaMode());
          buf.writeVarInt(p.wars());
          buf.writeVarInt(p.online());
          buf.writeBoolean(p.testeur());
          buf.writeBoolean(p.passage());
          buf.writeBoolean(p.arriveeCite());
          buf.writeBoolean(p.dimeEnCours());
          buf.writeVarInt(p.dimeDefaut());
          buf.writeBoolean(p.ouvrir());
          buf.writeVarInt(p.estrade() + 1);
          buf.writeVarInt(p.assis() + 1);
      },
      buf -> new AdminOpenPayload(buf.readBoolean(), buf.readUtf(16), buf.readUtf(32), buf.readByte(), buf.readVarInt(), buf.readVarInt(),
        buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readBoolean(),
        buf.readVarInt() - 1, buf.readVarInt() - 1));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
