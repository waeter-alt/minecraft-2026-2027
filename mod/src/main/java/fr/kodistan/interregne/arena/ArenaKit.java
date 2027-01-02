package fr.kodistan.interregne.arena;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The arenas' base kit, as read from data/interregne/arene_kit/base.json (mod/docs/mode-pvp.md, 4.3 and 7.2): what a
 * player fights with when they came in with neither weapon nor armour. The other kits are the lent builds now
 * ({@code arena/build}). Pure: the items are ids checked through the predicates given to {@link #parse}, the stacks are
 * made when the kit is given ({@link ArenaKits#stack}).
 *
 * @param id     file name
 * @param items  what the kit holds, slot by slot
 * @param active false for a kit left out of the game (an item no mod provides)
 * @param why    why it is left out, empty when active
 */
public record ArenaKit(String id, List<Entry> items, boolean active, String why)
{
    /** Its file is required. */
    public static final String BASE = "base";

    /**
     * @param slot        where it goes
     * @param item        item id
     * @param pile        the whole stack as written (id, count, components), read with the item codec when given
     * @param unbreakable the item wears out: it gets minecraft:unbreakable (spells wear the weapon, see 4.3)
     */
    public record Entry(Slot slot, String item, JsonObject pile, boolean unbreakable)
    {
    }

    public enum Where
    {
        HOTBAR, BAG, HEAD, CHEST, LEGS, FEET, OFFHAND, ACCESSORY
    }

    /**
     * @param where     the kind of slot
     * @param index     0-8 in the hotbar, 0-26 in the bag, 0 otherwise
     * @param accessory the Accessories slot name, empty otherwise
     */
    public record Slot(Where where, int index, String accessory)
    {
        /** {@code barre:0}…{@code barre:8}, {@code sac:0}…{@code sac:26}, {@code tete}, {@code torse}, {@code jambes}, {@code pieds}, {@code main_gauche}, {@code accessoire:<emplacement>}. */
        public static Slot parse(final String text)
        {
            switch (text)
            {
                case "tete":
                    return new Slot(Where.HEAD, 0, "");
                case "torse":
                    return new Slot(Where.CHEST, 0, "");
                case "jambes":
                    return new Slot(Where.LEGS, 0, "");
                case "pieds":
                    return new Slot(Where.FEET, 0, "");
                case "main_gauche":
                    return new Slot(Where.OFFHAND, 0, "");
                default:
                    break;
            }
            if (text.startsWith("accessoire:") && text.length() > "accessoire:".length())
            {
                return new Slot(Where.ACCESSORY, 0, text.substring("accessoire:".length()));
            }
            if (text.startsWith("barre:"))
            {
                return new Slot(Where.HOTBAR, index(text, "barre:", 8), "");
            }
            if (text.startsWith("sac:"))
            {
                return new Slot(Where.BAG, index(text, "sac:", 26), "");
            }
            throw new IllegalArgumentException("case inconnue : " + text
              + " (attendu : barre:0-8, sac:0-26, tete, torse, jambes, pieds, main_gauche, accessoire:<emplacement>)");
        }

        private static int index(final String text, final String prefix, final int max)
        {
            try
            {
                final int index = Integer.parseInt(text.substring(prefix.length()));
                if (index >= 0 && index <= max)
                {
                    return index;
                }
            }
            catch (final NumberFormatException ignored)
            {
                // Said below
            }
            throw new IllegalArgumentException("case " + text + " : le numéro va de 0 à " + max);
        }

        /** Index in the player's inventory for the hotbar and the bag, -1 otherwise. */
        public int inventoryIndex()
        {
            return switch (where)
            {
                case HOTBAR -> index;
                case BAG -> 9 + index;
                default -> -1;
            };
        }
    }

    /**
     * Reads a kit file. A malformed file throws, with the faulty field named; a file that reads but names an item no
     * mod provides gives a kit left out of the game ({@code active} false, {@code why} says which item).
     *
     * @param known      whether an item id exists
     * @param damageable whether an item id wears out
     */
    public static ArenaKit parse(final String id, final JsonObject json, final Predicate<String> known, final Predicate<String> damageable)
    {
        if (!json.has("objets") || !json.get("objets").isJsonArray() || json.getAsJsonArray("objets").isEmpty())
        {
            throw new IllegalArgumentException("« objets » manque ou est vide");
        }
        final List<Entry> items = new ArrayList<>();
        final Set<Slot> taken = new HashSet<>();
        for (final JsonElement element : json.getAsJsonArray("objets"))
        {
            if (!element.isJsonObject())
            {
                throw new IllegalArgumentException("« objets » : chaque entrée est un objet { case, pile }");
            }
            final JsonObject entry = element.getAsJsonObject();
            final Slot slot = Slot.parse(string(entry, "case"));
            if (!taken.add(slot))
            {
                throw new IllegalArgumentException("case " + string(entry, "case") + " donnée deux fois");
            }
            final JsonObject pile = object(entry, "pile");
            final String item = string(pile, "id");
            if (pile.has("count"))
            {
                final int count = integer(pile, "count");
                if (count < 1 || count > 99)
                {
                    throw new IllegalArgumentException("pile " + item + " : « count » va de 1 à 99, pas " + count);
                }
            }
            items.add(new Entry(slot, item, pile.deepCopy(), known.test(item) && damageable.test(item)));
        }

        final List<String> unknown = items.stream().map(Entry::item).filter(item -> !known.test(item)).distinct().toList();
        return new ArenaKit(id, List.copyOf(items), unknown.isEmpty(), unknown.isEmpty() ? "" : "objet inconnu : " + String.join(", ", unknown));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Fields

    private static JsonElement field(final JsonObject json, final String name)
    {
        if (!json.has(name) || json.get(name).isJsonNull())
        {
            throw new IllegalArgumentException("« " + name + " » manque");
        }
        return json.get(name);
    }

    private static String string(final JsonObject json, final String name)
    {
        final JsonElement value = field(json, name);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isBlank())
        {
            throw new IllegalArgumentException("« " + name + " » doit être un texte non vide");
        }
        return value.getAsString();
    }

    private static int integer(final JsonObject json, final String name)
    {
        final JsonElement value = field(json, name);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber() || value.getAsDouble() != Math.rint(value.getAsDouble()))
        {
            throw new IllegalArgumentException("« " + name + " » doit être un nombre entier");
        }
        return value.getAsInt();
    }

    private static JsonObject object(final JsonObject json, final String name)
    {
        final JsonElement value = field(json, name);
        if (!value.isJsonObject())
        {
            throw new IllegalArgumentException("« " + name + " » doit être un objet { … }");
        }
        return value.getAsJsonObject();
    }
}
