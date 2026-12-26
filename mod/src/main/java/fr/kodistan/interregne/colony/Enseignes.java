package fr.kodistan.interregne.colony;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The signs MineColonies' plans carry, written in English by their authors (« Warehouse » over the warehouse): read in French.
 * A sign this list does not know stays as it is.
 */
public final class Enseignes
{
    private static final Map<String, String> FR = new HashMap<>();

    static
    {
        // What a building is, all styles
        dire("Entrepôt", "Warehouse", "Storage", "Harbor Storage");
        dire("Livraisons", "-Delivery Man-", "Harbor Deliveries");
        dire("Forge", "-Blacksmith-", "Smithing");
        dire("Concasseur", "-Crusher-");
        dire("Teintures", "-Dye Storage-");
        dire("Teinturier", "-Dyer-", "Dyer");
        dire("Fermier", "-Farmer-");
        dire("Fleuriste", "-Florist-");
        dire("Verrier", "-Glass Blower-", "Glass Blower", "Glassblower");
        dire("Bûcheron", "-Lumberjack-");
        dire("Mineur", "-Miner-", "Miner");
        dire("Fonderie", "-Ore Smeltry-");
        dire("Four|à pierre", "-Stone Smeltry-", "Stonesmeltery");
        dire("Tailleur|de pierre", "-Stonemason-", "Stonemason");
        dire("Constructeur", "City Builder");
        dire("Pêcheur", "Fisherman");
        dire("Enchanteur", "Enchanter");
        dire("Plantation", "Plantation");
        dire("Carrière", "Quarry");
        dire("Hôpital", "Hospital");
        dire("École", "School");
        dire("Bibliothèque", "Library");
        dire("Taverne", "Taverna");
        dire("Boulangerie", "Bakery");
        dire("Cuisine", "Kitchen", "Colony Kitchen");
        dire("Réfectoire", "Cafeteria");
        dire("Armurerie", "Armoury", "Armor");
        dire("Armes", "Weapons");
        dire("Habitant", "Citizen", "Civilian");
        dire("Nourriture", "Food");
        dire("Poisson frais", "Fresh Fish");
        // Hospital
        dire("Urgences", "Emergency");
        dire("Pharmacie", "Dispensary");
        dire("Réveil", "Recover", "Recovery");
        dire("Salle", "Room");
        dire("Réserve", "Supplies");
        dire("Chirurgie", "Surgical");
        dire("Avant|l'opération", "Surgical Prep");
        dire("Bloc|opératoire", "O.R.", "Operation Room");
        dire("Bloc|opératoire 2", "O.R. 2");
        // The hospital's garden
        dire("Angélique", "Angelica");
        dire("Marante", "Arrowroot");
        dire("Bardane", "Burdock");
        dire("Camomille", "Chamomile");
        dire("Faux ail", "False Garlic");
        dire("Digitale", "Foxglove");
        dire("Aubépine", "Hawthorn");
        dire("Hépatique", "Hepatica");
        dire("Rose trémière", "Hollyhock");
        dire("Serpentaire", "Snakeroot");
        dire("Anis étoilé", "Star Anise");
        dire("Hamamélis", "Witch Hazel");
        dire("Achillée", "Yarrow");
        // The Fortress style's other signs
        dire("Appartement|à louer|à l'étage", "Apartment for Rent Upstairs");
        dire("Algues|fraîches", "Fresh Kelp");
        dire("Ferme|d'algues", "Kelp Farms");
        dire("Attention|aux cactus :|protection|obligatoire", "Caution: __Cacti__ PPE must be worn inside.");
        dire("Bibliothèque|Mikropekka", "Mikropekka Memorial Library");
        dire("Pose une tête|de zombie|ici|vvv", "Place Zombie Head here. vvv");
        dire("Pose une tête|de squelette|ici|vvv", "Place Skeleton Head here. vvv");
        dire("Gare au|balrog", "beware of the balrog");
        dire("À noter :|deux fours à|pierre seront|utiles !", "Also Note: Two stone smelters will be useful!");
        dire("À faire :|ferme à piglins|pour le fer|et le quartz", "Note to Self: Make a Piglin Farm for iron and quartz!");
        dire("PS : les algues|séchées font|un combustible|pas cher", "PS: Dried Kelp farm for cheap fuel.");
        dire("Plus tard,|un mur prendra|la place de|ces clôtures", "Later, the fences will be a wall, acting as an inner parapet.");
        dire("Le constructeur|se colle à|ces clôtures", "The fences on the builder touch these fences.");
        dire("Avant de poser|le constructeur,|affiche les|chunks (F3+G)", "When placing your builder, turn on chunks (f3 and g).");
        dire("Hôtel de ville :|au croisement|de 4 chunks|(F3+G)", "Place your townhall where 4 chunks meet! (f3 and g)");
    }

