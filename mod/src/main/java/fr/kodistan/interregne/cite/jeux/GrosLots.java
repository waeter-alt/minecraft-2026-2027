package fr.kodistan.interregne.cite.jeux;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/**
 * The casino's grand prizes: the unique items of the RPG Series mods, drawn by weight when a jackpot falls. The table is
 * data (data/interregne/casino/gros_lots.json), read at start and on /reload: a line naming an item that is not installed
 * is dropped with a warning, and when nothing is left the "repli" line (items that always exist) is paid instead, so a
 * jackpot never pays nothing.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class GrosLots extends SimpleJsonResourceReloadListener
{
    public static final String FOLDER = "casino";
    public static final String FILE   = "gros_lots";

    public record Lot(ItemStack item, int weight)
    {
    }

    /**
     * The result of reading the file: what resolved, and the item ids that did not.
     */
    public record Table(List<Lot> lots, List<ItemStack> fallback, List<String> missing)
    {
    }

    private static volatile Table table = new Table(List.of(), List.of(), List.of());

    private GrosLots()
    {
        super(new Gson(), FOLDER);
    }

    @SubscribeEvent
    public static void onAddReloadListeners(final AddReloadListenerEvent event)
    {
        event.addListener(new GrosLots());
    }

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> files, final ResourceManager manager, final ProfilerFiller profiler)
    {
        final JsonElement json = files.get(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, FILE));
        if (json == null)
        {
            InterregneMod.LOGGER.warn("Casino : pas de table de gros lots ({}/{}.json)", FOLDER, FILE);
            return;
        }
        table = parse(json.getAsJsonObject(), w -> InterregneMod.LOGGER.warn("Casino : gros lots, {}", w));
        InterregneMod.LOGGER.info("Casino : {} gros lots chargés, {} absents du jeu", table.lots().size(), table.missing().size());
    }

    public static Table parse(final JsonObject json, final Consumer<String> warn)
    {
        final List<Lot> lots = new ArrayList<>();
        final List<ItemStack> fallback = new ArrayList<>();
        final List<String> missing = new ArrayList<>();
        for (final JsonElement e : GsonHelper.getAsJsonArray(json, "lots", new JsonArray()))
        {
            final JsonObject o = e.getAsJsonObject();
            final int weight = GsonHelper.getAsInt(o, "poids", 1);
            final ItemStack stack = stack(o, missing, warn);
            if (stack != null && weight > 0)
            {
                lots.add(new Lot(stack, weight));
            }
        }
        for (final JsonElement e : GsonHelper.getAsJsonArray(json, "repli", new JsonArray()))
        {
            final ItemStack stack = stack(e.getAsJsonObject(), missing, warn);
            if (stack != null)
            {
                fallback.add(stack);
            }
        }
        if (fallback.isEmpty())
        {
            warn.accept("aucun objet de repli lisible");
        }
        return new Table(List.copyOf(lots), List.copyOf(fallback), List.copyOf(missing));
    }

    private static ItemStack stack(final JsonObject o, final List<String> missing, final Consumer<String> warn)
    {
        final String id = GsonHelper.getAsString(o, "objet", "");
        final ResourceLocation location = ResourceLocation.tryParse(id);
        final Item item = location == null ? null : BuiltInRegistries.ITEM.getOptional(location).orElse(null);
        if (item == null || item == Items.AIR)
        {
            missing.add(id);
            warn.accept("objet inconnu « " + id + " », ligne ignorée");
            return null;
        }
        return new ItemStack(item, Math.max(1, GsonHelper.getAsInt(o, "quantite", 1)));
    }

    /**
     * Puts a table in place of the loaded one until the next reload (tests).
     */
    public static void set(final Table replacement)
    {
        table = replacement;
    }

    /**
     * The item a jackpot pays: one of the lots by weight, else one of the fallback items; EMPTY when both are empty.
     */
    public static ItemStack pick(final RandomGenerator random)
    {
        final Table t = table;
        int total = 0;
        for (final Lot lot : t.lots())
        {
            total += lot.weight();
        }
        if (total > 0)
        {
            int pick = random.nextInt(total);
            for (final Lot lot : t.lots())
            {
                pick -= lot.weight();
                if (pick < 0)
                {
                    return lot.item().copy();
                }
            }
        }
        return t.fallback().isEmpty() ? ItemStack.EMPTY : t.fallback().get(random.nextInt(t.fallback().size())).copy();
    }

    /**
     * The prizes to show on the machine's screen: every lot once (the fallback when there are none).
     */
    public static List<ItemStack> showcase()
    {
        final Table t = table;
        final Set<Item> seen = new LinkedHashSet<>();
        final List<ItemStack> out = new ArrayList<>();
        for (final Lot lot : t.lots())
        {
            if (seen.add(lot.item().getItem()))
            {
                out.add(lot.item().copy());
            }
        }
        if (out.isEmpty())
        {
            t.fallback().forEach(s -> out.add(s.copy()));
        }
        return out;
    }
}
