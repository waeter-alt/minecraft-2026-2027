package fr.kodistan.interregne.cite.shop;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * What a vendor sells and buys back, read from data/interregne/cite_shops/&lt;vendor&gt;.json:
 * <pre>
 * {
 *   "nom": "Colporteur",                                   optional, else the vendor's usual name
 *   "offres": [
 *     { "objet": "minecraft:bread", "quantite": 4, "prix": 6 },
 *     { "objet": "minecraft:lantern", "prix": 20, "stock": 8, "reappro_minutes": 30 },
 *     { "objet": "minecraft:paper", "composants": { "minecraft:custom_name": "\"Carte du royaume\"" }, "prix": 15, "categorie": "Cartes" }
 *   ],
 *   "rachat": [ { "objet": "minecraft:wheat", "quantite": 16, "prix": 4 } ]
 * }
 * </pre>
 * A line marked {@code "facultatif": true} is left out without a warning when its item does not exist (an optional mod's item).
 * "composants" takes the item components as in a data pack (a name is JSON text inside the string, hence the
 * escaped quotes). Prices are in Couronnes. An offer without "stock" never runs out; with one it runs out, then comes back whole
 * "reappro_minutes" after its first sale (never when 0 or absent). "categorie" (optional) groups the lines under a chip in the
 * shop window. A line that cannot be read (unknown item, bad
 * components, no price) is left out with a warning, and the rest of the catalogue still loads.
 */
public record ShopCatalog(String vendor, @Nullable String name, List<Offer> offers, List<Offer> buyback)
{
    /**
     * One line. {@code index} is its place in the file's list, which keys its stock: keep the order of a running
     * shop's offers, add new ones at the end.
     */
    public record Offer(int index, ItemStack item, long price, int stock, int restockMinutes, String category)
    {
        public Offer(final int index, final ItemStack item, final long price, final int stock, final int restockMinutes)
        {
            this(index, item, price, stock, restockMinutes, "");
        }

        public boolean limited()
        {
            return stock >= 0;
        }
    }

    /**
     * What a line is called: an enchanted book is named after its enchantment (« Tranchant V »), not « Livre enchanté »
     * seventy times over; a strong or long potion says so.
     */
    public static String label(final ItemStack stack)
    {
        final var stored = stack.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
        if (stored != null && !stored.isEmpty())
        {
            final StringBuilder name = new StringBuilder();
            for (final var entry : stored.entrySet())
            {
                if (name.length() > 0)
                {
                    name.append(", ");
                }
                name.append(net.minecraft.world.item.enchantment.Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString());
            }
            return name.toString();
        }
        final var potion = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (potion != null && potion.potion().isPresent() && potion.potion().get().unwrapKey().isPresent())
        {
            // « Potion de soin » I and II, short and long: the name alone does not tell them apart
            final String key = potion.potion().get().unwrapKey().get().location().getPath();
            if (key.startsWith("strong_"))
            {
                return stack.getHoverName().getString() + " II";
            }
            if (key.startsWith("long_"))
            {
                return stack.getHoverName().getString() + " (longue)";
            }
        }
        return stack.getHoverName().getString();
    }

    public String displayName()
    {
        return name != null ? name : Vendors.name(vendor);
    }

    @Nullable
    public Offer offer(final int index)
    {
        return find(offers, index);
    }

    @Nullable
    public Offer buyback(final int index)
    {
        return find(buyback, index);
    }

    @Nullable
    private static Offer find(final List<Offer> list, final int index)
    {
        for (final Offer offer : list)
        {
            if (offer.index() == index)
            {
                return offer;
            }
        }
        return null;
    }

    public static ShopCatalog parse(final String vendor, final JsonObject json, final HolderLookup.Provider registries, final Consumer<String> warn)
    {
        final String name = json.has("nom") ? json.get("nom").getAsString() : null;
        return new ShopCatalog(vendor, name, lines(vendor, json, "offres", registries, warn), lines(vendor, json, "rachat", registries, warn));
    }

    private static List<Offer> lines(final String vendor, final JsonObject json, final String field, final HolderLookup.Provider registries, final Consumer<String> warn)
    {
        final List<Offer> list = new ArrayList<>();
        if (!json.has(field))
        {
            return list;
        }
        int index = 0;
        for (final JsonElement element : json.getAsJsonArray(field))
        {
            final String where = vendor + "." + field + "[" + index + "]";
            final Offer offer = line(where, index, element, registries, warn);
            if (offer != null)
            {
                list.add(offer);
            }
            index++;
        }
        return list;
    }

    @Nullable
    private static Offer line(final String where, final int index, final JsonElement element, final HolderLookup.Provider registries, final Consumer<String> warn)
    {
        if (!element.isJsonObject())
        {
            warn.accept(where + " : une ligne doit être un objet JSON");
            return null;
        }
        final JsonObject o = element.getAsJsonObject();
        final ResourceLocation id = o.has("objet") ? ResourceLocation.tryParse(o.get("objet").getAsString()) : null;
        final Optional<Item> item = id == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(id);
        if (item.isEmpty() || item.get() == Items.AIR)
        {
            // "facultatif": an item of a mod that may not be installed (the class gear of the RPG series): silently left out
            if (o.has("facultatif") && o.get("facultatif").getAsBoolean())
            {
                return null;
            }
            warn.accept(where + " : objet inconnu « " + (o.has("objet") ? o.get("objet").getAsString() : "") + " », ligne ignorée");
            return null;
        }
        if (!o.has("prix") || o.get("prix").getAsLong() < 0)
        {
            warn.accept(where + " : pas de prix (en Couronnes), ligne ignorée");
            return null;
        }
        final ItemStack stack = new ItemStack(item.get());
        if (o.has("composants"))
        {
            final var parsed = DataComponentPatch.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), o.get("composants"));
            if (parsed.error().isPresent())
            {
                warn.accept(where + " : composants illisibles (" + parsed.error().get().message() + "), ligne ignorée");
                return null;
            }
            stack.applyComponents(parsed.getOrThrow());
        }
        final int wanted = o.has("quantite") ? o.get("quantite").getAsInt() : 1;
        final int count = Math.max(1, Math.min(wanted, stack.getMaxStackSize()));
        if (count != wanted)
        {
            warn.accept(where + " : quantité " + wanted + " ramenée à " + count + " (une seule pile)");
        }
        stack.setCount(count);
        final int stock = o.has("stock") ? Math.max(0, o.get("stock").getAsInt()) : -1;
        final int restock = o.has("reappro_minutes") ? Math.max(0, o.get("reappro_minutes").getAsInt()) : 0;
        final String category = o.has("categorie") ? o.get("categorie").getAsString().trim() : "";
        return new Offer(index, stack, o.get("prix").getAsLong(), stock, restock, category);
    }
}
