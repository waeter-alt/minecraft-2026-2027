package fr.kodistan.interregne.client.catalogue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.AbstractBlockHut;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Every blueprint of a style, sorted by what the player needs instead of by the pack's folders:
 * huts by the building they hold (the same in every style), the rest by what they are.
 * Entries only keep where each blueprint lives; the blueprint itself is read again when placed.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class CatalogueIndex
{
    /**
     * The catalogue's categories, in the order of its left column: the chain of production a building belongs to.
     * Murailles holds no blueprint (its page traces the wall); Aménagements and Décoration hold the plans that are no hut.
     */
    public enum Need
    {
        FUNDAMENTALS("Fondamentaux", Items.BELL, BuildingUnlocks.Group.FUNDAMENTALS),
        FOOD("Nourriture et cultures", Items.COOKED_CHICKEN, BuildingUnlocks.Group.FOOD),
        WOOD_STONE("Bois et pierre", Items.IRON_AXE, BuildingUnlocks.Group.WOOD_STONE),
        MINES("Mines et métal", Items.IRON_PICKAXE, BuildingUnlocks.Group.MINES),
        SERVICES("Habitants et services", Items.RED_BED, BuildingUnlocks.Group.SERVICES),
        ARMY("Armée", Items.IRON_SWORD, BuildingUnlocks.Group.ARMY),
        WALLS("Murailles", Items.STONE_BRICK_WALL, null),
        KNOWLEDGE("Savoir et magie", Items.BOOK, BuildingUnlocks.Group.KNOWLEDGE),
        GROUNDS("Aménagements", Items.DIRT_PATH, null),
        DECORATION("Décoration", Items.FLOWER_POT, null);

        private final String label;
        private final Item icon;
        @Nullable
        private final BuildingUnlocks.Group group;

        Need(final String label, final Item icon, @Nullable final BuildingUnlocks.Group group)
        {
            this.label = label;
            this.icon = icon;
            this.group = group;
        }

        public String label()
        {
            return label;
        }

        public ItemStack icon()
        {
            return new ItemStack(icon);
        }

        /**
         * The unlock table's category this one shows, or null for those that hold no hut.
         */
        @Nullable
        public BuildingUnlocks.Group group()
        {
            return group;
        }

        /**
         * The town hall level that unlocks the whole category, 0 when each card has its own.
         */
        public int unlockLevel()
        {
            return switch (this)
            {
                case WALLS -> BuildingUnlocks.WALLS_LEVEL;
                case GROUNDS -> BuildingUnlocks.GROUNDS_LEVEL;
                case DECORATION -> BuildingUnlocks.DECORATION_LEVEL;
                default -> 0;
            };
        }

        /**
         * The category that shows this table group's huts.
         */
        public static Need of(final BuildingUnlocks.Group group)
        {
            for (final Need need : values())
            {
                if (need.group == group)
                {
                    return need;
                }
            }
            return SERVICES;
        }
    }

    /**
     * Where a blueprint lives, to read it again when the player places it.
     */
    public record Ref(String pack, Path file)
    {
        @Nullable
        public Blueprint load(final HolderLookup.Provider provider)
        {
            return StructurePacks.getBlueprint(pack, file, provider);
        }
    }

    /**
     * One card: a building (all its variants in this style, at their lowest level) or one decoration.
     */
    public record Entry(Need need, @Nullable AbstractBlockHut<?> hut, String buildingId, String name, Icon icon, String folder,
                        List<Ref> variants, long blocks, @Nullable String about)
    {
        /**
         * The same card in another style: same building, or same blueprint name.
         */
        public String key()
        {
            return hut != null ? "hut:" + buildingId : "deco:" + name;
        }

        /** Whether this card shows in this category: its own, and « Habitants et services » too for the habitation (retour S22). */
        public boolean dans(final Need categorie)
        {
            return need == categorie || categorie == Need.SERVICES && BuildingUnlocks.HABITATION.equals(buildingId);
        }

        /**
         * The town hall level this card unlocks at: its building's, or its category's for a plan without a hut (fields: always).
         */
        public int unlockLevel()
        {
            return hut != null ? BuildingUnlocks.levelOf(buildingId) : need.unlockLevel() > 0 ? need.unlockLevel() : 1;
        }
    }

    /**
     * Size of one picture in the decoration icon sheets.
     */
    private static final int DECO_CELL = 32;

    /**
     * Huts the modpack no longer uses: our timed sites replace the builders, the magic network the couriers. A barracks
     * tower is never a building of its own: the barracks is built with its towers (Caserne).
     */
    private static final Set<String> HIDDEN = Set.of("builder", "deliveryman", "barrackstower");

    /** Whether the catalogue never shows this hut: those above, and those the server refuses ({@link BuildingUnlocks#RETIRES}). */
    static boolean masque(final String buildingId)
    {
        return HIDDEN.contains(buildingId) || BuildingUnlocks.RETIRES.contains(buildingId);
    }

    /**
     * The Fortress author's layout templates (a dotted outline and four signs « 1 chunk », « 2 × 2 »), shipped among the
     * decorations: nothing to decorate with.
     */
    private static final Set<String> GABARITS = Set.of("fullchunk", "halfchunk", "twowide", "twosquared", "threelong");

    private static final Map<String, CompletableFuture<List<Entry>>> CACHE = new ConcurrentHashMap<>();
    private static Map<String, JsonObject> names;
    private static Map<String, JsonObject> info;
    private static JsonObject decoIcons;
    private static boolean preloading;

    private CatalogueIndex()
    {
    }

    /**
     * Where a card sits in its category: buildings in the unlock table's order, then decorations in their folder order.
     */
    public static int rank(final Entry entry)
    {
        return entry.hut() != null ? BuildingUnlocks.rank(entry.buildingId()) : Integer.MAX_VALUE;
    }

    /**
     * The style's entries, read once in the background.
     */
    public static CompletableFuture<List<Entry>> of(final String pack, final HolderLookup.Provider provider)
    {
        return CACHE.computeIfAbsent(pack, name -> CompletableFuture.supplyAsync(() -> {
            // Structurize may still be reading the packs when the catalogue first opens: a style read then would miss blueprints
            StructurePacks.waitUntilFinishedLoading();
            final long start = System.nanoTime();
            final List<Entry> entries = build(name, provider);
            InterregneMod.LOGGER.info("L'Interregne: catalogue of {} read, {} entries in {} ms", name, entries.size(), (System.nanoTime() - start) / 1_000_000);
            return entries;
        }, READER));
    }

    /**
     * One style read at a time: Structurize's pack reading is not made for several threads at once.
     */
    private static final java.util.concurrent.Executor READER = java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "Interregne catalogue reader");
        thread.setDaemon(true);
        return thread;
    });

    /**
     * Read every style one after the other in the background, so switching style in the catalogue is instant.
     */
    public static void preloadAll()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (preloading || minecraft.level == null)
        {
            return;
        }
        preloading = true;
        final HolderLookup.Provider provider = minecraft.level.registryAccess();
        final Thread thread = new Thread(() -> {
            StructurePacks.waitUntilFinishedLoading();
            // Queued behind the selected style on the single reader, never alongside it
            final List<StructurePackMeta> packs = new ArrayList<>(StructurePacks.getPackMetas());
            // The style the catalogue will open on first: the selected one, or the one StylePacks.ensureOfferedSelection picks
            final StructurePackMeta current = StructurePacks.getSelectedPack();
            final StructurePackMeta selected = current != null && isStyle(current) ? current
              : packs.stream().filter(CatalogueIndex::isStyle).min(Comparator.comparing(StructurePackMeta::getName)).orElse(null);
            packs.sort(Comparator.comparing((StructurePackMeta p) -> p != selected).thenComparing(StructurePackMeta::getName));
            for (final StructurePackMeta pack : packs)
            {
                if (isStyle(pack))
                {
                    of(pack.getName(), provider).join();
                }
            }
        }, "Interregne catalogue preload");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    /**
     * Start reading as soon as the player is in the world: the catalogue is never opened in the first seconds, so its
     * first opening finds the style already read instead of showing "Chargement des plans…".
     */
    @SubscribeEvent
    public static void onLogin(final ClientPlayerNetworkEvent.LoggingIn event)
    {
        preloadAll();
    }

    public static void clear()
    {
        CACHE.clear();
        preloading = false;
    }

    /**
     * Our own pack: buildings that belong to no style (the Relais commercial). It is not a style the player picks; its
     * blueprints are added to every style's catalogue and keep being built from this pack.
     */
    public static final String SHARED_PACK = "Couronne Vacante";

    /**
     * Whether a pack is a style the player can choose, as opposed to {@link #SHARED_PACK} and the players' local scan packs.
     */
    public static boolean isStyle(final StructurePackMeta pack)
    {
        return StylePacks.isOffered(pack);
    }

    private static List<Entry> build(final String pack, final HolderLookup.Provider provider)
    {
        final StructurePackMeta meta = StructurePacks.getStructurePack(pack);
        final List<Blueprint> all = new ArrayList<>();
        walk(pack, "", provider, all, 0);
        // Which pack each blueprint comes from: the shared pack's ones are placed from it whatever the style
        final Map<Blueprint, String> packOf = new java.util.IdentityHashMap<>();
        all.forEach(blueprint -> packOf.put(blueprint, pack));
        if (!SHARED_PACK.equals(pack) && StructurePacks.getStructurePack(SHARED_PACK) != null)
        {
            final List<Blueprint> shared = new ArrayList<>();
            walk(SHARED_PACK, "", provider, shared, 0);
            shared.forEach(blueprint -> packOf.put(blueprint, SHARED_PACK));
            all.addAll(shared);
            InterregneMod.LOGGER.info("L'Interregne: {} blueprints of {} added to the catalogue of {}", shared.size(), SHARED_PACK, pack);
        }

        // Lowest level of each variant: "residence1".."residence5" and "altresidence1".. are two variants of one building
        final Map<String, Blueprint> lowest = new LinkedHashMap<>();
        final Map<String, Integer> lowestLevel = new HashMap<>();
        for (final Blueprint blueprint : all)
        {
            final String file = blueprint.getFileName();
            final String base = file.replaceAll("\\d+$", "");
            final int level = base.length() == file.length() ? 1 : parse(file.substring(base.length()));
            final String key = blueprint.getFilePath() + "/" + base;
            if (!lowest.containsKey(key) || level < lowestLevel.get(key))
            {
                lowest.put(key, blueprint);
                lowestLevel.put(key, level);
            }
        }

        final Map<String, List<Ref>> byBuilding = new LinkedHashMap<>();
        final Map<String, AbstractBlockHut<?>> huts = new HashMap<>();
        final Map<String, String> hutFolders = new HashMap<>();
        final List<Entry> entries = new ArrayList<>();
        int missing = 0;
        String firstMissing = "";
        for (final Blueprint blueprint : lowest.values())
        {
            final String from = packOf.get(blueprint);
            final Ref ref = new Ref(from, blueprint.getFilePath().resolve(blueprint.getFileName() + ".blueprint"));
            final String folder = folderOf(from.equals(pack) ? meta : StructurePacks.getStructurePack(from), blueprint);
            final Block anchor = anchorOf(blueprint);
            if (anchor instanceof AbstractBlockHut<?> hut)
            {
                final String id = hut.getBuildingEntry().getRegistryName().getPath();
                // The barracks is offered only where its towers are merged in: elsewhere it would put down tower huts
                if (masque(id) || fr.kodistan.interregne.garrison.Caserne.ID.equals(id) && !fr.kodistan.interregne.garrison.Caserne.converted(ref.file()))
                {
                    continue;
                }
                byBuilding.computeIfAbsent(id, k -> new ArrayList<>()).add(ref);
                huts.put(id, hut);
                hutFolders.putIfAbsent(id, folder);
                continue;
            }
            // Farm fields are gone: each farm carries its own
            if (BuildingUnlocks.hasScarecrow(blueprint))
            {
                continue;
            }
            final String base = blueprint.getFileName().replaceAll("\\d+$", "").toLowerCase(Locale.ROOT);
            if (GABARITS.contains(base) && folder.endsWith("decorations/misc"))
            {
                continue;
            }
            final JsonObject named = names().get(base);
            final JsonObject piece = decoPiece(pack, folder + "/" + base);
            if (piece == null && missing++ == 0)
            {
                firstMissing = folder + "/" + base;
            }
            final String name = piece != null ? piece.get("name").getAsString() : named != null ? named.get("name").getAsString() : pretty(base);
            final ItemStack item = named != null ? item(named.get("icon").getAsString()) : ItemStack.EMPTY;
            final String anchorId = anchor == null ? "" : BuiltInRegistries.BLOCK.getKey(anchor).getPath();
            final Need need = needOfPlan(folder, anchorId);
            final long blocks = blueprint.getBlockInfoAsList().stream().filter(info -> !info.getState().isAir()).count();
            final Item matter = need == Need.GROUNDS ? mainBlock(blueprint) : Items.AIR;
            final Icon icon = matter != Items.AIR ? Icon.of(matter) : piece != null ? decoIcon(pack, piece) : Icon.of(item.isEmpty() ? need.icon() : item);
            entries.add(new Entry(need, null, "", name, icon, folder, List.of(ref), blocks, aboutDeco(anchorId, name)));
        }
        byBuilding.forEach((id, variants) -> {
            final AbstractBlockHut<?> hut = huts.get(id);
            if (!BuildingUnlocks.known(id))
            {
                InterregneMod.LOGGER.warn("L'Interregne: hut {} is not in the unlock table (BuildingUnlocks): shown under Habitants et services, unlocked from level 1", id);
            }
            entries.add(new Entry(Need.of(BuildingUnlocks.groupOf(id)), hut, id, buildingName(id, hutName(hut)), Icon.of(hut), hutFolders.get(id),
              List.copyOf(variants), 0, buildingDesc(id)));
        });
        entries.sort(Comparator.comparing((Entry e) -> e.hut() == null).thenComparing(Entry::folder).thenComparing(Entry::name));
        if (missing > 0)
        {
            InterregneMod.LOGGER.warn("L'Interregne: {} decorations of {} have no icon in deco_icons.json (rerun tools/deco_icons/gen.py), e.g. {}", missing, pack, firstMissing);
        }
        return List.copyOf(entries);
    }

    /**
     * The block an amenity is mostly made of, its icon: the pictures of the plans seen from above were a thin line for a wall,
     * a grey square for a road. The ground it stands in and its filling do not count; air when nothing else is left.
     */
    private static Item mainBlock(final Blueprint blueprint)
    {
        final Map<Item, Integer> counts = new LinkedHashMap<>();
        blueprint.getBlockInfoAsList().forEach(info -> {
            final Block block = info.getState().getBlock();
            final Item item = block.asItem();
            if (item != Items.AIR && !IGNORED.contains(block) && !"structurize".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace()))
            {
                counts.merge(item, 1, Integer::sum);
            }
        });
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(Items.AIR);
    }

    private static final Set<Block> IGNORED = Set.of(net.minecraft.world.level.block.Blocks.DIRT, net.minecraft.world.level.block.Blocks.GRASS_BLOCK,
      net.minecraft.world.level.block.Blocks.COARSE_DIRT);

    @Nullable
    private static String aboutDeco(final String anchorId, final String name)
    {
        if (anchorId.contains("plantationfield"))
        {
            return "Champ de la Plantation : ses ouvriers y cultivent et récoltent. Il faut une Plantation pour qu'il serve.";
        }
        return null;
    }

    private static void walk(final String pack, final String path, final HolderLookup.Provider provider, final List<Blueprint> out, final int depth)
    {
        if (depth > 6)
        {
            return;
        }
        try
        {
            out.addAll(lowestLevels(pack, path, provider));
        }
        catch (final IOException | RuntimeException e)
        {
            // An unreadable folder only hides its own blueprints
            InterregneMod.LOGGER.warn("L'Interregne: catalogue could not read {}/{}", pack, path, e);
        }
        for (final StructurePacks.Category category : StructurePacks.getCategories(pack, path))
        {
            walk(pack, category.subPath, provider, out, depth + 1);
        }
    }

    /**
     * The folder's blueprints, only the lowest level of each variant: a card shows nothing else. Decoding a blueprint is
     * what costs (gzip, palette, data fixer for old ones), and StructurePacks.getBlueprints decodes all five levels.
     */
    private static List<Blueprint> lowestLevels(final String pack, final String path, final HolderLookup.Provider provider) throws IOException
    {
        final StructurePackMeta meta = StructurePacks.getStructurePack(pack);
        if (meta == null)
        {
            return List.of();
        }
        final Map<String, Path> lowest = new LinkedHashMap<>();
        final Map<String, Integer> lowestLevel = new HashMap<>();
        try (Stream<Path> files = Files.list(meta.getPath().resolve(meta.getNormalizedSubPath(path))))
        {
            files.filter(file -> !Files.isDirectory(file) && file.toString().endsWith(".blueprint")).sorted().forEach(file -> {
                final String name = file.getFileName().toString().replace(".blueprint", "");
                final String base = name.replaceAll("\\d+$", "");
                final int level = base.length() == name.length() ? 1 : parse(name.substring(base.length()));
                if (!lowest.containsKey(base) || level < lowestLevel.get(base))
                {
                    lowest.put(base, file);
                    lowestLevel.put(base, level);
                }
            });
        }
        final List<Blueprint> out = new ArrayList<>();
        for (final Path file : lowest.values())
        {
            final Blueprint blueprint = StructurePacks.getBlueprint(pack, file, provider);
            if (blueprint != null)
            {
                out.add(blueprint);
            }
        }
        return out;
    }

    @Nullable
    private static Block anchorOf(final Blueprint blueprint)
    {
        try
        {
            return blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).getBlock();
        }
        catch (final RuntimeException e)
        {
            return null;
        }
    }

    private static String folderOf(@Nullable final StructurePackMeta meta, final Blueprint blueprint)
    {
        final Path parent = blueprint.getFilePath();
        if (parent == null)
        {
            return "";
        }
        try
        {
            return meta == null ? parent.toString() : meta.getSubPath(parent).replace('\\', '/').toLowerCase(Locale.ROOT);
        }
        catch (final RuntimeException e)
        {
            return parent.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
        }
    }

    private static Need needOfPlan(final String folder, final String anchorId)
    {
        return switch (BuildingUnlocks.kindOfPlan(folder, anchorId, false))
        {
            case FIELD, FARM_FIELD -> Need.FOOD;
            case GROUNDS -> Need.GROUNDS;
            case DECORATION -> Need.DECORATION;
        };
    }

    /**
     * Our name for a building, when MineColonies' is unclear or wrong; the fallback otherwise.
     */
    public static String buildingName(final String buildingId, final String fallback)
    {
        final JsonObject entry = info().get(buildingId);
        return entry != null && entry.has("name") ? entry.get("name").getAsString() : fallback;
    }

    /**
     * What the building is for, in plain French (assets/interregne/building_info.json), or null.
     */
    @Nullable
    public static String buildingDesc(final String buildingId)
    {
        final JsonObject entry = info().get(buildingId);
        return entry != null && entry.has("desc") ? entry.get("desc").getAsString() : null;
    }

    /**
     * A building's help page, from the "aide" of its building_info.json entry: what it is for, what it needs, what its next
     * level brings. {@code "aide": false} says on purpose that there is nothing useful to add.
     */
    public record Aide(String role, String besoin, String niveau)
    {
        /**
         * The entry's help, or null when it has none or lacks one of its three texts.
         */
        @Nullable
        public static Aide de(final JsonObject entry)
        {
            if (!(entry.get("aide") instanceof JsonObject aide))
            {
                return null;
            }
            final String role = texte(aide, "role");
            final String besoin = texte(aide, "besoin");
            final String niveau = texte(aide, "niveau");
            return role == null || besoin == null || niveau == null ? null : new Aide(role, besoin, niveau);
        }

        @Nullable
        private static String texte(final JsonObject aide, final String key)
        {
            final JsonElement value = aide.get(key);
            return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && !value.getAsString().isBlank()
              ? value.getAsString() : null;
        }
    }

    /**
     * The building's help page, or null when it has none.
     */
    @Nullable
    public static Aide aide(final String buildingId)
    {
        final JsonObject entry = info().get(buildingId);
        return entry == null ? null : Aide.de(entry);
    }

    /**
     * What a building turns into what, as stages of items (building_info.json "flow"); empty when it transforms nothing.
     */
    public static List<List<ItemStack>> flow(final String buildingId)
    {
        final JsonObject entry = info().get(buildingId);
        if (entry == null || !entry.has("flow"))
        {
            return List.of();
        }
        final List<List<ItemStack>> stages = new ArrayList<>();
        for (final JsonElement stage : entry.getAsJsonArray("flow"))
        {
            final List<ItemStack> items = new ArrayList<>();
            for (final JsonElement id : stage.getAsJsonArray())
            {
                final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id.getAsString()));
                if (item != Items.AIR)
                {
                    items.add(new ItemStack(item));
                }
            }
            if (!items.isEmpty())
            {
                stages.add(items);
            }
        }
        return stages;
    }

    private static synchronized Map<String, JsonObject> info()
    {
        if (info == null)
        {
            info = new HashMap<>();
            try (Reader reader = new InputStreamReader(CatalogueIndex.class.getResourceAsStream("/assets/" + InterregneMod.MODID + "/building_info.json"), StandardCharsets.UTF_8))
            {
                JsonParser.parseReader(reader).getAsJsonObject().entrySet().stream().filter(e -> e.getValue().isJsonObject())
                  .forEach(e -> info.put(e.getKey(), e.getValue().getAsJsonObject()));
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.warn("L'Interregne: building info unreadable", e);
            }
        }
        return info;
    }

    private static synchronized Map<String, JsonObject> names()
    {
        if (names == null)
        {
            names = new HashMap<>();
            try (Reader reader = new InputStreamReader(CatalogueIndex.class.getResourceAsStream("/assets/" + InterregneMod.MODID + "/catalogue_names.json"), StandardCharsets.UTF_8))
            {
                JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(e -> names.put(e.getKey(), e.getValue().getAsJsonObject()));
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.warn("L'Interregne: catalogue names unreadable", e);
            }
        }
        return names;
    }

    /**
     * This decoration's own name and icon in this style (assets/interregne/deco_icons.json, made by tools/deco_icons/gen.py), or null.
     */
    @Nullable
    private static JsonObject decoPiece(final String pack, final String key)
    {
        final JsonObject style = decoIcons().getAsJsonObject(pack);
        if (style == null || !style.getAsJsonObject("pieces").has(key))
        {
            return null;
        }
        return style.getAsJsonObject("pieces").getAsJsonObject(key);
    }

    private static Icon decoIcon(final String pack, final JsonObject piece)
    {
        if (piece.has("item"))
        {
            final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(piece.get("item").getAsString()));
            return Icon.of(item == Items.AIR ? Items.PAPER : item);
        }
        final JsonObject style = decoIcons().getAsJsonObject(pack);
        final int width = style.get("width").getAsInt();
        final int cell = piece.get("cell").getAsInt();
        final int columns = width / DECO_CELL;
        final ResourceLocation sheet = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/deco/" + style.get("atlas").getAsString() + ".png");
        return Icon.cell(sheet, width, style.get("height").getAsInt(), cell % columns * DECO_CELL, cell / columns * DECO_CELL, DECO_CELL);
    }

    private static synchronized JsonObject decoIcons()
    {
        if (decoIcons == null)
        {
            decoIcons = new JsonObject();
            try (Reader reader = new InputStreamReader(CatalogueIndex.class.getResourceAsStream("/assets/" + InterregneMod.MODID + "/deco_icons.json"), StandardCharsets.UTF_8))
            {
                decoIcons = JsonParser.parseReader(reader).getAsJsonObject();
            }
            catch (final Exception e)
            {
                InterregneMod.LOGGER.warn("L'Interregne: decoration icons unreadable", e);
            }
        }
        return decoIcons;
    }

    private static ItemStack item(final String id)
    {
        if (id.isEmpty())
        {
            return ItemStack.EMPTY;
        }
        final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(id));
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    /**
     * "Hutte du poulailler" reads "Poulailler" on a card.
     */
    private static String hutName(final AbstractBlockHut<?> hut)
    {
        String name = hut.getName().getString();
        for (final String prefix : Set.of("Hutte du ", "Hutte de la ", "Hutte de l'", "Hutte de l’", "Hutte des ", "Hutte d'", "Hutte de "))
        {
            if (name.startsWith(prefix))
            {
                name = name.substring(prefix.length());
                break;
            }
        }
        return capitalize(name);
    }

    private static String pretty(final String base)
    {
        final String text = base.replace('_', ' ').replace('-', ' ').trim();
        return capitalize(text.isEmpty() ? base : text);
    }

    private static String capitalize(final String text)
    {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static int parse(final String digits)
    {
        try
        {
            return Integer.parseInt(digits);
        }
        catch (final NumberFormatException e)
        {
            return 1;
        }
    }

    /**
     * What a production hut yields, for the detail panel; null for the others.
     */
    @Nullable
    public static Component production(final String buildingId)
    {
        final int perMinute = Math.max(1, 60 / Math.max(1, Config.PRODUCTION_SECONDS.get())) * Config.PRODUCTION_PER_LEVEL.get();
        return switch (buildingId)
        {
            case "chickenherder" -> rate(Items.CHICKEN, perMinute);
            case "cowboy" -> rate(Items.BEEF, perMinute);
            case "shepherd" -> rate(Items.MUTTON, perMinute);
            case "swineherder" -> rate(Items.PORKCHOP, perMinute);
            case "rabbithutch" -> rate(Items.RABBIT, perMinute);
            case "fisherman" -> rate(Items.COD, perMinute);
            case "farmer" -> Component.literal(perMinute + " par minute au niveau 1.");
            default -> null;
        };
    }

    private static Component rate(final Item item, final int perMinute)
    {
        return Component.literal(perMinute + " par minute au niveau 1.");
    }

}
