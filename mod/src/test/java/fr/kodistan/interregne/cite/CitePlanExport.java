package fr.kodistan.interregne.cite;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.build.CiteScene;
import fr.kodistan.interregne.cite.build.SceneWalker;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Writes the plan as the generator really builds it to build/cite-plan-effectif/, in the resource layout, so that the
 * controller runs on it (conception B1 §4.1):
 * <pre>python mod/tools/cite_imperiale/check_plan_logique.py --res mod/build/cite-plan-effectif --variante rigole</pre>
 * <ul>
 *   <li>plan.json and its annexes: every element as the generator holds it (moved plot and y, entrance applied), each in
 *   the file it came from; the roads and canals as they were, since the controller applies the paths' "remplace" and the
 *   water variant itself (exporting them applied would count every path twice);</li>
 *   <li>plan-circulation.json: the moves emptied (already in the elements), each door replaced by the door found in the
 *   generated city (a door block, or else an open doorway: a covered threshold in a wall with the open air in front of
 *   it; a bare hut plot keeps its declared point when its edge cell there can be stood on), the "remplace" and water
 *   variants kept. A declared door with neither is written null: the controller then
 *   reports « pas de porte déclarée ». This test only writes: the controller is the proof, so that a missing door does not
 *   break the build while the generator is being fixed.</li>
 * </ul>
 * A door the generator put elsewhere or left out, or a façade turned the wrong way, then fails the controller itself.
 */
class CitePlanExport
{
    private static final String DIR = CitePlan.RESOURCE.substring(0, CitePlan.RESOURCE.lastIndexOf('/') + 1);
    private static final Gson   GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    /** How far from the declared door the generated one is looked for. */
    private static final int    SEARCH = 3;

    @Test
    void exportTheGeneratedPlan() throws IOException
    {
        final CiteScene scene = CiteScene.get();
        final CitePlan plan = scene.plan;
        assertNotNull(plan.circulation, "no logical plan to export");
        final File out = folder();

        final List<String> files = new ArrayList<>();
        files.add("plan.json");
        files.addAll(plan.annexes);
        for (final String name : files)
        {
            if (name.equals(CitePlan.CIRCULATION) || CitePlan.class.getResource(DIR + name) == null)
            {
                continue;
            }
            final JsonObject root = CiteCirculationTest.json(DIR + name);
            if (root.has("elements"))
            {
                final JsonArray elements = new JsonArray();
                for (final JsonElement e : root.getAsJsonArray("elements"))
                {
                    final JsonObject o = e.getAsJsonObject();
                    final String id = o.has("id") ? o.get("id").getAsString() : CitePlan.slug(o.get("name").getAsString());
                    final Element effective = plan.element(id);
                    elements.add(effective == null ? o : effective.data());
                }
                root.add("elements", elements);
            }
            write(new File(out, name), root);
        }

        final JsonObject circulation = CiteCirculationTest.json(DIR + CitePlan.CIRCULATION);
        final List<String> notFound = new ArrayList<>();
        final List<String> shifted = new ArrayList<>();
        for (final Map.Entry<String, JsonElement> entry : circulation.getAsJsonObject("batiments").entrySet())
        {
            final JsonObject b = entry.getValue().getAsJsonObject();
            if (b.has("deplace"))
            {
                b.add("deplace", JsonNull.INSTANCE);
            }
            generatedDoor(scene, entry.getKey(), b, notFound, shifted);
            if (b.has("lots") && !"etals_du_marche".equals(entry.getKey()))
            {
                // A stall has a counter, not a door: its declared side stays
                for (final JsonElement lot : b.getAsJsonArray("lots"))
                {
                    generatedDoor(scene, entry.getKey() + "." + lot.getAsJsonObject().get("id").getAsString(), lot.getAsJsonObject(), notFound, shifted);
                }
            }
        }
        write(new File(out, CitePlan.CIRCULATION), circulation);

        final StringBuilder report = new StringBuilder();
        report.append("Portes déplacées d'après le monde généré (").append(shifted.size()).append(") :\n");
        shifted.forEach(s -> report.append("  ").append(s).append('\n'));
        report.append("Portes déclarées introuvables dans le monde généré, écrites null, que le contrôleur refuse (")
          .append(notFound.size()).append(") :\n");
        notFound.forEach(s -> report.append("  ").append(s).append('\n'));
        Files.writeString(new File(out, "portes.txt").toPath(), report.toString(), StandardCharsets.UTF_8);
        System.out.println(report);
        assertTrue(new File(out, "plan.json").isFile());
    }

