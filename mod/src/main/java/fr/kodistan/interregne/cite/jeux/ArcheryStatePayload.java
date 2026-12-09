package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: the master archer's window: the board of the best shooters, this player's own best score, the fee, the
 * record bonus per point, whether a game is on at the range, and a notice (a refusal or the news of the last game).
 */
public record ArcheryStatePayload(int entity, String name, List<Row> top, int mine, int record, long fee, long primePerPoint, boolean busy, String notice, boolean ok)
  implements CustomPacketPayload
{
    public record Row(String name, int score)
    {
    }

    public static final Type<ArcheryStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_tir_state"));

    public static final StreamCodec<FriendlyByteBuf, ArcheryStatePayload> STREAM_CODEC = StreamCodec.of(ArcheryStatePayload::write, ArcheryStatePayload::read);

    private static void write(final FriendlyByteBuf buf, final ArcheryStatePayload p)
    {
        buf.writeVarInt(p.entity);
        buf.writeUtf(p.name);
        buf.writeVarInt(p.top.size());
        for (final Row r : p.top)
        {
            buf.writeUtf(r.name);
            buf.writeVarInt(r.score);
        }
        buf.writeVarInt(p.mine);
        buf.writeVarInt(p.record);
        buf.writeVarLong(p.fee);
        buf.writeVarLong(p.primePerPoint);
        buf.writeBoolean(p.busy);
        buf.writeUtf(p.notice);
        buf.writeBoolean(p.ok);
    }

    private static ArcheryStatePayload read(final FriendlyByteBuf buf)
    {
        final int entity = buf.readVarInt();
        final String name = buf.readUtf();
        final int n = buf.readVarInt();
        final List<Row> top = new ArrayList<>();
        for (int i = 0; i < n; i++)
        {
            top.add(new Row(buf.readUtf(), buf.readVarInt()));
        }
        return new ArcheryStatePayload(entity, name, top, buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readBoolean(), buf.readUtf(),
          buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
