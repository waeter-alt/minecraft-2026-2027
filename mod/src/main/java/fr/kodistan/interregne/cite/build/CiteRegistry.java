package fr.kodistan.interregne.cite.build;

import com.google.gson.JsonElement;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.sud.Bati;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which structure builds what. Each work site registers its structures from its own class (one line for it in
 * {@link CiteChantiers}), then ties them to the plan in one of four ways:
 * <ul>
 *   <li>"structure": "&lt;id&gt;" (or a list) on an element of its plan annex: the simplest;</li>
 *   <li>{@link #element}: an element already in plan.json, by its id;</li>
 *   <li>{@link #kind}: every element of a kind that names no structure ("maisons" → the house quarter);</li>
 *   <li>{@link #pass}: no element, the structure works across the whole plan (streets, lamps along the roads…).</li>
 * </ul>
 */
public final class CiteRegistry
{
    public static final String REMPARTS  = "remparts";
    public static final String RUES      = "rues";
    public static final String BATIMENTS = "batiments";
    public static final String DECOR     = "decor";
    /** Layers made of structures, in build order (ramparts first: the streets pave through their passages); "pnj" then brings their markers to life. */
    public static final List<String> LAYERS = List.of(REMPARTS, RUES, BATIMENTS, DECOR);

    public record Registered(String id, String layer, CiteStructure structure)
    {
    }

    /**
     * One structure to build: on an element's plot, or across the plan when element is null.
     */
    public record Job(Registered structure, @Nullable Element element)
    {
        public String name()
        {
            return element == null ? structure.id() : structure.id() + "/" + element.id();
        }

        public Site site(final CitePlan plan, final CiteTerrain terrain, final Canvas root)
        {
            return element == null ? Site.whole(plan, terrain, root, structure.id()) : Site.of(plan, terrain, element, root, structure.id());
        }

        /**
         * Builds the structure in memory, in plan coordinates: a building's plot is cleared above the ground first (what is
         * not drawn becomes air, so a rebuilt plot keeps nothing of the old one), then stair corners and fence links are
         * set. Free decoration draws through a {@link ClearanceCanvas}, which keeps it off the paths of the logical plan.
         * The generator copies the result into the world; the checks read it as it is.
         */
        public MemoryCanvas build(final CitePlan plan, final CiteTerrain terrain)
        {
            final MemoryCanvas canvas = new MemoryCanvas();
            final Canvas target = ClearanceCanvas.FREE_DECOR.contains(structure.id())
              ? new ClearanceCanvas(canvas, plan.clearance(), terrain::ground, name()) : canvas;
            structure.structure().build(site(plan, terrain, target));
            final int clear = structure.structure().clearHeight();
            if (element != null && clear > 0 && structure.layer().equals(BATIMENTS))
            {
                final double[] b = element.shape().bounds();
                for (int x = (int) Math.floor(b[0]); x <= (int) Math.ceil(b[2]); x++)
                {
                    for (int z = (int) Math.floor(b[1]); z <= (int) Math.ceil(b[3]); z++)
                    {
                        if (!element.shape().containsBlock(x, z))
                        {
                            continue;
                        }
                        final int g = terrain.ground(x, z);
                        for (int y = g + 1; y <= g + clear; y++)
                        {
                            if (!canvas.drawn(x, y, z))
                            {
                                canvas.set(x, y, z, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                }
            }
            // The city has no muraille, so WallSpawnGuard does not cover it: only light keeps monsters out from under its roofs
            if (element != null && structure.layer().equals(BATIMENTS))
            {
                Bati.eclairer(canvas, element.shape()::containsBlock, terrain::ground);
            }
            ShapeFix.apply(canvas);
            return canvas;
        }
    }

    @Nullable
    private static CiteRegistry instance;

    private final Map<String, Registered>   structures = new LinkedHashMap<>();
    private final Map<String, List<String>> byElement  = new HashMap<>();
    private final Map<String, String>       byKind     = new HashMap<>();
    private final List<String>              passes     = new ArrayList<>();

    /**
     * The registry with every work site's structures.
     */
    public static synchronized CiteRegistry get()
    {
        if (instance == null)
        {
            final CiteRegistry registry = new CiteRegistry();
            CiteChantiers.registerAll(registry);
            instance = registry;
        }
        return instance;
    }

    public void structure(final String id, final String layer, final CiteStructure structure)
    {
        if (!LAYERS.contains(layer))
        {
            throw new IllegalArgumentException("Unknown city layer " + layer + " for " + id + " (" + LAYERS + ")");
        }
        if (structures.put(id, new Registered(id, layer, structure)) != null)
        {
            throw new IllegalStateException("City structure " + id + " registered twice");
        }
    }

    public void element(final String elementId, final String structureId)
    {
        byElement.computeIfAbsent(elementId, k -> new ArrayList<>()).add(structureId);
    }

    public void kind(final String kind, final String structureId)
    {
        byKind.put(kind, structureId);
    }

    public void pass(final String structureId)
    {
        passes.add(structureId);
    }

    public Collection<Registered> structures()
    {
        return structures.values();
    }

    @Nullable
    public Registered structure(final String id)
    {
        return structures.get(id);
    }

    /**
     * The structures an element names, else those tied to its id, else the one tied to its kind.
     */
    public List<String> structuresFor(final Element element)
    {
        final List<String> named = new ArrayList<>();
        final JsonElement field = element.data().get("structure");
        if (field != null && field.isJsonArray())
        {
            field.getAsJsonArray().forEach(e -> named.add(e.getAsString()));
        }
        else if (field != null)
        {
            named.add(field.getAsString());
        }
        named.addAll(byElement.getOrDefault(element.id(), List.of()));
        if (named.isEmpty() && byKind.containsKey(element.kind()))
        {
            named.add(byKind.get(element.kind()));
        }
        return named;
    }

    /**
     * What a layer builds, passes first, in registration then plan order.
     *
     * @throws IllegalStateException when the plan names a structure nobody registered.
     */
    public List<Job> jobs(final CitePlan plan, final String layer)
    {
        final List<Job> jobs = new ArrayList<>();
        for (final String id : passes)
        {
            final Registered r = require(id, "pass");
            if (r.layer().equals(layer))
            {
                jobs.add(new Job(r, null));
            }
        }
        for (final Element element : plan.elements)
        {
            for (final String id : structuresFor(element))
            {
                final Registered r = require(id, "element " + element.id());
                if (r.layer().equals(layer))
                {
                    jobs.add(new Job(r, element));
                }
            }
        }
        return jobs;
    }

    /**
     * Every job of every layer.
     */
    public List<Job> allJobs(final CitePlan plan)
    {
        final List<Job> all = new ArrayList<>();
        for (final String layer : LAYERS)
        {
            all.addAll(jobs(plan, layer));
        }
        return all;
    }

    private Registered require(final String id, final String where)
    {
        final Registered r = structures.get(id);
        if (r == null)
        {
            throw new IllegalStateException("City structure " + id + " (" + where + ") is not registered: see CiteChantiers");
        }
        return r;
    }
}
