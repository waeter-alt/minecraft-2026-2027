package fr.kodistan.interregne.admin.net;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared pieces of the admin payloads. Every string is clipped when a record is built, so the server never throws while
 * encoding, and read back with the same bound, so a forged longer string disconnects its sender in the codec itself.
 */
public final class Wire
{
    private Wire()
    {
    }

    public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(final String path)
    {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "admin_" + path));
    }

    /** {@code s} without null, cut to {@code max} characters. */
    public static String clip(final String s, final int max)
    {
        if (s == null)
        {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    public static <E> List<E> clip(final List<E> list, final int max)
    {
        if (list == null)
        {
            return List.of();
        }
        return List.copyOf(list.size() <= max ? list : list.subList(0, max));
    }

    public interface Writer<E>
    {
        void write(FriendlyByteBuf buf, E e);
    }

    public interface Reader<E>
    {
        E read(FriendlyByteBuf buf);
    }

    public static <E> void writeList(final FriendlyByteBuf buf, final List<E> list, final Writer<E> writer)
    {
        buf.writeVarInt(list.size());
        for (final E e : list)
        {
            writer.write(buf, e);
        }
    }

    /** Reads a list written by {@link #writeList}, refusing more than {@code max} elements. */
    public static <E> List<E> readList(final FriendlyByteBuf buf, final int max, final Reader<E> reader)
    {
        final int n = buf.readVarInt();
        if (n < 0 || n > max)
        {
            throw new io.netty.handler.codec.DecoderException("liste admin trop longue : " + n + " > " + max);
        }
        final List<E> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
        {
            out.add(reader.read(buf));
        }
        return out;
    }

    public static <T> StreamCodec<FriendlyByteBuf, T> codec(final Writer<T> writer, final Reader<T> reader)
    {
        return StreamCodec.of(writer::write, reader::read);
    }
}
