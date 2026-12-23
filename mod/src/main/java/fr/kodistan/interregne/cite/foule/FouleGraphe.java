package fr.kodistan.interregne.cite.foule;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The ways the crowd walks: polylines of block cells, each cell the one a body's feet stand in. Two cells in a row are
 * always neighbours (at most one block apart on every axis), which is what lets a way travel in one byte per cell.
 * The coordinates are those of whoever built it (the plan's in the tests, the world's once saved).
 */
public record FouleGraphe(List<Voie> voies)
{
    public static final FouleGraphe VIDE = new FouleGraphe(List.of());

    /** One way: its cells in order, x, feet y and z. */
    public record Voie(int[] x, int[] y, int[] z)
    {
        public int size()
        {
            return x.length;
        }

        /** Length in blocks, along the cells' centres. */
        public double longueur()
        {
            double l = 0;
            for (int i = 1; i < x.length; i++)
            {
                l += Math.hypot(x[i] - x[i - 1], z[i] - z[i - 1]);
            }
            return l;
        }

        Voie decalee(final int dx, final int dy, final int dz)
        {
            final int[] nx = x.clone();
            final int[] ny = y.clone();
            final int[] nz = z.clone();
            for (int i = 0; i < nx.length; i++)
            {
                nx[i] += dx;
                ny[i] += dy;
                nz[i] += dz;
            }
            return new Voie(nx, ny, nz);
        }
    }

    public int points()
    {
        int n = 0;
        for (final Voie v : voies)
        {
            n += v.size();
        }
        return n;
    }

    public double longueur()
    {
        double l = 0;
        for (final Voie v : voies)
        {
            l += v.longueur();
        }
        return l;
    }

    /** The same ways moved by a whole number of blocks (plan to world). */
    public FouleGraphe decale(final int dx, final int dy, final int dz)
    {
        final List<Voie> moved = new ArrayList<>(voies.size());
        for (final Voie v : voies)
        {
            moved.add(v.decalee(dx, dy, dz));
        }
        return new FouleGraphe(List.copyOf(moved));
    }

    /**
     * About one byte per cell: each way is its length and its first cell, then one byte per step ((dx+1)·9 + (dy+1)·3 + dz+1).
     */
    public void ecrire(final DataOutputStream out) throws IOException
    {
        varint(out, voies.size());
        for (final Voie v : voies)
        {
            varint(out, v.size());
            if (v.size() == 0)
            {
                continue;
            }
            out.writeInt(v.x()[0]);
            out.writeInt(v.y()[0]);
            out.writeInt(v.z()[0]);
            for (int i = 1; i < v.size(); i++)
            {
                final int dx = v.x()[i] - v.x()[i - 1];
                final int dy = v.y()[i] - v.y()[i - 1];
                final int dz = v.z()[i] - v.z()[i - 1];
                if (Math.abs(dx) > 1 || Math.abs(dy) > 1 || Math.abs(dz) > 1)
                {
                    throw new IllegalStateException("way cells " + (i - 1) + " and " + i + " are not neighbours");
                }
                out.writeByte((dx + 1) * 9 + (dy + 1) * 3 + dz + 1);
            }
        }
    }

    public static FouleGraphe lire(final DataInputStream in) throws IOException
    {
        final int n = varint(in);
        final List<Voie> voies = new ArrayList<>(n);
        for (int k = 0; k < n; k++)
        {
            final int size = varint(in);
            final int[] x = new int[size];
            final int[] y = new int[size];
            final int[] z = new int[size];
            if (size > 0)
            {
                x[0] = in.readInt();
                y[0] = in.readInt();
                z[0] = in.readInt();
                for (int i = 1; i < size; i++)
                {
                    final int b = in.readUnsignedByte();
                    x[i] = x[i - 1] + b / 9 - 1;
                    y[i] = y[i - 1] + b / 3 % 3 - 1;
                    z[i] = z[i - 1] + b % 3 - 1;
                }
            }
            voies.add(new Voie(x, y, z));
        }
        return new FouleGraphe(List.copyOf(voies));
    }

    public byte[] octets()
    {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes))
        {
            ecrire(out);
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    public static FouleGraphe deOctets(final byte[] data)
    {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data)))
        {
            return lire(in);
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    static void varint(final DataOutputStream out, final int value) throws IOException
    {
        int v = value;
        while ((v & ~0x7F) != 0)
        {
            out.writeByte((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.writeByte(v);
    }

    static int varint(final DataInputStream in) throws IOException
    {
        int value = 0;
        int shift = 0;
        while (true)
        {
            final int b = in.readUnsignedByte();
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0)
            {
                return value;
            }
            shift += 7;
            if (shift > 28)
            {
                throw new IOException("varint too long");
            }
        }
    }
}
