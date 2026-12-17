package fr.kodistan.interregne.admin.net;

import fr.kodistan.interregne.admin.AdminAction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: one admin action. What {@code cible}, {@code arg} and {@code n} mean is written on each constant of
 * {@link AdminAction}. The server answers with an {@link AdminResultPayload}, then sends the page concerned again.
 *
 * @param action the stable id of the {@link AdminAction}
 */
public record AdminActionPayload(int action, String cible, String arg, long n) implements CustomPacketPayload
{
    public static final int CIBLE_MAX = 64;
    public static final int ARG_MAX   = 240;

    public static final Type<AdminActionPayload> TYPE = Wire.type("action");

    public AdminActionPayload
    {
        cible = Wire.clip(cible, CIBLE_MAX);
        arg = Wire.clip(arg, ARG_MAX);
    }

    public static AdminActionPayload of(final AdminAction action, final String cible, final String arg, final long n)
    {
        return new AdminActionPayload(action.id(), cible, arg, n);
    }

    public static AdminActionPayload of(final AdminAction action)
    {
        return of(action, "", "", 0);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminActionPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> {
          buf.writeVarInt(p.action());
          buf.writeUtf(p.cible(), CIBLE_MAX);
          buf.writeUtf(p.arg(), ARG_MAX);
          buf.writeVarLong(p.n());
      },
      buf -> new AdminActionPayload(buf.readVarInt(), buf.readUtf(CIBLE_MAX), buf.readUtf(ARG_MAX), buf.readVarLong()));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
