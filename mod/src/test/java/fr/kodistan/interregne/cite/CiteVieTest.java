package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.foule.FouleMode;
import fr.kodistan.interregne.cite.palais.GardesPalais;
import fr.kodistan.interregne.cite.shop.Figurants;
import fr.kodistan.interregne.cite.shop.Vendors;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The city is inhabited, and only once: a plot is never drawn by two structures (the casino and the archery range once had two
 * each, so two croupiers and two master archers stood in them), every vendor has its own skin, and the crowd is placed on distinct
 * cells under distinct keys.
 */
class CiteVieTest
{
    private static final CitePlan    PLAN    = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    @Test
    void onePlotOneStructure()
    {
        final List<String> doubled = new ArrayList<>();
        for (final CitePlan.Element e : PLAN.elements)
        {
            final List<String> structures = CiteRegistry.get().structuresFor(e);
            if (structures.size() > 1)
            {
                doubled.add(e.id() + " " + structures);
            }
        }
        assertTrue(doubled.isEmpty(), "plots drawn by several structures: " + doubled);
    }

    @Test
    void everyVendorHasItsSkinAndEveryFigurantItsLines()
    {
        final List<String> problems = new ArrayList<>();
        for (final String id : Vendors.IDS)
        {
            // A vendor without its own skin yet wears another's (Vendors.SKIN_ALIASES): that one must exist
            final String skin = Vendors.skin(id);
            // The palace guard is drawn with its own Blockbench model (GardePalaisRenderer), not a player skin
            final String texture = id.equals(GardesPalais.ROLE) ? "/assets/interregne/textures/entity/" + skin + ".png"
                : "/assets/interregne/textures/entity/vendeur/" + skin + ".png";
            if (CiteVieTest.class.getResource(texture) == null)
            {
                problems.add("no skin for " + id + (skin.equals(id) ? "" : " (alias " + skin + ")"));
            }
        }
        for (final var alias : Vendors.SKIN_ALIASES.entrySet())
        {
            if (!Vendors.known(alias.getKey()) || !Vendors.known(alias.getValue()) || Vendors.SKIN_ALIASES.containsKey(alias.getValue()))
            {
                problems.add("skin alias " + alias.getKey() + " -> " + alias.getValue() + " names an unknown vendor or another alias");
            }
        }
        for (final String id : Vendors.STROLLERS)
        {
            assertTrue(Figurants.has(id), "passer-by " + id + " has nothing to say");
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void theCrowdIsPlacedOnceAndApart()
    {
        final Map<String, String> keys = new HashMap<>();
        final Map<String, Integer> pnj = new HashMap<>();
        final Set<String> cells = new HashSet<>();
        final List<String> problems = new ArrayList<>();
        for (final Job job : CiteRegistry.get().allJobs(PLAN))
        {
            final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
            for (final Marker m : canvas.markers())
            {
                final String previous = keys.put(m.key(), job.name());
                if (previous != null)
                {
                    problems.add("key " + m.key() + " in " + previous + " and " + job.name());
                }
                if (m.kind() == Marker.Kind.PNJ)
                {
                    pnj.merge(m.id(), 1, Integer::sum);
                    if (!Vendors.known(m.id()))
                    {
                        problems.add("unknown vendor " + m.id() + " in " + job.name());
                    }
                    if (!cells.add(m.x() + "," + m.y() + "," + m.z()))
                    {
                        problems.add("two figures on " + m.x() + "," + m.y() + "," + m.z() + " (" + m.key() + ")");
                    }
                }
            }
        }
        System.out.println("VIE " + pnj);
        assertTrue(pnj.getOrDefault("croupier", 0) == 1, "one croupier, found " + pnj.get("croupier"));
        assertTrue(pnj.getOrDefault("maitre_archer", 0) == 1, "one master archer, found " + pnj.get("maitre_archer"));
        assertTrue(pnj.getOrDefault("crieur_marche", 0) >= 1, "a town crier in the market");
        assertTrue(pnj.getOrDefault("garde_imperial", 0) >= 10, "guards: " + pnj.get("garde_imperial"));
        // The squares, terraces and buildings still put passers-by as entities, standing where they were put: the crowd
        // that walks the streets is no entity any more (cite/foule, FouleVoiesTest counts it), the measuring switch
        // (FouleMode) aside, which makes them stroll again
        int strollers = 0;
        for (final String id : Vendors.STROLLERS)
        {
            strollers += pnj.getOrDefault(id, 0);
        }
        assertTrue(strollers >= 40, "passers-by: " + strollers);
        assertTrue(FouleMode.entites() == !Vendors.WALKERS.isEmpty(), "a passer-by entity strolls although the crowd walks on the clients: " + Vendors.WALKERS);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }
}
