package fr.kodistan.interregne.ecurie;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ldtteam.structurize.api.RotationMirror;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the player's horses stand in the city's stables, one place per rank (index of the horses of {@link EcurieData}),
 * and where a horse is let out. Written by tools/gen_ecurie_blueprints.py in {@code data/interregne/ecurie_ancres.json},
 * in blocks from the hut block's corner, in the frame of the plan (stables facing north), the same at every level: a rank
 * only exists from {@link Ecuries#niveauPlace}. {@link #monde} turns and mirrors it like the posed hut.
 * Read from the jar, not through a server's resources: the client and the unit tests use it too.
 */
public final class EcurieAncres
{
    private static final String FILE = "/data/interregne/ecurie_ancres.json";

    /** A place: its rank, the box of the plan it is in, the level that opens it, the horse's feet and its yaw (MC degrees). */
    public record Ancre(int rang, String box, int niveau, Vec3 pos, float lacet)
    {
    }

    /** A place in the world. */
    public record Pose(Vec3 pos, float lacet)
    {
    }

    private record Fichier(List<Ancre> rangs, Ancre sortie)
    {
    }

    private static Fichier fichier;

    private EcurieAncres()
    {
    }

    /** The places, rank 0 first; empty if the file cannot be read. */
    public static List<Ancre> rangs()
    {
        return charge().rangs();
    }

    /** Where a horse is let out: the middle of the forecourt, facing the street; null if the file cannot be read. */
    public static Ancre sortie()
    {
        return charge().sortie();
    }

    /** The place of this rank, null if there is none. */
    public static Ancre rang(final int rang)
    {
        final List<Ancre> rangs = rangs();
        return rang >= 0 && rang < rangs.size() ? rangs.get(rang) : null;
    }

    /**
     * The place in the world for a hut block at {@code hutte} posed with {@code rm}: the same transform as Structurize's
     * (a point at the centre of a cell lands at the centre of the cell {@link RotationMirror#applyToPos(BlockPos)} gives),
     * the yaw turned like the direction it points to.
     */
    public static Pose monde(final BlockPos hutte, final RotationMirror rm, final Ancre ancre)
    {
        final RotationMirror r = rm == null ? RotationMirror.NONE : rm;
        final double yaw = Math.toRadians(ancre.lacet());
        final Vec3 pied = r.applyToPos(ancre.pos());
        final Vec3 devant = r.applyToPos(ancre.pos().add(-Math.sin(yaw), 0, Math.cos(yaw)));
        final Vec3 d = devant.subtract(pied);
        final float lacet = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        return new Pose(pied.add(hutte.getX(), hutte.getY(), hutte.getZ()), lacet);
    }

    private static Fichier lire(final Reader reader)
    {
        final JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        final List<Ancre> rangs = new ArrayList<>();
        for (final JsonElement e : root.getAsJsonArray("rangs"))
        {
            rangs.add(ancre(e.getAsJsonObject()));
        }
        return new Fichier(List.copyOf(rangs), ancre(root.getAsJsonObject("sortie")));
    }

    private static Ancre ancre(final JsonObject o)
    {
        return new Ancre(o.has("rang") ? o.get("rang").getAsInt() : -1, o.has("box") ? o.get("box").getAsString() : "",
          o.has("niveau") ? o.get("niveau").getAsInt() : 0,
          new Vec3(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble()), o.get("lacet").getAsFloat());
    }

    private static synchronized Fichier charge()
    {
        if (fichier == null)
        {
            Fichier lu = new Fichier(List.of(), null);
            try (InputStream in = EcurieAncres.class.getResourceAsStream(FILE))
            {
                if (in == null)
                {
                    throw new IllegalStateException(FILE + " missing");
                }
                lu = lire(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.warn("Écurie : places of the horses unreadable, the boxes stay empty: {}", e.toString());
            }
            fichier = lu;
        }
        return fichier;
    }
}
