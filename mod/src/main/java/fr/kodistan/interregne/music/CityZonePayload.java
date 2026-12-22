package fr.kodistan.interregne.music;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Server to client: where the imperial city's theme plays. Sent when the player joins and whenever an Intendant moves
 * or removes the zone. Music is local to each player, so the client does the "am I inside" check itself.
 *
 * @param tag the zone as {@link CityZone#save()} writes it, empty when the world has none
 */
public record CityZonePayload(Optional<CompoundTag> tag) implements CustomPacketPayload
{
    public static final Type<CityZonePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "city_music_zone"));

    public static final StreamCodec<ByteBuf, CityZonePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.OPTIONAL_COMPOUND_TAG, CityZonePayload::tag,
      CityZonePayload::new);

    public static CityZonePayload of(@Nullable final CityZone zone)
    {
        return new CityZonePayload(zone == null ? Optional.empty() : Optional.of(zone.save()));
    }

    /**
     * The zone this says, null when the world has none.
     */
    @Nullable
    public CityZone zone()
    {
        return tag.map(CityZone::load).orElse(null);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
