package fr.kodistan.interregne.cite.eglise;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.ShapeFix;
import fr.kodistan.interregne.cite.shop.Vendors;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the church must hold, beyond the shared checks of CiteStructuresTest: the four gates (the arena of the day and
 * three dungeons), each with the surface of its own portal, the portal keeper in the hall, the bell tower's height, and the files the blocks need.
 */
class EgliseBuildTest
{
    private static final CitePlan PLAN = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);

    private static MemoryCanvas church()
    {
        final CiteRegistry.Job job = CiteRegistry.get().allJobs(PLAN).stream().filter(j -> j.structure().id().equals(Eglise.CATHEDRALE) && j.element() != null)
          .findFirst().orElseThrow();
        final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
        ShapeFix.apply(canvas);
        return canvas;
    }

    @Test
    void theHallHasFourGatesTheArenaOfTheDayAndThreeDungeons()
    {
        final MemoryCanvas canvas = church();
        final Set<Integer> seen = new HashSet<>();
        final int[] cells = new int[PortalDefs.COUNT];
        canvas.forEach((x, y, z, s) -> {
            if (s.getBlock() instanceof PortalBlock)
            {
                final int index = s.getValue(PortalBlock.PORTAIL);
                seen.add(index);
                cells[index]++;
            }
        });
        assertEquals(Set.of(0, 7, 8, 9), seen, "the indexes of the portals present, kept from the worlds already generated");
        assertEquals(42, cells[0], "the arena's surface is the main gate, 7 wide and 6 high");
        for (final int i : new int[] {7, 8, 9})
        {
            assertEquals(15, cells[i], "the surface of dungeon portal " + i + " is 3 wide and 5 high");
            assertTrue(PortalDefs.byIndex(i).dungeon());
        }
        for (int i = 1; i <= 6; i++)
        {
            assertTrue(PortalDefs.retired(i) && PortalDefs.byIndex(i) == null, "index " + i + " is a withdrawn arena");
        }
    }

    @Test
    void thePortalKeeperStandsInTheHallOnSolidGround()
    {
        final MemoryCanvas canvas = church();
        final List<Marker> keepers = canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.PNJ && m.id().equals(PortalService.KEEPER)).toList();
        assertEquals(1, keepers.size());
        assertTrue(Vendors.known(PortalService.KEEPER), "the keeper's id is one of the frozen vendor ids");
        final Marker m = keepers.get(0);
        assertTrue(canvas.get(m.x(), m.y() - 1, m.z()).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty() == false,
          "nothing under the keeper's feet");
        assertTrue(canvas.get(m.x(), m.y(), m.z()).isAir() && canvas.get(m.x(), m.y() + 1, m.z()).isAir(), "no room for the keeper");
    }

    @Test
    void theTowerIsTheTallestLandmarkAfterThePalace()
    {
        final MemoryCanvas canvas = church();
        final int[] b = canvas.bounds();
        final int height = b[4] - 84;
        assertTrue(height >= 60 && height <= 72, "the bell tower rises " + height + " blocks above the floor");
        // The tower's clocks: the giant dial on each of the four faces, and the block of the hands turned by the game time
        // (left out on the north face, where the nave's roof stands in its cell)
        final int[] counts = new int[3];
        final java.util.Set<net.minecraft.core.Direction> dials = java.util.EnumSet.noneOf(net.minecraft.core.Direction.class);
        final java.util.Set<net.minecraft.core.Direction> hands = java.util.EnumSet.noneOf(net.minecraft.core.Direction.class);
        canvas.forEach((x, y, z, s) -> {
            final String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (s.getBlock() instanceof fr.kodistan.interregne.cite.kit.GeantBlock g && g.piece().equals("cadran_clocher"))
            {
                dials.add(s.getValue(fr.kodistan.interregne.cite.kit.GeantBlock.FACING));
            }
            else if (path.equals(HorlogeBlock.CLOCHER))
            {
                counts[0]++;
                hands.add(s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING));
            }
            else if (path.startsWith("vitrail_"))
            {
                counts[1]++;
            }
            else if (s.getBlock() == net.minecraft.world.level.block.Blocks.BELL)
            {
                counts[2]++;
            }
        });
        if (fr.kodistan.interregne.cite.build.Geant.exportee("cadran_clocher"))
        {
            assertEquals(4, dials.size(), "one giant dial per side: " + dials);
        }
        assertTrue(counts[0] >= 3 && counts[0] == hands.size(), "one block of hands per dial, north aside: " + hands);
        assertTrue(counts[1] > 150, "the stained glass is there: " + counts[1]);
        assertTrue(counts[2] >= 3, "bells in the belfry: " + counts[2]);
    }

    @Test
    void theBoardIsNoLongerOnThePlan()
    {
        // Withdrawn for now (Duncan, 2026-12-03): the block and its screen stay registered, but no element builds the board
        assertTrue(CiteRegistry.get().allJobs(PLAN).stream().noneMatch(j -> j.structure().id().equals(Eglise.TABLEAU_GROUPES) && j.element() != null),
          "no plan element builds the group board");
        assertNull(PLAN.element(Eglise.TABLEAU_GROUPES), "the group board is out of plan.json");
    }

    // --- the files the blocks need -------------------------------------------------------------------------------

    private static JsonObject json(final String path)
    {
        try (InputStream in = EgliseBuildTest.class.getResourceAsStream("/" + path))
        {
            assertNotNull(in, "missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void everyChurchBlockHasItsBlockstateModelTextureLootAndName()
    {
        final List<String> ids = List.of("portail_surface", "pierre_runique", "vitrail_bleu", "vitrail_rouge", "vitrail_or", "vitrail_vert", "vitrail_violet",
          "cadran_horloge", "tableau_groupes");
        final JsonObject fr = json("assets/interregne/lang/fr_fr.json");
        final List<String> problems = new ArrayList<>();
        for (final String id : ids)
        {
            final JsonObject state = json("assets/interregne/blockstates/" + id + ".json");
            for (final var variant : state.getAsJsonObject("variants").entrySet())
            {
                final String model = variant.getValue().getAsJsonObject().get("model").getAsString();
                final JsonObject m = json("assets/interregne/models/" + model.substring(model.indexOf(':') + 1) + ".json");
                for (final var tex : m.getAsJsonObject("textures").entrySet())
                {
                    final String t = tex.getValue().getAsString();
                    if (t.startsWith("interregne:") && EgliseBuildTest.class.getResource("/assets/interregne/textures/" + t.substring(11) + ".png") == null)
                    {
                        problems.add(id + ": texture " + t + " is missing");
                    }
                }
            }
            if (EgliseBuildTest.class.getResource("/assets/interregne/models/item/" + id + ".json") == null)
            {
                problems.add(id + ": no item model");
            }
            if (!id.equals("portail_surface") && EgliseBuildTest.class.getResource("/data/interregne/loot_table/blocks/" + id + ".json") == null)
            {
                problems.add(id + ": no loot table");
            }
            if (!fr.has("block.interregne." + id))
            {
                problems.add(id + ": no French name");
            }
        }
        if (fr.has("itemGroup.interregne.cite_eglise"))
        {
            problems.add("the church tab is merged into « Cité impériale » (cite_kit): its name has no use left");
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void thePortalBlockStateHasAVariantForEveryPortalAndAxis()
    {
        final JsonObject variants = json("assets/interregne/blockstates/portail_surface.json").getAsJsonObject("variants");
        for (final String axis : new String[] {"x", "z"})
        {
            for (int i = 0; i < PortalDefs.COUNT; i++)
            {
                assertTrue(variants.has("axis=" + axis + ",portail=" + i), "no variant for axis " + axis + ", portal " + i);
            }
        }
        assertEquals(PortalDefs.COUNT * 2, variants.size());
    }
}
