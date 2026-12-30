package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: what the kingdom map shows to every player, the colonies, the Empire's places (the imperial city and
 * where the caravans sell to: its south gate, or the Entrepôts de la Couronne in a world without a city) and the caravans on the road right now. The roads themselves already
 * reach every client with the road lines packet.
 */
public record MapStatePayload(List<Colony> colonies, List<Place> places, List<Caravan> caravans) implements CustomPacketPayload
{
    public static final int CITE = 0;
    /** Where the caravans to the Empire arrive (the city's south gate or an Entrepôts de la Couronne), named by the place. */
    public static final int DOCK = 1;

    /**
     * A place of the Empire: the imperial city (an area), its south gate or an Entrepôts de la Couronne (a point, min = max).
     */
    public record Place(int kind, String name, int y, int minX, int minZ, int maxX, int maxZ)
    {
        public int x()
        {
            return (minX + maxX) / 2;
        }

        public int z()
        {
            return (minZ + maxZ) / 2;
        }
    }

    public record Colony(int id, String name, int x, int y, int z, int habitants)
    {
    }

    /**
     * @param label   what it carries and between whom, ready to print
     * @param yaw     the way it walks, in Minecraft degrees (0 faces +Z, 90 faces -X)
     * @param percent how far along its road, 0 to 100
     * @param escort  the escort tier, 0 for none
     * @param fighting whether its escort is fighting right now
     */
    public record Caravan(long id, int seller, int buyer, String label, int x, int y, int z, int yaw, int percent, int escort, boolean fighting)
    {
    }

    public static final Type<MapStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "map_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MapStatePayload> STREAM_CODEC = StreamCodec.of(MapStatePayload::write, MapStatePayload::read);

    private static void write(final RegistryFriendlyByteBuf buf, final MapStatePayload p)
    {
        buf.writeVarInt(p.colonies.size());
        for (final Colony colony : p.colonies)
        {
            buf.writeVarInt(colony.id);
            buf.writeUtf(colony.name);
            buf.writeInt(colony.x);
            buf.writeInt(colony.y);
            buf.writeInt(colony.z);
            buf.writeVarInt(colony.habitants);
        }
        buf.writeVarInt(p.places.size());
        for (final Place place : p.places)
        {
            buf.writeVarInt(place.kind);
            buf.writeUtf(place.name);
            buf.writeInt(place.y);
            buf.writeInt(place.minX);
            buf.writeInt(place.minZ);
            buf.writeInt(place.maxX);
            buf.writeInt(place.maxZ);
        }
        buf.writeVarInt(p.caravans.size());
        for (final Caravan caravan : p.caravans)
        {
            buf.writeVarLong(caravan.id);
            buf.writeVarInt(caravan.seller);
            buf.writeVarInt(caravan.buyer);
            buf.writeUtf(caravan.label);
            buf.writeInt(caravan.x);
            buf.writeInt(caravan.y);
            buf.writeInt(caravan.z);
            buf.writeVarInt(caravan.yaw + 360);
            buf.writeVarInt(caravan.percent);
            buf.writeVarInt(caravan.escort);
            buf.writeBoolean(caravan.fighting);
        }
    }

    private static MapStatePayload read(final RegistryFriendlyByteBuf buf)
    {
        final List<Colony> colonies = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            colonies.add(new Colony(buf.readVarInt(), buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readVarInt()));
        }
        final List<Place> places = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            places.add(new Place(buf.readVarInt(), buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt()));
        }
        final List<Caravan> caravans = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            caravans.add(new Caravan(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readVarInt() - 360, buf.readVarInt(),
              buf.readVarInt(), buf.readBoolean()));
        }
        return new MapStatePayload(colonies, places, caravans);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
