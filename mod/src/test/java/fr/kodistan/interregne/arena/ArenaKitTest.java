package fr.kodistan.interregne.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The kit files (mod/docs/mode-pvp.md, 4.3 and 7.2): the eight shipped ones read, a broken one is refused with the
 * faulty field named, an unknown item takes the kit out of the game, what wears out becomes unbreakable, and the
 * ammunition kept at a change of kit.
 */
class ArenaKitTest
{
    private static final List<String> KITS = List.of("base", "mage_feu", "mage_givre", "paladin", "archere", "voleur", "guerrier", "elementaliste");
    private static final Predicate<String> ALL = id -> true;
    private static final Set<String> WEARS = Set.of("minecraft:iron_sword", "minecraft:bow", "minecraft:leather_helmet", "minecraft:wooden_sword");

    private static JsonObject file(final String id) throws IOException
    {
        try (InputStream in = ArenaKitTest.class.getResourceAsStream("/data/interregne/arene_kit/" + id + ".json"))
        {
            assertNotNull(in, "data/interregne/arene_kit/" + id + ".json is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject json(final String text)
    {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static ArenaKit parse(final String id, final String text)
    {
        return ArenaKit.parse(id, json(text), ALL, WEARS::contains);
    }

    @Test
    void theEightShippedKitsRead() throws IOException
    {
        final List<ArenaKit> kits = new ArrayList<>();
        for (final String id : KITS)
        {
            final ArenaKit kit = ArenaKit.parse(id, file(id), ALL, WEARS::contains);
            assertTrue(kit.active(), id + " : " + kit.why());
            assertFalse(kit.items().isEmpty(), id);
            kits.add(kit);
        }
        ArenaKit.checkSet(kits);
        assertEquals(0, kits.getFirst().price(), "the base kit is free");
        assertTrue(kits.stream().filter(kit -> kit.id().equals("voleur") || kit.id().equals("guerrier")).allMatch(ArenaKit::recharge),
          "the melee kits have no ammunition: the crystals recharge their skills");
        assertTrue(kits.stream().filter(kit -> !kit.id().equals("voleur") && !kit.id().equals("guerrier")).noneMatch(ArenaKit::recharge));
    }

    /**
     * Each RPG kit carries the six spells of its class book: without them the staff only casts its weapon spell and the
     * melee kits have no skill at all. No Curios in the pack, so no spell_book slot: a book in the off hand, marked
     * {@code offhand} for Spell Engine, or the chestplate when the off hand holds a shield or a dagger
     * (ArenaKitTests.theKitsCarryTheirClassSpells checks both in the game).
     */
    @Test
    void theRpgKitsCarryTheirClassSpells() throws IOException
    {
        for (final String id : KITS.subList(1, KITS.size()))
        {
            final List<ArenaKit.Entry> carriers = ArenaKit.parse(id, file(id), ALL, WEARS::contains).items().stream()
              .filter(entry -> entry.pile().has("components") && entry.pile().getAsJsonObject("components").has("spell_engine:spell_container"))
              .toList();
            assertEquals(1, carriers.size(), id);
            final ArenaKit.Entry carrier = carriers.getFirst();
            final JsonObject container = carrier.pile().getAsJsonObject("components").getAsJsonObject("spell_engine:spell_container");
            assertEquals(6, container.getAsJsonArray("spell_ids").size(), id);
            assertTrue(container.get("pool").getAsString().contains(":spell_book/"), id);
            if (carrier.slot().where() == ArenaKit.Where.OFFHAND)
            {
                assertEquals("spell_engine:spell_book", carrier.item(), id);
                assertEquals("offhand", container.get("slot").getAsString(), id + " : ignored in the off hand without it");
            }
            else
            {
                assertEquals(ArenaKit.Where.CHEST, carrier.slot().where(), id);
                assertTrue(file(id).getAsJsonArray("objets").asList().stream()
                  .anyMatch(entry -> entry.getAsJsonObject().get("case").getAsString().equals("main_gauche")), id + " : off hand free, the book goes there");
            }
        }
    }

    /** The base kit gives what it gave before the kits came as data: the arena tests count on its iron sword. */
    @Test
    void theBaseKitIsTheOldOne() throws IOException
    {
        final ArenaKit base = ArenaKit.parse("base", file("base"), ALL, WEARS::contains);
        assertEquals("minecraft:iron_sword", base.items().getFirst().item());
        assertEquals(0, base.items().getFirst().slot().inventoryIndex());
        assertEquals(new ArenaKit.Ammo("minecraft:arrow", 16, 32), base.ammo());
        assertTrue(base.items().getFirst().unbreakable());
        assertFalse(base.items().stream().filter(entry -> entry.item().equals("minecraft:bread")).findFirst().orElseThrow().unbreakable());
    }

    @Test
    void aKitReads()
    {
        final ArenaKit kit = parse("mage_feu", """
          {"nom": "Mage de feu", "icone": "wizards:staff_fire", "prix": 30, "ordre": 2,
           "munition": {"objet": "runes:fire_stone", "depart": 20, "plafond": 60},
           "objets": [
             {"case": "barre:0", "pile": {"id": "wizards:staff_fire"}},
             {"case": "sac:26", "pile": {"id": "minecraft:bread", "count": 4}},
             {"case": "tete", "pile": {"id": "wizards:fire_robe_head"}},
             {"case": "main_gauche", "pile": {"id": "minecraft:shield"}},
             {"case": "accessoire:spell_book", "pile": {"id": "wizards:spell_book/fire"}}
           ]}""");
        assertTrue(kit.active());
        assertEquals("Mage de feu", kit.name());
        assertEquals(30, kit.price());
        assertEquals(2, kit.order());
        assertEquals(new ArenaKit.Ammo("runes:fire_stone", 20, 60), kit.ammo());
        assertEquals(35, kit.items().get(1).slot().inventoryIndex());
        assertEquals(ArenaKit.Where.HEAD, kit.items().get(2).slot().where());
        assertEquals(ArenaKit.Where.OFFHAND, kit.items().get(3).slot().where());
        assertEquals(new ArenaKit.Slot(ArenaKit.Where.ACCESSORY, 0, "spell_book"), kit.items().get(4).slot());
        assertEquals(4, kit.items().get(1).pile().get("count").getAsInt(), "the whole pile is kept for the item codec");
    }

    @Test
    void aMissingFieldIsRefusedByName()
    {
        final IllegalArgumentException noName = assertThrows(IllegalArgumentException.class,
          () -> parse("x", "{\"icone\": \"minecraft:bow\", \"prix\": 0, \"objets\": [{\"case\": \"barre:0\", \"pile\": {\"id\": \"minecraft:bow\"}}]}"));
        assertTrue(noName.getMessage().contains("nom"), noName.getMessage());
        final IllegalArgumentException noItems = assertThrows(IllegalArgumentException.class,
          () -> parse("x", "{\"nom\": \"X\", \"icone\": \"minecraft:bow\", \"prix\": 0, \"objets\": []}"));
        assertTrue(noItems.getMessage().contains("objets"), noItems.getMessage());
        final IllegalArgumentException noId = assertThrows(IllegalArgumentException.class,
          () -> parse("x", "{\"nom\": \"X\", \"icone\": \"minecraft:bow\", \"prix\": 0, \"objets\": [{\"case\": \"barre:0\", \"pile\": {}}]}"));
        assertTrue(noId.getMessage().contains("id"), noId.getMessage());
    }

    @Test
    void wrongValuesAreRefused()
    {
        assertThrows(IllegalArgumentException.class, () -> parse("x", one("\"prix\": -1", "barre:0")), "negative price");
        assertThrows(IllegalArgumentException.class, () -> parse("x", one("\"prix\": 0", "barre:9")), "hotbar slot out of range");
        assertThrows(IllegalArgumentException.class, () -> parse("x", one("\"prix\": 0", "sac:27")), "bag slot out of range");
        assertThrows(IllegalArgumentException.class, () -> parse("x", one("\"prix\": 0", "chapeau")), "unknown slot");
        assertThrows(IllegalArgumentException.class, () -> parse("x", one("\"prix\": 0", "accessoire:")), "accessory without a slot name");
        assertThrows(IllegalArgumentException.class, () -> parse("x", one("\"prix\": 0, \"munition\": {\"objet\": \"minecraft:arrow\", \"depart\": 40, \"plafond\": 32}", "barre:0")),
          "start above the cap");
        assertThrows(IllegalArgumentException.class, () -> parse("x", """
          {"nom": "X", "icone": "minecraft:bow", "prix": 0, "objets": [
            {"case": "barre:0", "pile": {"id": "minecraft:bow"}}, {"case": "barre:0", "pile": {"id": "minecraft:arrow"}}]}"""), "same slot twice");
    }

    private static String one(final String fields, final String slot)
    {
        return "{\"nom\": \"X\", \"icone\": \"minecraft:bow\", " + fields + ", \"objets\": [{\"case\": \"" + slot + "\", \"pile\": {\"id\": \"minecraft:bow\"}}]}";
    }

    @Test
    void theBaseKitIsRequiredAndFree()
    {
        final IllegalArgumentException paying = assertThrows(IllegalArgumentException.class, () -> parse("base", one("\"prix\": 5", "barre:0")));
        assertTrue(paying.getMessage().contains("gratuit"), paying.getMessage());
        final ArenaKit other = parse("archere", one("\"prix\": 30", "barre:0"));
        assertThrows(IllegalArgumentException.class, () -> ArenaKit.checkSet(List.of(other)), "no base kit");
        final ArenaKit offBase = ArenaKit.parse("base", json(one("\"prix\": 0", "barre:0")), id -> false, id -> false);
        assertThrows(IllegalArgumentException.class, () -> ArenaKit.checkSet(List.of(offBase, other)), "a base kit out of the game");
        ArenaKit.checkSet(List.of(parse("base", one("\"prix\": 0", "barre:0")), other));
    }

    @Test
    void anUnknownItemTakesTheKitOut()
    {
        final Predicate<String> noWizards = id -> !id.startsWith("wizards:");
        final ArenaKit kit = ArenaKit.parse("mage_feu", json("""
          {"nom": "Mage de feu", "icone": "wizards:staff_fire", "prix": 30,
           "munition": {"objet": "runes:fire_stone", "depart": 20, "plafond": 60},
           "objets": [{"case": "barre:0", "pile": {"id": "wizards:staff_fire"}}, {"case": "barre:1", "pile": {"id": "minecraft:bread"}}]}"""),
          noWizards, id -> false);
        assertFalse(kit.active());
        assertTrue(kit.why().contains("wizards:staff_fire"), kit.why());
        final ArenaKit offInFile = parse("x", one("\"prix\": 0, \"actif\": false", "barre:0"));
        assertFalse(offInFile.active());
    }

    @Test
    void whatWearsOutBecomesUnbreakable()
    {
        final ArenaKit kit = parse("x", """
          {"nom": "X", "icone": "minecraft:wooden_sword", "prix": 0, "objets": [
            {"case": "barre:0", "pile": {"id": "minecraft:wooden_sword"}}, {"case": "barre:1", "pile": {"id": "minecraft:bread"}}]}""");
        assertTrue(kit.items().get(0).unbreakable());
        assertFalse(kit.items().get(1).unbreakable());
    }

    @Test
    void aMeleeKitRecharges()
    {
        final ArenaKit explicit = parse("voleur", one("\"prix\": 30, \"munition\": {\"recharge\": true}", "barre:0"));
        assertTrue(explicit.recharge());
        assertNull(explicit.ammo());
        assertTrue(parse("guerrier", one("\"prix\": 30", "barre:0")).recharge(), "no ammunition field: a melee kit");
    }

    /** A change at the counter keeps the count, converted and capped, and never fills up for free. */
    @Test
    void theAmmunitionIsKeptAtAChange()
    {
        final ArenaKit.Ammo arrows = new ArenaKit.Ammo("minecraft:arrow", 16, 32);
        final ArenaKit.Ammo runes = new ArenaKit.Ammo("runes:fire_stone", 20, 60);
        final ArenaKit.Ammo snowballs = new ArenaKit.Ammo("minecraft:snowball", 8, 8);
        assertEquals(10, ArenaKit.ammoAfterSwap(arrows, 10, runes), "same count in the new ammunition, not its 20 to start");
        assertEquals(8, ArenaKit.ammoAfterSwap(arrows, 10, snowballs), "capped");
        assertEquals(0, ArenaKit.ammoAfterSwap(arrows, 0, runes), "empty stays empty");
        assertEquals(0, ArenaKit.ammoAfterSwap(runes, 40, null), "a melee kit has none");
        assertEquals(20, ArenaKit.ammoAfterSwap(null, 0, runes), "from a melee kit: nothing to keep, the kit's start");
    }
}
