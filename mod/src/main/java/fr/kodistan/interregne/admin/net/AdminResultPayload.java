package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: how an action went, shown 4 s in the status line of the admin screen.
 *
 * @param action  the id of the {@link fr.kodistan.interregne.admin.AdminAction} answered (-1 when unknown)
 * @param message French, at most 200 characters
 */
public record AdminResultPayload(int action, boolean ok, String message) implements CustomPacketPayload
{
    public static final int MESSAGE_MAX = 200;

    public static final Type<AdminResultPayload> TYPE = Wire.type("result");

    public AdminResultPayload
    {
        message = Wire.clip(message, MESSAGE_MAX);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminResultPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> {
          buf.writeVarInt(p.action());
          buf.writeBoolean(p.ok());
          buf.writeUtf(p.message(), MESSAGE_MAX);
      },
      buf -> new AdminResultPayload(buf.readVarInt(), buf.readBoolean(), buf.readUtf(MESSAGE_MAX)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
