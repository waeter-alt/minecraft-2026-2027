package fr.kodistan.interregne.cite.services;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The numbers of the city's special services, read from data/interregne/cite_services/ at start and on /reload:
 * {@code rachat.json} (what the auction house pays), {@code forge.json} (what a repair costs) and
 * {@code chevaux.json} (the five horses of the stables) and {@code stock_initial.json} (the lots on the auction house's shelves
 * when a world first opens, see {@link ResaleStock}). A line that cannot be read is dropped with a warning kept in
 * {@link #warnings()}; the rest still loads, and a missing file leaves the built-in defaults.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ServiceData extends SimpleJsonResourceReloadListener
{
    public static final String FOLDER = "cite_services";

    /**
     * What the Empire pays per item. {@code base} is for an item neither listed nor tagged; a damageable one is worth
     * its durability times {@code perDurability} instead, so modded gear gets a price without being listed.
     */
    public record Buyback(long base, double margin, double perDurability, long perEnchantLevel, Map<Item, Long> prices, Map<TagKey<Item>, Long> tags, Set<Item> refused)
    {
        static final Buyback DEFAULT = new Buyback(1, 1.6, 0.03, 12, Map.of(), Map.of(), Set.of());
    }

    /**
     * {@code perPoint} Couronnes per point of damage, times the item's rarity, at least {@code minimum}.
     */
    public record Smith(double perPoint, long minimum, Map<String, Double> rarity)
    {
        static final Smith DEFAULT = new Smith(0.05, 1, Map.of("common", 1.0, "uncommon", 1.5, "rare", 2.5, "epic", 4.0));
    }

    /**
     * One horse: speed and jump are the attribute values (a vanilla horse: 0.1125 to 0.3375 and 0.4 to 1.0), health in
     * half-hearts (15 to 30). {@code coat} and {@code marks} pick one of the vanilla skins.
     */
    public record Horse(String id, String name, long price, double speed, double jump, double health, Variant coat, Markings marks, String note, boolean parade)
    {
    }

    /**
     * One lot of the auction house's first shelves: {@code count} units of a plain {@code item}.
     */
    public record StockLine(Item item, int count)
    {
    }

    private static volatile Buyback buyback = Buyback.DEFAULT;
    private static volatile Smith smith = Smith.DEFAULT;
    private static volatile List<Horse> horses = List.of();
    private static volatile List<StockLine> initialStock = List.of();
    private static final List<String> WARNINGS = new CopyOnWriteArrayList<>();

    private ServiceData()
    {
        super(new Gson(), FOLDER);
    }

    @SubscribeEvent
    public static void onAddReloadListeners(final AddReloadListenerEvent event)
    {
        event.addListener(new ServiceData());
    }

    public static Buyback buyback()
    {
        return buyback;
    }

    public static Smith smith()
    {
        return smith;
    }

    public static List<Horse> horses()
    {
        return horses;
    }

    public static List<StockLine> initialStock()
    {
        return initialStock;
    }

    public static List<String> warnings()
    {
        return List.copyOf(WARNINGS);
    }

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> files, final ResourceManager manager, final ProfilerFiller profiler)
    {
        WARNINGS.clear();
        buyback = Buyback.DEFAULT;
        smith = Smith.DEFAULT;
        horses = List.of();
        initialStock = List.of();
        files.forEach((id, json) -> {
            try
            {
                switch (id.getPath())
                {
                    case "rachat" -> buyback = parseBuyback(json.getAsJsonObject());
                    case "forge" -> smith = parseSmith(json.getAsJsonObject());
                    case "chevaux" -> horses = parseHorses(json.getAsJsonObject());
                    case "stock_initial" -> initialStock = parseStock(json.getAsJsonObject());
                    default -> warn("fichier " + id + " inconnu");
                }
            }
            catch (final RuntimeException e)
            {
                warn("fichier " + id + " illisible : " + e.getMessage());
            }
        });
        InterregneMod.LOGGER.info("Cité : services chargés ({} prix de rachat, {} chevaux, {} lots de départ)", buyback.prices().size(), horses.size(), initialStock.size());
    }

    private static void warn(final String text)
    {
        WARNINGS.add(text);
        InterregneMod.LOGGER.warn("Cité : services : {}", text);
    }

    private static Buyback parseBuyback(final JsonObject json)
    {
        final Buyback d = Buyback.DEFAULT;
        final Map<Item, Long> prices = new HashMap<>();
        final Map<TagKey<Item>, Long> tags = new HashMap<>();
        final Set<Item> refused = new HashSet<>();
        if (json.has("prix"))
        {
            json.getAsJsonObject("prix").entrySet().forEach(e -> {
                final Item item = item(e.getKey());
                if (item != null)
                {
                    prices.put(item, e.getValue().getAsLong());
                }
            });
        }
        if (json.has("tags"))
        {
            json.getAsJsonObject("tags").entrySet().forEach(e -> {
                final ResourceLocation tag = ResourceLocation.tryParse(e.getKey());
                if (tag == null)
                {
                    warn("étiquette " + e.getKey() + " illisible");
                    return;
                }
                tags.put(TagKey.create(Registries.ITEM, tag), e.getValue().getAsLong());
            });
        }
        if (json.has("refuses"))
        {
            json.getAsJsonArray("refuses").forEach(e -> {
                final Item item = item(e.getAsString());
                if (item != null)
                {
                    refused.add(item);
                }
            });
        }
        return new Buyback(json.has("defaut") ? json.get("defaut").getAsLong() : d.base(),
          json.has("marge_revente") ? json.get("marge_revente").getAsDouble() : d.margin(),
          json.has("par_durabilite") ? json.get("par_durabilite").getAsDouble() : d.perDurability(),
          json.has("par_niveau_enchantement") ? json.get("par_niveau_enchantement").getAsLong() : d.perEnchantLevel(),
          Map.copyOf(prices), Map.copyOf(tags), Set.copyOf(refused));
    }

    private static Smith parseSmith(final JsonObject json)
    {
        final Smith d = Smith.DEFAULT;
        final Map<String, Double> rarity = new HashMap<>(d.rarity());
        if (json.has("rarete"))
        {
            json.getAsJsonObject("rarete").entrySet().forEach(e -> rarity.put(e.getKey(), e.getValue().getAsDouble()));
        }
        return new Smith(json.has("par_point") ? json.get("par_point").getAsDouble() : d.perPoint(),
          json.has("minimum") ? json.get("minimum").getAsLong() : d.minimum(), Map.copyOf(rarity));
    }

    private static List<Horse> parseHorses(final JsonObject json)
    {
        final List<Horse> list = new ArrayList<>();
        json.getAsJsonArray("chevaux").forEach(element -> {
            final JsonObject h = element.getAsJsonObject();
            try
            {
                list.add(new Horse(h.get("id").getAsString(), h.get("nom").getAsString(), h.get("prix").getAsLong(), h.get("vitesse").getAsDouble(),
                  h.get("saut").getAsDouble(), h.get("sante").getAsDouble(),
                  Variant.valueOf(h.get("robe").getAsString().toUpperCase(Locale.ROOT)), Markings.valueOf(h.get("marques").getAsString().toUpperCase(Locale.ROOT)),
                  h.has("note") ? h.get("note").getAsString() : "", h.has("parade") && h.get("parade").getAsBoolean()));
            }
            catch (final RuntimeException e)
            {
                warn("cheval illisible " + element + " : " + e.getMessage());
            }
        });
        return List.copyOf(list);
    }

    private static List<StockLine> parseStock(final JsonObject json)
    {
        final List<StockLine> list = new ArrayList<>();
        json.getAsJsonArray("lots").forEach(element -> {
            try
            {
                final JsonObject line = element.getAsJsonObject();
                final Item item = item(line.get("objet").getAsString());
                final int count = line.get("quantite").getAsInt();
                if (item == null)
                {
                    return;
                }
                if (count <= 0)
                {
                    warn("lot de départ sans quantité " + element);
                    return;
                }
                list.add(new StockLine(item, count));
            }
            catch (final RuntimeException e)
            {
                warn("lot de départ illisible " + element + " : " + e.getMessage());
            }
        });
        return List.copyOf(list);
    }

    private static Item item(final String id)
    {
        final ResourceLocation location = ResourceLocation.tryParse(id);
        final Item item = location == null ? null : BuiltInRegistries.ITEM.getOptional(location).orElse(null);
        if (item == null)
        {
            warn("objet inconnu " + id);
        }
        return item;
    }
}
