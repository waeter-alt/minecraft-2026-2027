package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, to every player and at login: whether the game is paused by the Intendance (the HUD plate).
 */
public record PauseSyncPayload(boolean paused) implements CustomPacketPayload
{
    public static final Type<PauseSyncPayload> TYPE = Wire.type("pause");

    public static final StreamCodec<FriendlyByteBuf, PauseSyncPayload> STREAM_CODEC = Wire.codec(
      (buf, p) -> buf.writeBoolean(p.paused()),
      buf -> new PauseSyncPayload(buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
