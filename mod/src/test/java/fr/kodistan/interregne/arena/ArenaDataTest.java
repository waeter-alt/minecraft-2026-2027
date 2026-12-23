package fr.kodistan.interregne.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The arena files: the seven shipped ones read, a broken one is refused with the faulty field named.
 */
class ArenaDataTest
{
    private static final List<String> ARENAS = List.of("croissant", "feu", "jungle", "piege", "abysses", "tenebres", "portes");

    private static JsonObject file(final String id) throws IOException
    {
        try (InputStream in = ArenaDataTest.class.getResourceAsStream("/data/interregne/arene/" + id + ".json"))
        {
            assertNotNull(in, "data/interregne/arene/" + id + ".json is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theSevenShippedArenasRead() throws IOException
    {
        for (final String id : ARENAS)
        {
            final ArenaDefinition arena = ArenaDefinition.parse(id, file(id));
            assertEquals("interregne:arene_" + id, arena.dimension().toString());
            assertEquals(1, arena.layers().size(), id + ": one structure, the current export");
            assertTrue(arena.box().isInside(arena.layers().getFirst().origin()), id + ": the box holds the structure");
            assertTrue(arena.box().minY() >= 0 && arena.box().maxY() < 384, id + ": the box fits the dimension height");
            // No ground under the floating jungle, nor under the Croissant: its own snow floor has crevasses that must stay open
            final boolean noGround = id.equals("jungle") || id.equals("croissant");
            assertEquals(noGround ? null : 86, arena.ground(), id + ": the ground of Arene Semaine, except under the jungle and the Croissant");
        }
    }

    /** The dead keep a hitbox: waiting in the box, they would stop the shots and hooks going through there. */
    @Test
    void theDeadWaitOutsideThePlayingSpace() throws IOException
    {
        for (final String id : ARENAS)
        {
            final ArenaDefinition arena = ArenaDefinition.parse(id, file(id));
            final BlockPos view = arena.deathViewOrDefault();
            assertFalse(arena.box().isInside(view), id + ": death view " + view + " in the box");
            assertTrue(view.getY() + 2 < 384, id + ": death view " + view + " above the dimension");
        }
    }

    @Test
    void theSevenArenasOpen() throws IOException
    {
        for (final String id : ARENAS)
        {
            final ArenaDefinition arena = ArenaDefinition.parse(id, file(id));
            assertTrue(arena.openable(), id);
            assertEquals(4, arena.counters().size(), id + ": a counter on each balcony");
            assertEquals(90, arena.spawns().getFirst().angle(), id + ": the east spawn looks west, into the arena");
        }
        final ArenaDefinition portes = ArenaDefinition.parse("portes", file("portes"));
        assertEquals(10, portes.pedestals().size());
        assertEquals(ArenaDefinition.Kind.OUVERTE, portes.kind());
        // The east balcony, high above the arena floor (Y86)
        assertEquals(new BlockPos(48, 98, 0), portes.spawns().getFirst().pos());
    }

    @Test
    void aMissingFieldIsRefusedByName() throws IOException
    {
        final JsonObject json = file("portes");
        json.remove("boite");
        final IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> ArenaDefinition.parse("portes", json));
        assertTrue(error.getMessage().contains("boite"), error.getMessage());
    }

    @Test
    void activeMustBeWritten() throws IOException
    {
        final JsonObject json = file("portes");
        json.remove("active");
        final IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> ArenaDefinition.parse("portes", json));
        assertTrue(error.getMessage().contains("active"), error.getMessage());
    }

    @Test
    void badValuesAreRefused() throws IOException
    {
        final JsonObject wrongType = file("portes");
        wrongType.addProperty("type", "fermée");
        assertThrows(IllegalArgumentException.class, () -> ArenaDefinition.parse("portes", wrongType));

        final JsonObject wrongPedestal = file("portes");
        wrongPedestal.getAsJsonArray("socles").get(0).getAsJsonObject().addProperty("type", "cristal_moyen");
        assertThrows(IllegalArgumentException.class, () -> ArenaDefinition.parse("portes", wrongPedestal));

        final JsonObject shortPos = file("portes");
        shortPos.getAsJsonArray("apparitions").get(0).getAsJsonObject().add("pos", JsonParser.parseString("[45, 87]"));
        assertThrows(IllegalArgumentException.class, () -> ArenaDefinition.parse("portes", shortPos));
    }

    @Test
    void anActiveArenaWithoutFourSpawnsDoesNotOpen() throws IOException
    {
        final JsonObject json = file("portes");
        json.getAsJsonArray("apparitions").remove(3);
        final ArenaDefinition arena = ArenaDefinition.parse("portes", json);
        assertTrue(arena.active());
        assertFalse(arena.openable());
    }
}