    /**
     * Replaces the declared door of a building or lot by the lower half of the nearest door block of the generated city
     * (within {@link #SEARCH} blocks), written on the outer face of that block on the declared side.
     */
    private static void generatedDoor(final CiteScene scene, final String id, final JsonObject b, final List<String> notFound, final List<String> shifted)
    {
        if (!b.has("porte") || !b.get("porte").isJsonArray() || !b.has("facade") || CiteCirculation.cardinal(b.get("facade").getAsString()) == null)
        {
            return;
        }
        final Direction side = CiteCirculation.cardinal(b.get("facade").getAsString());
        final JsonArray p = b.getAsJsonArray("porte");
        final double px = p.get(0).getAsDouble();
        final double pz = p.get(1).getAsDouble();
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = (int) Math.floor(px) - SEARCH; x <= (int) Math.floor(px) + SEARCH; x++)
        {
            for (int z = (int) Math.floor(pz) - SEARCH; z <= (int) Math.floor(pz) + SEARCH; z++)
            {
                final int g = scene.terrain.ground(x, z);
                for (int y = g - 6; y <= g + 12; y++)
                {
                    final BlockState s = scene.drawnState(x, y, z);
                    if (s == null || !(s.getBlock() instanceof DoorBlock) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER)
                    {
                        continue;
                    }
                    final double d = Math.hypot(x + 0.5 - px, z + 0.5 - pz);
                    if (d < bestDistance)
                    {
                        bestDistance = d;
                        best = new int[] {x, z};
                    }
                }
            }
        }
        String kind = "porte";
        final Element plot = scene.plan.element(id);
        if (best == null && plot != null && "parcelle".equals(plot.kind()))
        {
            // A bare hut plot (the generator leaves it empty, the hut is posed in game): no door block, its entrance is the
            // edge cell at the declared point, kept when a body can stand there (as CiteDoorsTest checks it)
            best = bareEdge(scene, side, px, pz, plot.y());
            kind = "bord de parcelle nue";
        }
        if (best == null)
        {
            best = doorway(scene, side, px, pz);
            kind = "ouverture";
        }
        if (best == null)
        {
            b.add("porte", JsonNull.INSTANCE);
            b.addProperty("porte_generee", false);
            notFound.add(id + " " + px + " " + pz);
            return;
        }
        final boolean bare = kind.startsWith("bord");
        final double x = bare ? px : switch (side)
        {
            case WEST -> best[0];
            case EAST -> best[0] + 1;
            default -> best[0] + 0.5;
        };
        final double z = bare ? pz : switch (side)
        {
            case NORTH -> best[1];
            case SOUTH -> best[1] + 1;
            default -> best[1] + 0.5;
        };
        final JsonArray door = new JsonArray();
        door.add(x);
        door.add(z);
        b.add("porte", door);
        b.addProperty("porte_generee", kind);
        if (Math.abs(x - px) > 1e-9 || Math.abs(z - pz) > 1e-9 || !kind.equals("porte"))
        {
            shifted.add(id + " " + px + " " + pz + " -> " + x + " " + z + (kind.equals("porte") ? "" : " (" + kind + ")"));
        }
    }

    /** The plot cell just inside the declared point (CiteDoorsTest.edgeCell), when a body can stand on it; else null. */
    private static int[] bareEdge(final CiteScene scene, final Direction side, final double px, final double pz, final int y)
    {
        final int x = side == Direction.EAST ? (int) Math.ceil(px) - 1 : (int) Math.floor(px);
        final int z = side == Direction.SOUTH ? (int) Math.ceil(pz) - 1 : (int) Math.floor(pz);
        return new SceneWalker(scene).stand(x, z, y + 1, 6) == null ? null : new int[] {x, z};
    }

    /**
     * The nearest open doorway (within {@link #SEARCH} blocks) of a façade facing {@code side}: a threshold a body stands in,
     * under a lintel or a roof (within 4 blocks above the head), with a jamb beside it (within 2 blocks along the façade),
     * the open air in front (nothing above within the same 4 blocks) and a covered cell behind. Null when there is none.
     */
    private static int[] doorway(final CiteScene scene, final Direction side, final double px, final double pz)
    {
        final SceneWalker walker = new SceneWalker(scene);
        final int ox = side.getStepX();
        final int oz = side.getStepZ();
        final int lx = oz;
        final int lz = ox;
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = (int) Math.floor(px) - SEARCH; x <= (int) Math.floor(px) + SEARCH; x++)
        {
            for (int z = (int) Math.floor(pz) - SEARCH; z <= (int) Math.floor(pz) + SEARCH; z++)
            {
                final double d = Math.hypot(x + 0.5 - px, z + 0.5 - pz);
                if (d >= bestDistance)
                {
                    continue;
                }
                final int g = scene.terrain.ground(x, z);
                for (int y = g - 6; y <= g + 12; y++)
                {
                    if (walker.standable(x, y, z) && covered(walker, x, y, z)
                          && walker.standable(x + ox, y, z + oz) && !covered(walker, x + ox, y, z + oz)
                          && walker.standable(x - ox, y, z - oz) && covered(walker, x - ox, y, z - oz)
                          && jamb(walker, x, y, z, lx, lz))
                    {
                        bestDistance = d;
                        best = new int[] {x, z};
                        break;
                    }
                }
            }
        }
        return best;
    }

    private static boolean covered(final SceneWalker walker, final int x, final int y, final int z)
    {
        for (int dy = 2; dy <= 5; dy++)
        {
            if (walker.collision(x, y + dy, z) > 0)
            {
                return true;
            }
        }
        return false;
    }

    private static boolean jamb(final SceneWalker walker, final int x, final int y, final int z, final int lx, final int lz)
    {
        for (int k = 1; k <= 2; k++)
        {
            for (final int sign : new int[] {1, -1})
            {
                if (walker.collision(x + sign * k * lx, y + 1, z + sign * k * lz) > 0)
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static void write(final File file, final JsonObject root) throws IOException
    {
        Files.writeString(file.toPath(), GSON.toJson(root), StandardCharsets.UTF_8);
    }

    /** build/cite-plan-effectif, created. */
    private static File folder()
    {
        File build = new File(CitePlanExport.class.getProtectionDomain().getCodeSource().getLocation().getPath());
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build, "no build folder above the test classes");
        final File dir = new File(build, "cite-plan-effectif");
        dir.mkdirs();
        return dir;
    }
}