    private Enseignes()
    {
    }

    private static void dire(final String francais, final String... anglais)
    {
        for (final String texte : anglais)
        {
            FR.put(cle(texte), francais);
        }
    }

    private static String cle(final String texte)
    {
        return texte.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** The French lines (four at most) of a sign that reads {@code texte}, its lines joined by a space; null when it is not known. */
    @Nullable
    static List<String> lignes(final String texte)
    {
        final String francais = FR.get(cle(texte));
        return francais == null ? null : List.of(francais.split("\\|"));
    }

    static List<String> toutes()
    {
        return FR.values().stream().flatMap(t -> java.util.Arrays.stream(t.split("\\|"))).distinct().toList();
    }

    /** Rewrites a plan's sign in place, both sides; anything else is left alone. */
    public static void traduire(@Nullable final CompoundTag bloc)
    {
        if (bloc == null)
        {
            return;
        }
        for (final String face : new String[] {"front_text", "back_text"})
        {
            if (!bloc.contains(face, Tag.TAG_COMPOUND))
            {
                continue;
            }
            final CompoundTag textes = bloc.getCompound(face);
            final ListTag messages = textes.getList("messages", Tag.TAG_STRING);
            final StringBuilder lu = new StringBuilder();
            for (int i = 0; i < messages.size(); i++)
            {
                lu.append(texte(messages.getString(i))).append(' ');
            }
            final List<String> lignes = lignes(lu.toString());
            if (lignes == null)
            {
                continue;
            }
            // One word over the door stays on the line its author chose
            int premiere = 0;
            while (premiere < messages.size() - 1 && texte(messages.getString(premiere)).isBlank())
            {
                premiere++;
            }
            premiere = Math.max(0, Math.min(premiere, 4 - lignes.size()));
            final ListTag neufs = new ListTag();
            for (int i = 0; i < 4; i++)
            {
                final int k = i - premiere;
                neufs.add(StringTag.valueOf(new JsonPrimitive(k >= 0 && k < lignes.size() ? lignes.get(k) : "").toString()));
            }
            textes.put("messages", neufs);
            textes.remove("filtered_messages");
        }
    }

    /** The bare text of one line, whatever its JSON looks like. */
    private static String texte(final String json)
    {
        try
        {
            return texte(JsonParser.parseString(json));
        }
        catch (final JsonParseException e)
        {
            return json;
        }
    }

    private static String texte(final JsonElement e)
    {
        if (e.isJsonPrimitive())
        {
            return e.getAsString();
        }
        final StringBuilder out = new StringBuilder();
        if (e.isJsonArray())
        {
            for (final JsonElement part : e.getAsJsonArray())
            {
                out.append(texte(part));
            }
        }
        else if (e.isJsonObject())
        {
            if (e.getAsJsonObject().get("text") instanceof JsonPrimitive text)
            {
                out.append(text.getAsString());
            }
            if (e.getAsJsonObject().get("extra") instanceof JsonArray extra)
            {
                out.append(texte(extra));
            }
        }
        return out.toString();
    }
}
