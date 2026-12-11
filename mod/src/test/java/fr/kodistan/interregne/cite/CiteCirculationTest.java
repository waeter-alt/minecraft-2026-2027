package fr.kodistan.interregne.cite;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.build.ClearanceCanvas;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The logical plan as the generator reads it (conception B1 §1.2): paths in place of the roads they replace, the gutter in
 * place of the south canal, moved plots, façades, and no building turned by the change of roads. No world, no build.
 */
class CiteCirculationTest
{
    private static final String DIR = CitePlan.RESOURCE.substring(0, CitePlan.RESOURCE.lastIndexOf('/') + 1);

    private final CitePlan   plan   = CitePlan.load();
    private final CitePlan   before = withoutCirculation();
    private final JsonObject json   = json(DIR + CitePlan.CIRCULATION);

    @Test
    void theLogicalPlanIsListedAndApplied()
    {
        assertTrue(plan.annexes.contains(CitePlan.CIRCULATION));
        assertNotNull(plan.circulation, "plan-circulation.json listed but not applied");
        assertEquals("rigole", plan.circulation.variant);
        assertTrue(plan.circulation.unknown.isEmpty(), "batiments names unknown elements: " + plan.circulation.unknown);
    }

    @Test
    void pathsReplaceTheirRoads()
    {
        final Set<String> roads = names(plan.roads);
        for (final String replaced : List.of("Grand-rue sud", "Rue diagonale SO", "Rue diagonale SE", "Sentier du puits", "Sentier du kiosque",
          "Sentier du pigeonnier", "Sentier de la tonnelle ouest", "Sentier de la tonnelle est"))
        {
            assertTrue(names(before.roads).contains(replaced), "the plan had no road " + replaced);
            assertFalse(roads.contains(replaced), replaced + " is still a road");
        }
        final List<String> paved = new ArrayList<>();
        int stairs = 0;
        int lanes = 0;
        for (final JsonElement e : json.getAsJsonArray("chemins"))
        {
            final JsonObject o = e.getAsJsonObject();
            if (o.has("escalier") && o.get("escalier").getAsBoolean())
            {
                stairs++;
            }
            else if (o.has("ref"))
            {
                lanes++;
            }
            else
            {
                paved.add(o.get("id").getAsString());
            }
        }
        assertEquals(37, plan.circulation.paths.size());
        assertEquals(2, stairs);
        assertEquals(3, lanes);
        assertEquals(32, paved.size());
        for (final String id : paved)
        {
            assertTrue(roads.contains(id), "path " + id + " is not a road");
        }
        for (final String kept : List.of("volee_ouest", "volee_est", "ruelle_bazar", "ruelle_bijouterie", "ruelle_enchanteur"))
        {
            assertFalse(roads.contains(kept), kept + " must not be paved as a road");
            assertNotNull(plan.circulation.path(kept), kept + " is kept for the mask");
        }
        assertEquals(before.roads.size() - 8 + 32, plan.roads.size(), "roads: 8 replaced, 32 paths added");
        assertEquals(names(before.roads), names(plan.circulation.originalRoads), "original roads kept for the export");
    }

    @Test
    void theGutterReplacesTheSouthCanal()
    {
        assertTrue(names(before.canals).contains("Canal sud"));
        assertFalse(names(plan.canals).contains("Canal sud"), "Canal sud is still dug");
        final Line gutter = plan.canals.stream().filter(l -> l.name().equals("Rigole sud")).findFirst().orElseThrow();
        assertEquals(1, gutter.width());
        assertEquals(7.5, gutter.points()[0][0]);
        assertEquals(Set.of("Rigole sud"), plan.circulation.gutters);
        assertEquals(before.canals.size(), plan.canals.size());
    }

