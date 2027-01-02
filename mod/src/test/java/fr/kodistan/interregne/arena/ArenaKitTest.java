package fr.kodistan.interregne.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The base kit's file (mod/docs/mode-pvp.md, 4.3 and 7.2): the shipped one reads and gives neither food nor ammunition,
 * a broken one is refused with the faulty field named, an unknown item leaves it out, what wears out becomes unbreakable.
 */
class ArenaKitTest
{
    private static final Predicate<String> ALL = id -> true;
    private static final Set<String> WEARS = Set.of("minecraft:iron_sword", "minecraft:bow", "minecraft:leather_helmet", "minecraft:wooden_sword");

    private static InputStream file(final String id)
    {
        return ArenaKitTest.class.getResourceAsStream("/data/interregne/arene_kit/" + id + ".json");
    }

    private static ArenaKit base() throws IOException
    {
        try (InputStream in = file("base"))
        {
            assertNotNull(in, "data/interregne/arene_kit/base.json is missing");
            return ArenaKit.parse("base", JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject(), ALL, WEARS::contains);
        }
    }

    private static JsonObject json(final String text)
    {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static ArenaKit parse(final String text)
    {
        return ArenaKit.parse("x", json(text), ALL, WEARS::contains);
    }

    private static String one(final String slot)
    {
        return "{\"objets\": [{\"case\": \"" + slot + "\", \"pile\": {\"id\": \"minecraft:bow\"}}]}";
    }

    /** The base kit gives what it gave before the kits came as data: the arena tests count on its iron sword. */
    @Test
    void theBaseKitIsTheOldOne() throws IOException
    {
        final ArenaKit base = base();
        assertTrue(base.active(), base.why());
        assertEquals("minecraft:iron_sword", base.items().getFirst().item());
        assertEquals(0, base.items().getFirst().slot().inventoryIndex());
        assertTrue(base.items().getFirst().unbreakable());
    }

    /** The hearts of the arena are the only healing and food (retours 3), and no weapon needs ammunition (2026-12-11). */
    @Test
    void theBaseKitGivesNeitherFoodNorAmmunition() throws IOException
    {
        for (final ArenaKit.Entry entry : base().items())
        {
            assertFalse(entry.item().endsWith("arrow") || entry.item().startsWith("runes:") || entry.item().equals("minecraft:bread"), entry.item());
        }
    }

    /** The paid kits are gone: the lent builds (data/interregne/arene_build) took their place. */
    @Test
    void thePaidKitsAreGone()
    {
        for (final String id : Set.of("mage_feu", "mage_givre", "paladin", "archere", "voleur", "guerrier"))
        {
            assertNull(file(id), id);
        }
    }

    @Test
    void aKitReads()
    {
        final ArenaKit kit = parse("""
          {"objets": [
             {"case": "barre:0", "pile": {"id": "wizards:staff_fire"}},
             {"case": "sac:26", "pile": {"id": "minecraft:bread", "count": 4}},
             {"case": "tete", "pile": {"id": "wizards:fire_robe_head"}},
             {"case": "main_gauche", "pile": {"id": "minecraft:shield"}},
             {"case": "accessoire:spell_book", "pile": {"id": "wizards:spell_book/fire"}}
           ]}""");
        assertTrue(kit.active());
        assertEquals(35, kit.items().get(1).slot().inventoryIndex());
        assertEquals(ArenaKit.Where.HEAD, kit.items().get(2).slot().where());
        assertEquals(ArenaKit.Where.OFFHAND, kit.items().get(3).slot().where());
        assertEquals(new ArenaKit.Slot(ArenaKit.Where.ACCESSORY, 0, "spell_book"), kit.items().get(4).slot());
        assertEquals(4, kit.items().get(1).pile().get("count").getAsInt(), "the whole pile is kept for the item codec");
    }

    @Test
    void aMissingFieldIsRefusedByName()
    {
        final IllegalArgumentException noItems = assertThrows(IllegalArgumentException.class, () -> parse("{\"objets\": []}"));
        assertTrue(noItems.getMessage().contains("objets"), noItems.getMessage());
        final IllegalArgumentException noId = assertThrows(IllegalArgumentException.class,
          () -> parse("{\"objets\": [{\"case\": \"barre:0\", \"pile\": {}}]}"));
        assertTrue(noId.getMessage().contains("id"), noId.getMessage());
    }

    @Test
    void wrongValuesAreRefused()
    {
        assertThrows(IllegalArgumentException.class, () -> parse(one("barre:9")), "hotbar slot out of range");
        assertThrows(IllegalArgumentException.class, () -> parse(one("sac:27")), "bag slot out of range");
        assertThrows(IllegalArgumentException.class, () -> parse(one("chapeau")), "unknown slot");
        assertThrows(IllegalArgumentException.class, () -> parse(one("accessoire:")), "accessory without a slot name");
        assertThrows(IllegalArgumentException.class, () -> parse("""
          {"objets": [
            {"case": "barre:0", "pile": {"id": "minecraft:bow"}}, {"case": "barre:0", "pile": {"id": "minecraft:arrow"}}]}"""), "same slot twice");
    }

    @Test
    void anUnknownItemTakesTheKitOut()
    {
        final ArenaKit kit = ArenaKit.parse("base", json("""
          {"objets": [{"case": "barre:0", "pile": {"id": "wizards:staff_fire"}}, {"case": "barre:1", "pile": {"id": "minecraft:bread"}}]}"""),
          id -> !id.startsWith("wizards:"), id -> false);
        assertFalse(kit.active());
        assertTrue(kit.why().contains("wizards:staff_fire"), kit.why());
    }

    @Test
    void whatWearsOutBecomesUnbreakable()
    {
        final ArenaKit kit = parse("""
          {"objets": [
            {"case": "barre:0", "pile": {"id": "minecraft:wooden_sword"}}, {"case": "barre:1", "pile": {"id": "minecraft:bread"}}]}""");
        assertTrue(kit.items().get(0).unbreakable());
        assertFalse(kit.items().get(1).unbreakable());
    }
}
