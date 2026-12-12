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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Server to client: the crowd of the city, its raw ways and the zones of the moment, in pieces of at most
 * {@link #MORCEAU} bytes (the client clips the ways itself). {@code envoi} tells one sending from the next; a sending of
 * zero pieces means "no crowd here".
 */
public record FoulePayload(int envoi, int morceau, int morceaux, byte[] octets) implements CustomPacketPayload
{
    public static final int MORCEAU = 256 * 1024;
    private static final int VERSION = 1;

    public static final Type<FoulePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_foule"));

    public static final StreamCodec<ByteBuf, FoulePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, FoulePayload::envoi,
      ByteBufCodecs.VAR_INT, FoulePayload::morceau,
      ByteBufCodecs.VAR_INT, FoulePayload::morceaux,
      ByteBufCodecs.byteArray(MORCEAU), FoulePayload::octets,
      FoulePayload::new);

    /** What a client needs to walk the crowd: the raw ways and the zones that cut them. */
    public record Donnees(FouleGraphe graphe, FouleZones zones)
    {
        public static final Donnees VIDES = new Donnees(FouleGraphe.VIDE, FouleZones.AUCUNE);

        public byte[] octets()
        {
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes))
            {
                out.writeByte(VERSION);
                graphe.ecrire(out);
                zones.ecrire(out);
            }
            catch (final IOException e)
            {
                throw new UncheckedIOException(e);
            }
            return bytes.toByteArray();
        }

        public static Donnees lire(final byte[] data)
        {
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data)))
            {
                final int version = in.readUnsignedByte();
                if (version != VERSION)
                {
                    throw new IOException("crowd data version " + version);
                }
                return new Donnees(FouleGraphe.lire(in), FouleZones.lire(in));
            }
            catch (final IOException e)
            {
                throw new UncheckedIOException(e);
            }
        }
    }

    /** One sending cut into pieces. */
    public static List<FoulePayload> decouper(final int envoi, final Donnees donnees)
    {
        if (donnees.graphe().voies().isEmpty())
        {
            return List.of(new FoulePayload(envoi, 0, 0, new byte[0]));
        }
        final byte[] all = donnees.octets();
        final int n = (all.length + MORCEAU - 1) / MORCEAU;
        final List<FoulePayload> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
        {
            list.add(new FoulePayload(envoi, i, n, Arrays.copyOfRange(all, i * MORCEAU, Math.min(all.length, (i + 1) * MORCEAU))));
        }
        return list;
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
