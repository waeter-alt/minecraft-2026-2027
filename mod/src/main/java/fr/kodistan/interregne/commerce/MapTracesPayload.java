package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Server to client: the lines of the kingdom map, each point with its height so that it lies on the relief. They hardly ever
 * change: sent only to a map that does not hold this version yet ({@link MapRequestPayload}).
 */
public record MapTracesPayload(int version, List<Trace> traces) implements CustomPacketPayload
{
    public static final int ROUTE = 0;
    /** The border of a town's land, closed. */
    public static final int FRONTIERE = 1;
    /** The walls of the imperial city, closed. */
    public static final int CITE = 2;

    /**
     * @param ville  the town of a {@link #FRONTIERE}, 0 for the others
     * @param points {x, y, z} each
     */
    public record Trace(int genre, int ville, int[][] points)
    {
    }

    public static MapTracesPayload de(final List<Trace> traces)
    {
        int version = 1;
        for (final Trace trace : traces)
        {
            version = 31 * (31 * (31 * version + trace.genre) + trace.ville) + Arrays.deepHashCode(trace.points);
        }
        // 0 is the map that holds nothing
        return new MapTracesPayload(version == 0 ? 1 : version, List.copyOf(traces));
    }

    public static final Type<MapTracesPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "map_traces"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MapTracesPayload> STREAM_CODEC = StreamCodec.of(MapTracesPayload::write, MapTracesPayload::read);

    private static void write(final RegistryFriendlyByteBuf buf, final MapTracesPayload p)
    {
        buf.writeInt(p.version);
        buf.writeVarInt(p.traces.size());
        for (final Trace trace : p.traces)
        {
            buf.writeVarInt(trace.genre);
            buf.writeVarInt(trace.ville);
            buf.writeVarInt(trace.points.length);
            for (final int[] point : trace.points)
            {
                buf.writeInt(point[0]);
                buf.writeShort(point[1]);
                buf.writeInt(point[2]);
            }
        }
    }

    private static MapTracesPayload read(final RegistryFriendlyByteBuf buf)
    {
        final int version = buf.readInt();
        final List<Trace> traces = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            final int genre = buf.readVarInt();
            final int ville = buf.readVarInt();
            final List<int[]> points = new ArrayList<>();
            for (int k = buf.readVarInt(); k > 0; k--)
            {
                points.add(new int[] {buf.readInt(), buf.readShort(), buf.readInt()});
            }
            traces.add(new Trace(genre, ville, points.toArray(new int[0][])));
        }
        return new MapTracesPayload(version, traces);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
