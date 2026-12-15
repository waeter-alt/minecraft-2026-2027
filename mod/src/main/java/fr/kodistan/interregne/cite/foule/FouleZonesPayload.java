package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Server to client, after the NPC editor moved a vendor: only the crowd's zones of the moment; the ways the client already
 * has stay as they are (a few hundred bytes instead of the whole crowd).
 */
public record FouleZonesPayload(byte[] octets) implements CustomPacketPayload
{
    public static final Type<FouleZonesPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_foule_zones"));

    public static final StreamCodec<ByteBuf, FouleZonesPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.byteArray(FoulePayload.MORCEAU), FouleZonesPayload::octets,
      FouleZonesPayload::new);

    public static FouleZonesPayload de(final FouleZones zones)
    {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes))
        {
            zones.ecrire(out);
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
        return new FouleZonesPayload(bytes.toByteArray());
    }

    public FouleZones zones()
    {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(octets)))
        {
            return FouleZones.lire(in);
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