    @Test
    void movedPlotsHaveTheirNewShapeAndHeight()
    {
        final JsonObject buildings = json.getAsJsonObject("batiments");
        int moves = 0;
        int nulls = 0;
        for (final Map.Entry<String, JsonElement> entry : buildings.entrySet())
        {
            final JsonElement move = entry.getValue().getAsJsonObject().get("deplace");
            if (move == null || !move.isJsonObject())
            {
                nulls += move != null && move.isJsonNull() ? 1 : 0;
                continue;
            }
            moves++;
            final JsonObject m = move.getAsJsonObject();
            final Element e = plan.element(entry.getKey());
            assertNotNull(e, entry.getKey());
            assertEquals(m.get("y").getAsInt(), e.y(), entry.getKey() + " y");
            assertEquals(m.get("y").getAsInt(), e.data().get("y").getAsInt(), entry.getKey() + " data().y");
            assertArrayEquals(CitePlan.shape(m).bounds(), e.shape().bounds(), 1e-9, entry.getKey() + " plot");
            assertArrayEquals(CitePlan.shape(m).bounds(), CitePlan.shape(e.data()).bounds(), 1e-9, entry.getKey() + " data() plot");
            for (final String key : new String[] {"rect", "circle", "poly"})
            {
                assertEquals(m.has(key), e.data().has(key), entry.getKey() + " data() keeps an old " + key);
            }
        }
        assertEquals(14, moves);
        assertEquals(14, plan.circulation.moved.size());
        // 24 in the conception, 23 since the group board left the plan (T1). Cité 80 %: the row left the plan, its null move
        // taken over by the m3 house on its footprint (maisons_a_colombages_ancienne_rangee). B2a: one more, the fountain's
        // stalls (etals_de_la_fontaine). cite-retouches-1: one more, the Entrepôts de la Couronne on the front of the archery lot
        assertEquals(25, nulls, "the plan loads in spite of the null moves");
    }

    @Test
    void everyFacadeIsTheEntrance()
    {
        int facades = 0;
        for (final Map.Entry<String, String> f : plan.circulation.facades.entrySet())
        {
            final Direction side = CiteCirculation.cardinal(f.getValue());
            assertNotNull(side, f.getKey() + ": façade " + f.getValue());
            final Element e = plan.element(f.getKey());
            assertEquals(side, Site.entrance(plan, e), f.getKey() + " faces " + f.getValue());
            facades++;
        }
        // 19 in the conception, 18 since the group board left the plan (T1), 19 with the Entrepôts de la Couronne (cite-retouches-1)
        assertEquals(19, facades);
        // Off-centre doors keep their place: the auction house and the casino open 6 blocks from the middle of their side
        assertTrue(plan.element("hotel_des_ventes").entree().isJsonArray());
        assertTrue(plan.element("casino").entree().isJsonArray());
    }

    @Test
    void noImplicitOrientationChanges()
    {
        int implicit = 0;
        for (final Element old : before.elements)
        {
            if (old.entree() != null && !old.entree().isJsonNull())
            {
                continue;
            }
            if (plan.circulation.facades.containsKey(old.id()) || plan.circulation.moved.contains(old.id()))
            {
                continue;
            }
            implicit++;
            final Element now = plan.element(old.id());
            assertNotNull(now, old.id());
            assertEquals(Site.entrance(before, old), Site.entrance(plan, now), old.id() + " turned when the roads changed");
            assertEquals(CiteCirculation.french(Site.entrance(before, old)), plan.circulation.frozen.get(old.id()), old.id() + " frozen");
        }
        assertTrue(implicit > 0);
        assertEquals(implicit, plan.circulation.frozen.size());
    }

    @Test
    void lotsKeepTheirRawFacade()
    {
        // B2a: the crescent's arc carries no stall any more, the eight stalls stand around the fountain, counters toward it
        assertTrue(plan.circulation.lotsOf("etals_du_marche").isEmpty());
        final var stalls = plan.circulation.lotsOf("etals_de_la_fontaine");
        assertEquals(8, stalls.size());
        assertEquals("vers la fontaine", stalls.get(0).facade());
        assertNotNull(stalls.get(0).door());
        // Cité 80 %: the m3 house stands alone on the footprint of the row removed on 2026-12-07, its door to the west
        assertNotNull(plan.element("maisons_a_colombages_ancienne_rangee"));
        assertEquals(1, plan.circulation.lotsOf("maisons_a_colombages_ancienne_rangee").size());
        assertEquals("ouest", plan.circulation.lotsOf("maisons_a_colombages_ancienne_rangee").get(0).facade());
        assertEquals("m3", plan.circulation.lotsOf("maisons_a_colombages_ancienne_rangee").get(0).id());
        assertEquals(new CiteCirculation.Door(44.5, 12, "nord", "parvis_hdv"), plan.circulation.doors.get("hotel_des_ventes"));
    }

