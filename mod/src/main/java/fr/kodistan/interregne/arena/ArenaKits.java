package fr.kodistan.interregne.arena;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The kit files (data/&lt;namespace&gt;/arene_kit/&lt;id&gt;.json), read with the data packs: a /reload picks up an edit. A
 * malformed file or a missing item only takes its own kit out of the game; the base kit is required, and a
 * built-in copy of it stands in should its file break (nobody enters an arena empty-handed).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaKits extends SimpleJsonResourceReloadListener
{
    /** The base kit as shipped, should its file be broken. Same as before the kits came as data (T7). */
    private static final String FALLBACK_JSON = """
      {"nom": "Base", "icone": "minecraft:iron_sword", "prix": 0, "ordre": 0,
       "munition": {"objet": "minecraft:arrow", "depart": 16, "plafond": 32},
       "objets": [
         {"case": "barre:0", "pile": {"id": "minecraft:iron_sword"}},
         {"case": "barre:1", "pile": {"id": "minecraft:bow"}},
         {"case": "barre:2", "pile": {"id": "minecraft:bread", "count": 4}},
         {"case": "tete", "pile": {"id": "minecraft:leather_helmet"}},
         {"case": "torse", "pile": {"id": "minecraft:leather_chestplate"}},
         {"case": "jambes", "pile": {"id": "minecraft:leather_leggings"}},
         {"case": "pieds", "pile": {"id": "minecraft:leather_boots"}}
       ]}""";

    private static final ArenaKit FALLBACK = ArenaKit.parse(ArenaKit.BASE, JsonParser.parseString(FALLBACK_JSON).getAsJsonObject(),
      id -> true, id -> false);

    /** Every kit read, in play or not, in menu order. */
    private static volatile List<ArenaKit> loaded = List.of();
    /** GameTests: kits of vanilla items, since the RPG mods are not on the test server. */
    @Nullable
    private static volatile List<ArenaKit> override;

    @Nullable
    private final HolderLookup.Provider registries;

    private ArenaKits(@Nullable final HolderLookup.Provider registries)
    {
        super(new Gson(), "arene_kit");
        this.registries = registries;
    }

    @SubscribeEvent
    public static void onAddReloadListeners(final AddReloadListenerEvent event)
    {
        event.addListener(new ArenaKits(event.getRegistryAccess()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Reading

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> files, final ResourceManager manager, final ProfilerFiller profiler)
    {
        final List<ArenaKit> kits = new ArrayList<>();
        files.forEach((location, json) -> {
            final String id = location.getPath();
            try
            {
                if (!json.isJsonObject())
                {
                    throw new IllegalArgumentException("le fichier doit contenir un objet { … }");
                }
                ArenaKit kit = ArenaKit.parse(id, json.getAsJsonObject(), ArenaKits::known, ArenaKits::damageable);
                kit = checkStacks(kit);
                if (!kit.active())
                {
                    InterregneMod.LOGGER.warn("Kit d'arène {} hors jeu : {}", id, kit.why());
                }
                kits.add(kit);
            }
            catch (final IllegalArgumentException e)
            {
                InterregneMod.LOGGER.error("Kit d'arène {} désactivé, fichier {} invalide : {}", id, location, e.getMessage());
            }
        });
        kits.sort(Comparator.comparingInt(ArenaKit::order).thenComparing(ArenaKit::id));
        try
        {
            ArenaKit.checkSet(kits);
        }
        catch (final IllegalArgumentException e)
        {
            InterregneMod.LOGGER.error("Kits d'arène : {} ; le kit de base intégré au mod le remplace", e.getMessage());
        }
        loaded = List.copyOf(kits);
        InterregneMod.LOGGER.info("Kits d'arène en jeu : {}", kits.stream().filter(ArenaKit::active).map(ArenaKit::id).toList());
    }

    /** Each stack read once with the registries: a component that does not read takes the kit out now, not at a respawn. */
    private ArenaKit checkStacks(final ArenaKit kit)
    {
        if (!kit.active() || registries == null)
        {
            return kit;
        }
        for (final ArenaKit.Entry entry : kit.items())
        {
            try
            {
                stack(entry, registries);
            }
            catch (final RuntimeException e)
            {
                return new ArenaKit(kit.id(), kit.name(), kit.icon(), kit.price(), kit.order(), kit.ammo(), kit.items(), false,
                  "pile " + entry.item() + " illisible : " + e.getMessage());
            }
        }
        return kit;
    }

    private static boolean known(final String id)
    {
        final ResourceLocation location = ResourceLocation.tryParse(id);
        return location != null && BuiltInRegistries.ITEM.containsKey(location);
    }

    private static boolean damageable(final String id)
    {
        return new ItemStack(item(id)).isDamageableItem();
    }

    private static Item item(final String id)
    {
        final ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? Items.AIR : BuiltInRegistries.ITEM.get(location);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Use

    /** Kits in play, in menu order; the base kit always first among equals and always there. */
    public static List<ArenaKit> all()
    {
        final List<ArenaKit> source = override != null ? override : loaded;
        final List<ArenaKit> kits = new ArrayList<>(source.stream().filter(ArenaKit::active).toList());
        if (kits.stream().noneMatch(kit -> ArenaKit.BASE.equals(kit.id())))
        {
            kits.addFirst(FALLBACK);
        }
        return kits;
    }

    /** A kit in play, null when unknown or out of the game. */
    @Nullable
    public static ArenaKit get(final String id)
    {
        return all().stream().filter(kit -> kit.id().equals(id)).findFirst().orElse(null);
    }

    public static ArenaKit base()
    {
        final ArenaKit base = get(ArenaKit.BASE);
        return base == null ? FALLBACK : base;
    }

    /** A new stack of one entry of a kit; unbreakable when it would wear out. Throws when the pile does not read. */
    public static ItemStack stack(final ArenaKit.Entry entry, final HolderLookup.Provider registries)
    {
        final ItemStack stack = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), entry.pile())
          .getOrThrow(IllegalArgumentException::new);
        if (stack.isDamageableItem())
        {
            stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        }
        return stack;
    }

    /** One of the kit's ammunition, empty for a melee kit. */
    public static ItemStack ammo(final ArenaKit kit, final int count)
    {
        return kit.ammo() == null || count <= 0 ? ItemStack.EMPTY : new ItemStack(item(kit.ammo().item()), count);
    }

    public static Item ammoItem(final ArenaKit kit)
    {
        return kit.ammo() == null ? Items.AIR : item(kit.ammo().item());
    }

    public static ItemStack icon(final ArenaKit kit)
    {
        return new ItemStack(item(kit.icon()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // GameTests

    /** The kits the GameTests play with instead of the files, until {@link #resetForTest}. */
    public static void overrideForTest(final List<ArenaKit> kits)
    {
        final List<ArenaKit> sorted = new ArrayList<>(kits);
        sorted.sort(Comparator.comparingInt(ArenaKit::order).thenComparing(ArenaKit::id));
        override = List.copyOf(sorted);
    }

    public static void resetForTest()
    {
        override = null;
    }

    /** A kit for the GameTests, read like a file, every item taken as known. */
    public static ArenaKit parseForTest(final String id, final String json)
    {
        return ArenaKit.parse(id, JsonParser.parseString(json).getAsJsonObject(), item -> true, ArenaKits::damageable);
    }
}
