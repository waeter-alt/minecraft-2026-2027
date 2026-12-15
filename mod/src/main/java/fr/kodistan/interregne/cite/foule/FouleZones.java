package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.shop.Figurants;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the crowd never goes: a disc of {@link #R} blocks round every vendor and every counter, so a passer-by never
 * stands in front of a stall or between a buyer and the one who sells. The disc is centred on where the vendor really
 * stands, its marker plus the offset the NPC editor saved for it ({@link Ecarts}), so a vendor moved by the editor takes
 * its zone with it.
 */
public final class FouleZones
{
    public static final double R = 4;

    public static final FouleZones AUCUNE = new FouleZones(List.of());

    /** Side of a cell of the lookup grid: at least R, so a point's zones are all in its cell and the eight around. */
    private static final int CASE = 8;

    public record Zone(String cle, double x, double z)
    {
        public double distance(final double px, final double pz)
        {
            return Math.hypot(px - x, pz - z);
        }
    }

    /**
     * A vendor or a counter as the generator left it: its marker's key, its cell, whether it is a vendor (only a vendor
     * may have been moved by the editor).
     */
    public record Repere(String cle, int x, int y, int z, boolean vendeur)
    {
        Repere decale(final int dx, final int dy, final int dz)
        {
            return new Repere(cle, x + dx, y + dy, z + dz, vendeur);
        }
    }

    /**
     * The offsets the NPC editor saved, by marker key. Implemented by the editor's positions; {@link #AUCUN} without it.
     */
    @FunctionalInterface
    public interface Ecarts
    {
        Ecarts AUCUN = cle -> null;

        /** {dx, dy, dz} from the marker's cell, or null when this NPC was never moved. */
        @Nullable
        double[] ecart(String cle);
    }

    private final List<Zone> zones;
    private final Long2ObjectOpenHashMap<List<Zone>> grille = new Long2ObjectOpenHashMap<>();

    public FouleZones(final List<Zone> zones)
    {
        this.zones = List.copyOf(zones);
        for (final Zone zone : this.zones)
        {
            grille.computeIfAbsent(cle(Math.floorDiv((int) Math.floor(zone.x()), CASE), Math.floorDiv((int) Math.floor(zone.z()), CASE)), k -> new ArrayList<>())
              .add(zone);
        }
    }

    public List<Zone> zones()
    {
        return zones;
    }

    /** The vendors and the counters among a layer's markers (figurants and animals have no zone). */
    public static List<Repere> reperes(final List<Marker> markers)
    {
        final List<Repere> list = new ArrayList<>();
        for (final Marker m : markers)
        {
            if (m.kind() == Marker.Kind.COMPTOIR)
            {
                list.add(new Repere(m.key(), m.x(), m.y(), m.z(), false));
            }
            else if (m.kind() == Marker.Kind.PNJ && !Figurants.has(m.id()))
            {
                list.add(new Repere(m.key(), m.x(), m.y(), m.z(), true));
            }
        }
        return list;
    }

    public static FouleZones de(final List<Repere> reperes, final Ecarts ecarts)
    {
        final List<Zone> zones = new ArrayList<>(reperes.size());
        for (final Repere r : reperes)
        {
            final double[] e = r.vendeur() ? ecarts.ecart(r.cle()) : null;
            zones.add(new Zone(r.cle(), r.x() + 0.5 + (e == null ? 0 : e[0]), r.z() + 0.5 + (e == null ? 0 : e[2])));
        }
        return new FouleZones(zones);
    }

    /** Whether a body standing at this point is inside a zone. */
    public boolean dedans(final double x, final double z)
    {
        return distanceMin(x, z, R) < R;
    }

    /** Distance from this point to the nearest zone's centre (MAX_VALUE without any zone). */
    public double distanceMin(final double x, final double z)
    {
        double best = Double.MAX_VALUE;
        for (final Zone zone : zones)
        {
            best = Math.min(best, zone.distance(x, z));
        }
        return best;
    }

    /** The same, exact only below {@code portee} (at most {@link #CASE}): farther, MAX_VALUE or any larger distance. */
    public double distanceMin(final double x, final double z, final double portee)
    {
        if (portee > CASE)
        {
            return distanceMin(x, z);
        }
        final int cx = Math.floorDiv((int) Math.floor(x), CASE);
        final int cz = Math.floorDiv((int) Math.floor(z), CASE);
        double best = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                final List<Zone> there = grille.get(cle(cx + dx, cz + dz));
                if (there != null)
                {
                    for (final Zone zone : there)
                    {
                        best = Math.min(best, zone.distance(x, z));
                    }
                }
            }
        }
        return best;
    }

    public void ecrire(final DataOutputStream out) throws IOException
    {
        FouleGraphe.varint(out, zones.size());
        for (final Zone zone : zones)
        {
            out.writeUTF(zone.cle());
            out.writeDouble(zone.x());
            out.writeDouble(zone.z());
        }
    }

    public static FouleZones lire(final DataInputStream in) throws IOException
    {
        final int n = FouleGraphe.varint(in);
        final List<Zone> zones = new ArrayList<>(n);
        for (int i = 0; i < n; i++)
        {
            zones.add(new Zone(in.readUTF(), in.readDouble(), in.readDouble()));
        }
        return new FouleZones(zones);
    }

    private static long cle(final int cx, final int cz)
    {
        return ((long) cx << 32) ^ (cz & 0xffffffffL);
    }
}