    @Test
    void theMaskReservesPathsSquaresBridgesAndForecourts()
    {
        final CiteClearance mask = plan.clearance();
        assertEquals(CiteClearance.Kind.CHEMIN, mask.kind(0, 100), "axe sud");
        assertEquals(CiteClearance.Kind.CHEMIN, mask.kind(-9, -60), "volée ouest");
        assertEquals(CiteClearance.Kind.PONT, mask.kind(7, 90), "pont-dalle de la bijouterie");
        assertEquals(CiteClearance.Kind.PARVIS, mask.kind(-6, 66), "parvis de la forge");
        assertEquals(CiteClearance.Kind.PALIER, mask.kind(-10, -100), "palier A ouest");
        assertEquals(CiteClearance.Kind.PLACE, mask.kind(-20, 20), "parvis du casino");
        assertFalse(mask.reserved(0, 0), "the fountain itself stays free for the fountain");
        assertFalse(mask.reserved(300, 300));
        assertTrue(mask.reservedNear(0, 108, 3), "near the axis");
    }

    @Test
    void theNetRefusesSolidBlocksOnReservedCellsOnly()
    {
        final CitePlan own = CitePlan.load();
        final CiteTerrain terrain = new CiteTerrain(own);
        final MemoryCanvas canvas = new MemoryCanvas();
        final ClearanceCanvas net = new ClearanceCanvas(canvas, own.clearance(), terrain::ground, "test");
        final int g = terrain.ground(0, 100);
        net.set(0, g + 1, 100, Blocks.OAK_LEAVES.defaultBlockState());
        net.set(0, g + 1, 100, Blocks.AIR.defaultBlockState());
        net.set(0, g, 100, Blocks.COBBLESTONE.defaultBlockState());
        net.set(300, terrain.ground(300, 300) + 1, 300, Blocks.OAK_LEAVES.defaultBlockState());
        assertEquals(1, own.clearance().refused());
        assertTrue(canvas.get(0, g + 1, 100).isAir());
        assertTrue(canvas.drawn(0, g + 1, 100), "air goes through");
        assertTrue(canvas.get(0, g, 100).is(Blocks.COBBLESTONE), "the ground itself is not decoration");
        assertTrue(canvas.get(300, terrain.ground(300, 300) + 1, 300).is(Blocks.OAK_LEAVES));
    }

    @Test
    void applyingTwiceIsRefused()
    {
        final CitePlan p = withoutCirculation();
        assertNull(p.circulation);
        p.applyCirculation(json, "rigole");
        try
        {
            p.applyCirculation(json, "rigole");
        }
        catch (final IllegalStateException expected)
        {
            return;
        }
        throw new AssertionError("the logical plan was applied twice");
    }

    private static Set<String> names(final List<Line> lines)
    {
        return lines.stream().map(Line::name).collect(Collectors.toSet());
    }

    /** The plan with every annex but the logical plan: the city as it was before B1. */
    static CitePlan withoutCirculation()
    {
        final CitePlan p = CitePlan.parse(json(CitePlan.RESOURCE));
        for (final String annex : p.annexes)
        {
            if (!annex.equals(CitePlan.CIRCULATION) && CitePlan.class.getResource(DIR + annex) != null)
            {
                CitePlan.addAnnex(p, json(DIR + annex));
            }
        }
        return p;
    }

    static JsonObject json(final String path)
    {
        try (InputStream in = CitePlan.class.getResourceAsStream(path))
        {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (final java.io.IOException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
