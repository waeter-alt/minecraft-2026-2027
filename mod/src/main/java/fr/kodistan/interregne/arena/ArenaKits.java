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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Unbreakable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The base kit's file (data/interregne/arene_kit/base.json), read with the data packs: a /reload picks up an edit. A
 * built-in copy stands in should the file be missing or broken: nobody enters an arena empty-handed.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaKits extends SimpleJsonResourceReloadListener
{
    /** The base kit as shipped, should its file be broken. */
    private static final String FALLBACK_JSON = """
      {"objets": [
         {"case": "barre:0", "pile": {"id": "minecraft:iron_sword"}},
         {"case": "barre:1", "pile": {"id": "minecraft:bow"}},
         {"case": "tete", "pile": {"id": "minecraft:leather_helmet"}},
         {"case": "torse", "pile": {"id": "minecraft:leather_chestplate"}},
         {"case": "jambes", "pile": {"id": "minecraft:leather_leggings"}},
         {"case": "pieds", "pile": {"id": "minecraft:leather_boots"}}
       ]}""";

    private static final ArenaKit FALLBACK = ArenaKit.parse(ArenaKit.BASE, JsonParser.parseString(FALLBACK_JSON).getAsJsonObject(),
      id -> true, id -> false);

    private static volatile ArenaKit loaded = FALLBACK;
    /** GameTests: a base kit of their own. */
    @Nullable
    private static volatile ArenaKit override;

    private final HolderLookup.Provider registries;

    private ArenaKits(final HolderLookup.Provider registries)
    {
        super(new Gson(), "arene_kit");
        this.registries = registries;
    }

    @SubscribeEvent
    public static void onAddReloadListeners(final AddReloadListenerEvent event)
    {
        event.addListener(new ArenaKits(event.getRegistryAccess()));
    }

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> files, final ResourceManager manager, final ProfilerFiller profiler)
    {
        ArenaKit kit = null;
        final JsonElement json = files.get(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, ArenaKit.BASE));
        try
        {
            if (json == null || !json.isJsonObject())
            {
                throw new IllegalArgumentException("fichier absent, ou qui ne contient pas un objet { … }");
            }
            kit = ArenaKit.parse(ArenaKit.BASE, json.getAsJsonObject(), ArenaKits::known, ArenaKits::damageable);
            if (!kit.active())
            {
                throw new IllegalArgumentException(kit.why());
            }
            for (final ArenaKit.Entry entry : kit.items())
            {
                // A component that does not read is said now, not at a respawn
                stack(entry, registries);
            }
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Kit de base des arènes : arene_kit/base.json invalide, celui intégré au mod le remplace : {}", e.getMessage());
            kit = null;
        }
        loaded = kit == null ? FALLBACK : kit;
    }

    private static boolean known(final String id)
    {
        final ResourceLocation location = ResourceLocation.tryParse(id);
        return location != null && BuiltInRegistries.ITEM.containsKey(location);
    }

    private static boolean damageable(final String id)
    {
        final ResourceLocation location = ResourceLocation.tryParse(id);
        return location != null && new ItemStack(BuiltInRegistries.ITEM.get(location)).isDamageableItem();
    }

    public static ArenaKit base()
    {
        final ArenaKit test = override;
        return test == null ? loaded : test;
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

    // ---------------------------------------------------------------------------------------------------------------
    // GameTests

    /** The base kit the GameTests play with instead of the file's, until {@link #resetForTest}. */
    public static void overrideForTest(final ArenaKit kit)
    {
        override = kit;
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
