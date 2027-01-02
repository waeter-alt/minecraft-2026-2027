package fr.kodistan.interregne.arena.build;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One lent build of the arenas (data/interregne/arene_build/&lt;class&gt;_&lt;name&gt;.json): four spells (three for the
 * archer, whose bow has none of its own), what the second level adds to them, and its bonuses. The outfit is not
 * written here: it is the class's own ({@link ArenaBuildItems}). Names and texts are language keys
 * ({@code interregne.arena.build.<id>.*}).
 *
 * @param id            file name
 * @param rang          0 or 1, its place among the two builds of the class
 * @param sorts         the active spells, in the order of the spell bar; the weapon's own first
 * @param ameliorations spell id to the modifiers lent at level 2; a spell without an upgrade is not in it
 * @param bonus         the two passives lent from level 1
 * @param bonusNiveau2  passive id to our stronger copy, lent INSTEAD of it at level 2 (never both: each has its own
 *                      internal cooldown)
 * @param bonusAjoute   the third passive, level 2 only
 */
public record ArenaBuild(String id, ClasseRpg classe, int rang, List<String> sorts, Map<String, List<String>> ameliorations,
  List<String> bonus, Map<String, String> bonusNiveau2, String bonusAjoute)
{
    public static final int NIVEAU_MAX = 2;

    public ArenaBuild
    {
        sorts = List.copyOf(sorts);
        // Not Map.copyOf: its order changes from one start to the next
        ameliorations = Collections.unmodifiableMap(new LinkedHashMap<>(ameliorations));
        bonus = List.copyOf(bonus);
        bonusNiveau2 = Collections.unmodifiableMap(new LinkedHashMap<>(bonusNiveau2));
    }

    /** The passives and modifiers lent at this level, besides the active spells that the weapon carries. */
    public List<String> prets(final int niveau)
    {
        final List<String> prets = new ArrayList<>();
        for (final String passif : bonus)
        {
            prets.add(niveau >= 2 ? bonusNiveau2.getOrDefault(passif, passif) : passif);
        }
        if (niveau >= 2)
        {
            prets.add(bonusAjoute);
            ameliorations.values().forEach(prets::addAll);
        }
        return List.copyOf(prets);
    }

    /** Every spell id the file names, active, passive or modifier. */
    public Set<String> identifiants()
    {
        final Set<String> ids = new LinkedHashSet<>(sorts);
        ids.addAll(ameliorations.keySet());
        ameliorations.values().forEach(ids::addAll);
        ids.addAll(bonus);
        ids.addAll(bonusNiveau2.keySet());
        ids.addAll(bonusNiveau2.values());
        ids.add(bonusAjoute);
        return ids;
    }

    /** {@code interregne.arena.build.<id>.<suffixe>}. */
    public String cle(final String suffixe)
    {
        return "interregne.arena.build." + id + "." + suffixe;
    }

    /** Reads a build file; a malformed one throws, with the faulty field named. */
    public static ArenaBuild parse(final String id, final JsonObject json)
    {
        final ClasseRpg classe = ClasseRpg.parId(texte(json.get("classe"), "classe"));
        if (classe == null)
        {
            throw new IllegalArgumentException("« classe » inconnue : " + json.get("classe"));
        }
        if (!id.startsWith(classe.id + "_"))
        {
            throw new IllegalArgumentException("le nom du fichier doit commencer par « " + classe.id + "_ »");
        }
        final JsonElement rang = json.get("rang");
        if (rang == null || !rang.isJsonPrimitive() || !rang.getAsJsonPrimitive().isNumber() || rang.getAsInt() < 0 || rang.getAsInt() > 1)
        {
            throw new IllegalArgumentException("« rang » doit valoir 0 ou 1");
        }
        final List<String> sorts = sorts(json.get("sorts"), "sorts");
        final List<String> bonus = sorts(json.get("bonus"), "bonus");
        final Map<String, List<String>> ameliorations = new LinkedHashMap<>();
        for (final Map.Entry<String, JsonElement> entry : objet(json, "ameliorations").entrySet())
        {
            if (!sorts.contains(entry.getKey()))
            {
                throw new IllegalArgumentException("« ameliorations » : " + entry.getKey() + " n'est pas un sort du build");
            }
            ameliorations.put(entry.getKey(), sorts(entry.getValue(), "ameliorations." + entry.getKey()));
        }
        final Map<String, String> copies = new LinkedHashMap<>();
        for (final Map.Entry<String, JsonElement> entry : objet(json, "bonus_niveau_2").entrySet())
        {
            if (!bonus.contains(entry.getKey()))
            {
                throw new IllegalArgumentException("« bonus_niveau_2 » : " + entry.getKey() + " n'est pas un bonus du build");
            }
            copies.put(entry.getKey(), sort(entry.getValue(), "bonus_niveau_2." + entry.getKey()));
        }
        return new ArenaBuild(id, classe, rang.getAsInt(), sorts, ameliorations, bonus, copies, sort(json.get("bonus_ajoute"), "bonus_ajoute"));
    }

    /** An optional object, empty when the key is not there. */
    private static JsonObject objet(final JsonObject json, final String champ)
    {
        final JsonElement element = json.get(champ);
        if (element == null)
        {
            return new JsonObject();
        }
        if (!element.isJsonObject())
        {
            throw new IllegalArgumentException("« " + champ + " » doit être un objet { … }");
        }
        return element.getAsJsonObject();
    }

    private static List<String> sorts(final JsonElement element, final String champ)
    {
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().isEmpty())
        {
            throw new IllegalArgumentException("« " + champ + " » manque ou est vide");
        }
        final JsonArray array = element.getAsJsonArray();
        final Set<String> ids = new LinkedHashSet<>();
        for (final JsonElement one : array)
        {
            if (!ids.add(sort(one, champ)))
            {
                throw new IllegalArgumentException("« " + champ + " » : " + one + " y est deux fois");
            }
        }
        return List.copyOf(ids);
    }

    private static String sort(final JsonElement element, final String champ)
    {
        final String id = texte(element, champ);
        if (!id.contains(":") || ResourceLocation.tryParse(id) == null)
        {
            throw new IllegalArgumentException("« " + champ + " » : « " + id + " » n'est pas un identifiant de sort");
        }
        return id;
    }

    private static String texte(final JsonElement element, final String champ)
    {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString() || element.getAsString().isBlank())
        {
            throw new IllegalArgumentException("« " + champ + " » manque ou n'est pas un texte");
        }
        return element.getAsString();
    }
}
