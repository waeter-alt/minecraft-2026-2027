package fr.kodistan.interregne.music;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Server to client: where the imperial city's theme plays. Sent when the player joins and whenever an Intendant moves
 * or removes the zone. Music is local to each player, so the client does the "am I inside" check itself.
 *
 * @param present whether the world has a city zone at all
 */
public record CityZonePayload(boolean present, String dimension, int x, int z, int radius) implements CustomPacketPayload
{
    public static final Type<CityZonePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "city_music_zone"));

    public static final StreamCodec<ByteBuf, CityZonePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, CityZonePayload::present,
      ByteBufCodecs.STRING_UTF8, CityZonePayload::dimension,
      ByteBufCodecs.VAR_INT, CityZonePayload::x,
      ByteBufCodecs.VAR_INT, CityZonePayload::z,
      ByteBufCodecs.VAR_INT, CityZonePayload::radius,
      CityZonePayload::new);

    public static CityZonePayload of(@Nullable final CityZone zone)
    {
        return zone == null ? new CityZonePayload(false, "", 0, 0, 0) : new CityZonePayload(true, zone.dimension(), zone.x(), zone.z(), zone.radius());
    }

    /**
     * The zone this says, null when the world has none.
     */
    @Nullable
    public CityZone zone()
    {
        return present ? new CityZone(dimension, x, z, radius) : null;
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
