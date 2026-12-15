package fr.kodistan.interregne.cite.editeur;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, from the NPC editor: {@link #ENTRER} or {@link #QUITTER} the editor mode, or, for the city NPC whose
 * entity id is {@code entity}: {@link #SAVE} it at this offset from its marker and this yaw, {@link #RESET} it to its
 * marker, or {@link #UNDO_TO} an earlier state (a NaN yaw there means "never edited", that is back to the marker).
 */
public record PnjEditPayload(int entity, int action, double dx, double dy, double dz, float yaw) implements CustomPacketPayload
{
    public static final int ENTRER  = 1;
    public static final int QUITTER = 2;
    public static final int SAVE    = 3;
    public static final int RESET   = 4;
    public static final int UNDO_TO = 5;

    public static final Type<PnjEditPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_pnj_edit"));

    public static final StreamCodec<ByteBuf, PnjEditPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeInt(p.entity());
          buf.writeByte(p.action());
          buf.writeDouble(p.dx());
          buf.writeDouble(p.dy());
          buf.writeDouble(p.dz());
          buf.writeFloat(p.yaw());
      },
      buf -> new PnjEditPayload(buf.readInt(), buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat()));

    public static PnjEditPayload mode(final boolean enter)
    {
        return new PnjEditPayload(-1, enter ? ENTRER : QUITTER, 0, 0, 0, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
