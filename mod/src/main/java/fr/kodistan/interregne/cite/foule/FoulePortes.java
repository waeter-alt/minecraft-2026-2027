package fr.kodistan.interregne.cite.foule;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.cite.foule.FouleGraphe.Voie;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The real doors the crowd goes home through, each with the walk from a way of the crowd to the cell behind it. They were
 * read once in the finished city's blocks by {@code tools/cite_monde/portes_foule.py} (the plan's own doors are out of
 * date) and come with the mod, relative to the first cell of the first raw way: the city's worlds are the same city laid
 * elsewhere. Ways that are not that city's (a test, a city generated anew) have no door, and a crowd without doors stays
 * out at any hour.
 */
public final class FoulePortes
{
    public static final String RESOURCE = "/interregne/cite_imperiale/portes-foule.json";

    /**
     * One door: its lower block, its walk ({@code chemin}, from the way's cell to the cell behind the door, which is the
     * last but one) with the exact height at each cell (stairs, paths), and whether those who stay up at night come out of
     * it (the tavern's and the casino's fronts).
     */
    public record Porte(int x, int y, int z, boolean veillee, Voie chemin, double[] hauteurs)
    {
        /** Whether this point is on the inner side of the door, up to {@code portee} blocks away: whoever stands there sees behind it. */
        public boolean derriere(final double px, final double py, final double pz, final double portee)
        {
            final int n = chemin.size();
            final double dx = px - (x + 0.5);
            final double dz = pz - (z + 0.5);
            return Math.abs(py - y) < 6 && dx * dx + dz * dz < portee * portee
              && dx * (chemin.x()[n - 1] - x) + dz * (chemin.z()[n - 1] - z) > 0;
        }
    }

    private FoulePortes()
    {
    }

    /** The doors of the city these raw ways belong to, in the ways' coordinates; empty when they are another city's. */
    public static List<Porte> de(final FouleGraphe brut)
    {
        final JsonObject root = releve(brut);
        if (root == null)
        {
            return List.of();
        }
        final Voie v0 = brut.voies().get(0);
        final int ox = v0.x()[0];
        final int oy = v0.y()[0];
        final int oz = v0.z()[0];
        final List<Porte> portes = new ArrayList<>();
        for (final JsonElement e : root.getAsJsonArray("portes"))
        {
            final JsonObject o = e.getAsJsonObject();
            final JsonArray c = o.getAsJsonArray("chemin");
            final int n = c.size();
            final int[] x = new int[n];
            final int[] y = new int[n];
            final int[] z = new int[n];
            final double[] h = new double[n];
            for (int i = 0; i < n; i++)
            {
                final JsonArray p = c.get(i).getAsJsonArray();
                x[i] = ox + p.get(0).getAsInt();
                h[i] = oy + p.get(1).getAsDouble();
                y[i] = (int) Math.floor(h[i]);
                z[i] = oz + p.get(2).getAsInt();
            }
            final JsonArray b = o.getAsJsonArray("porte");
            portes.add(new Porte(ox + b.get(0).getAsInt(), oy + b.get(1).getAsInt(), oz + b.get(2).getAsInt(),
              o.get("veillee").getAsBoolean(), new Voie(x, y, z), h));
        }
        return List.copyOf(portes);
    }

    /**
     * These raw ways with the cells the paving was raised or lowered under, after they were laid, back on the ground: in
     * front of the tavern the crowd walked sunk to the chest. Another city's ways come back as they are.
     */
    public static FouleGraphe auSol(final FouleGraphe brut)
    {
        final JsonObject root = releve(brut);
        if (root == null)
        {
            return brut;
        }
        final List<Voie> voies = new ArrayList<>(brut.voies());
        for (final JsonElement e : root.getAsJsonArray("sols"))
        {
            final JsonArray s = e.getAsJsonArray();
            final Voie v = voies.get(s.get(0).getAsInt());
            final int[] y = v.y().clone();
            y[s.get(1).getAsInt()] += s.get(2).getAsInt();
            voies.set(s.get(0).getAsInt(), new Voie(v.x(), y, v.z()));
        }
        return new FouleGraphe(List.copyOf(voies));
    }

    /** What was read in the city these raw ways belong to, or null for another city's. */
    @Nullable
    private static JsonObject releve(final FouleGraphe brut)
    {
        try (InputStream in = FoulePortes.class.getResourceAsStream(RESOURCE))
        {
            if (in == null)
            {
                throw new IllegalStateException("missing " + RESOURCE);
            }
            final JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return brut.voies().size() == root.get("voies").getAsInt() && brut.points() == root.get("cases").getAsInt() ? root : null;
        }
        catch (final IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }
}
