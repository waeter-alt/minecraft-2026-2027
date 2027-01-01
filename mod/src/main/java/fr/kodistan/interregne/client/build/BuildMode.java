package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.terrain.AncreSol;
import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.api.constants.Constants;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.network.messages.BuildToolPlacementMessage;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.client.gui.WindowSupplies;
import com.minecolonies.core.client.render.worldevent.HighlightManager;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.mixin.client.AbstractBlueprintManipulationWindowAccessor;
import fr.kodistan.interregne.mixin.client.WindowSuppliesInvoker;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.camera.OrientationVue;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.catalogue.ChoixStyle;
import fr.kodistan.interregne.client.catalogue.StylePacks;
import fr.kodistan.interregne.client.catalogue.StyleScreen;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.DoorSide;
import fr.kodistan.interregne.terrain.Sol;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import fr.kodistan.interregne.client.ClientCrateStock;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateRequirements;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.colony.BuildCosts;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import fr.kodistan.interregne.economy.Wallet;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The build mode: the player picks a building in the catalogue, the camera rises above the colony and the building's
 * ghost follows the mouse over the ground. A click sets the ghost down; it can then be nudged, turned, flipped, swapped for
 * another variant, and only an explicit confirmation sends the order to the server. Replaces Structurize's build tool
 * window. This holds the session (the camera, the hidden HUD), the building being placed and the order sent;
 * {@link BuildModeScreen} is its face.
 * <p>
 * The ghost is Structurize's own: it draws whatever sits in its rendering cache under the key "blueprint", which is also
 * what MineColonies reads to show the neighbouring buildings at their maximum level while the wand is in hand.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class BuildMode
{
    private static final String KEY = "blueprint";
    /** The rendering key MineColonies' starting camp or ship is drawn under. */
    private static final String SUPPLIES_KEY = "supplies";
    /** The category MineColonies outlines the faulty blocks of a refused camp under. */
    private static final String SUPPLIES_HIGHLIGHTS = "placement";
    /** How far from the player the camera may roam before he has a town: the chunks around him are the ones the client has. */
    private static final double RANGE = 110;
    /** Same in creative, over any town: as far as the server sends him the ground ({@code pvp.VueVille}). */
    private static final double RANGE_CREATIF = 22 * 16;
    private static final long MESSAGE_MS = 7000;
    /** How often the checks are made again when nothing moved: the colony's data reaches the client after a while. */
    private static final long CHECK_EVERY_MS = 600;

    private static boolean on;
    private static boolean savedHideGui;
    /** The key the ghost lives under in Structurize's rendering cache: the catalogue's, or the starting camp's. */
    private static String key = KEY;
    /**
     * MineColonies' window of the starting camp or ship while that is what is being placed. It is never shown: it loads the plan,
     * checks the ground and sends the order, as it always did; this mode only replaces the controls.
     */
    @Nullable
    private static WindowSupplies supplies;
    /** A path is being traced by hand ({@link PathTool}) instead of a building being placed. */
    private static boolean path;
    /** The terraforming tool ({@link TerraTool}) is in use instead of a building being placed. */
    private static boolean terraOutil;
    /** The window to choose another style is open over the mode: the mode waits for it instead of ending. */
    private static boolean switching;
    @Nullable
    private static String pack;
    private static String name = "";
    private static String buildingId = "";
    private static boolean hut;
    private static List<CatalogueIndex.Ref> variants = List.of();
    private static int variantIndex;
    /** Height of the anchor over the ground block it stands on, from the blueprint's own ground-level tag. */
    private static int anchorHeight = 1;
    /** The ground block the building stands on. */
    @Nullable
    private static BlockPos surface;
    /**
     * The player's offset (Ctrl ↑↓) over the advised height of a building from the catalogue, within {@code TERRA_DECALAGE}:
     * the ghost no longer takes the height of the block under the mouse (terrain/Sol).
     */
    private static int decalage;
    /** UiShot: the ghost stays at the height it was given. */
    private static boolean hauteurFixe;
    /** The ghost is set down: it no longer follows the mouse and waits to be confirmed. */
    private static boolean placed;
    /** The player let go of the ghost: the view waits for a choice in the catalogue ({@link #lacher}). */
    private static boolean mainsVides;
    private static final Historique<Pose> HISTORIQUE = new Historique<>();

    /**
     * The ghost at one moment, for Ctrl+Z and Ctrl+Y.
     *
     * @param sol its ground block once set down; null while it follows the mouse, whose moves are no gesture
     */
    private record Pose(int variante, RotationMirror rotation, @Nullable BlockPos sol, int decalage, boolean mainsVides)
    {
    }

    /**
     * Where the last order was given, while the player watches the building rise: no ghost over it. The view only ends by his
     * own action (retour R7 de Duncan). Null the rest of the time.
     */
    @Nullable
    private static BoundingBox chantier;
    /** The ghost put aside meanwhile: it comes back when the player asks for another, or if the server refuses. */
    @Nullable
    private static BlueprintPreviewData range;
    /** Another of the same building may follow, when the player asks for it. */
    private static boolean encore;
    /** How long the view follows the site by itself, once ordered: the ground levelled under it moves the camera too. */
    private static final double MONTRER_S = 3;
    private static double aMontrer;
    @Nullable
    private static BoundingBox murs;
    /** The player has moved the view since the order. */
    private static boolean vueTouchee;
    /** How long after the order a red line of the server is taken for its refusal. */
    private static final long REFUS_MS = 5000;
    /** The second click of a double click on « Construire » would land on « Quitter », which takes its place. */
    private static final long DOUBLE_CLIC_MS = 500;
    /** Past this without the building in the town, « Poser encore » is offered whatever the building. */
    private static final long SANS_NOUVELLE_MS = 3000;
    private static long ordreA;
    private static int avantOrdre;
    private static boolean refuse;
    /** The farm's crop window was closed without a choice: the ghost comes back once the hut is gone. */
    private static boolean annulee;
    /** The screen of the tick before, to know which window has just closed over the view. */
    @Nullable
    private static net.minecraft.client.gui.screens.Screen avant;
    /** A building's placement order left during this session (the tutorial's « Valider » is then done). */
    private static boolean ordered;
    @Nullable
    private static Component message;
    private static long messageAt;

    private static List<PlacementCheck.Row> checks = List.of();
    /** What the checks shown are of. */
    private record Etat(BoundingBox box, int variante, String batiment, RotationMirror rotation, int sol)
    {
    }

    @Nullable
    private static Etat checksKey;
    private static long checksAt;

    /**
     * Where the loaded variant's entrance is, in the blueprint as stored (not turned), with its hut block: what the front
     * ({@link FaceAvant}) is drawn from. For a plan without a door found (listed by DoorSideCatalogueTest), the side its hut
     * block faces. Null without a hut.
     */
    @Nullable
    private static Door door;
    /** {@link DoorSide} once per variant file: a big plan's way out takes a few milliseconds to find. */
    private static final Map<String, Optional<Door>> DOORS = new ConcurrentHashMap<>();

    /**
     * @param result the entrance found, or null
     * @param facade the side the hut block faces (the front of a plan without a door found), or null
     */
    record Door(@Nullable DoorSide.Result result, BlockPos hut, @Nullable Direction facade)
    {
        /** The front's side, unturned: the entrance's, else the hut block's. */
        @Nullable
        Direction side()
        {
            return result != null && !SolApercu.dev("sansporte") ? result.side() : facade;
        }

        /** Whether the front is the hut block's facing only: band and chevrons in the middle of that wall. */
        boolean milieu()
        {
            return result == null || SolApercu.dev("sansporte");
        }
    }

    private BuildMode()
    {
    }

    /**
     * The wand was used: the catalogue asks what to build, then the camera takes over. A player without a town who never
     * chose a style sees the style gallery first, then the catalogue in his style.
     */
    public static void open()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
        {
            return;
        }
        final int cite = minecraft.player.isCreative() ? 0 : ClientTutorial.sortieCite();
        if (cite > 0)
        {
            // Nothing can be founded here: no style nor catalogue to go through before the refusal (T3)
            minecraft.player.displayClientMessage(Component.literal("Trop près de la cité : éloigne-toi encore de " + cite + (cite > 1 ? " blocs." : " bloc.")), true);
            return;
        }
        if (!on && !BaguettePortee.ouvre())
        {
            return;
        }
        if (ChoixStyle.doitChoisir())
        {
            minecraft.setScreen(StyleScreen.premierChoix(BuildMode::open));
            return;
        }
        CatalogueScreen.open(minecraft.player.blockPosition(), null);
    }

    /**
     * Makes this catalogue entry, in this variant, the building being placed. False when its blueprint cannot be loaded.
     */
    public static boolean begin(final CatalogueIndex.Entry entry, final int variant)
    {
        final List<CatalogueIndex.Ref> refs = entry.variants();
        oublierGestes();
        key = KEY;
        supplies = null;
        // A path not validated yet stays behind: the catalogue's « Chemin » takes it up again
        path = false;
        terraOutil = false;
        TerraTool.reset();
        DeplacementMode.reset();
        if (refs.isEmpty() || !load(refs.get(Math.min(variant, refs.size() - 1)), RotationMirror.NONE))
        {
            return false;
        }
        chantier = null;
        range = null;
        variants = refs;
        variantIndex = Math.min(variant, refs.size() - 1);
        name = entry.name();
        buildingId = entry.buildingId();
        hut = entry.hut() != null;
        surface = null;
        decalage = 0;
        hauteurFixe = false;
        SolApercu.vider();
        placed = false;
        ordered = false;
        message = null;
        checks = List.of();
        checksKey = null;
        return true;
    }

    /**
     * MineColonies opened its window to place the starting camp or ship (the one that is never shown): the build mode takes the
     * placement over, from above. The window stays the one that loads the plan, checks the ground and sends the order.
     * Called again with a fresh window after the style choice: the ghost then keeps its place.
     */
    public static void openSupplies(final WindowSupplies window)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null)
        {
            return;
        }
        if (RenderingCache.getOrCreateBlueprintPreviewData(SUPPLIES_KEY).getPos() == null)
        {
            // As MineColonies does: nothing to place without a position
            minecraft.player.displayClientMessage(Component.translatable("structurize.gui.missing.pos"), false);
            return;
        }
        if (!on && !BaguettePortee.ouvre())
        {
            return;
        }
        if (ChoixStyle.doitChoisir())
        {
            // The starting camp too: the style first, then a new window, which reads the plan of that style. The ghost goes
            // meanwhile: left there, it would stay in the world once the gallery is closed without a choice
            final BlockPos at = RenderingCache.removeBlueprint(SUPPLIES_KEY).getPos();
            HighlightManager.clearHighlightsForKey(SUPPLIES_HIGHLIGHTS);
            final String type = WindowSuppliesInvoker.interregne$type();
            minecraft.setScreen(StyleScreen.premierChoix(() -> new WindowSupplies(at, type).open()));
            return;
        }
        final boolean back = switching && supplies != null;
        oublierGestes();
        switching = false;
        path = false;
        PathTool.reset();
        terraOutil = false;
        TerraTool.reset();
        DeplacementMode.reset();
        RenderingCache.removeBlueprint(KEY);
        chantier = null;
        range = null;
        key = SUPPLIES_KEY;
        supplies = window;
        pack = null;
        variants = List.of();
        variantIndex = 0;
        name = isCamp() ? "Camp de départ" : "Navire de départ";
        buildingId = "";
        hut = false;
        message = null;
        checks = List.of();
        checksKey = null;
        if (!back)
        {
            surface = null;
            placed = false;
        }
        minecraft.setScreen(new BuildModeScreen());
    }

    /**
     * A hut block set down by hand offered the wand (MineColonies' suggestion window): the same hut goes to the build mode with its
     * ghost already where the block was meant to stand, to confirm or to move. The catalogue's plans are read first (at once when
     * the catalogue was opened before); if the hut is not in it, the catalogue opens as for any use of the wand.
     */
    public static void openFor(final Block hutBlock, final BlockPos at)
    {
        openFor(hutBlock, at, true);
    }

    /**
     * @param setDown false to have the ghost follow the mouse from {@code at} (another spot is wanted: the founding window's
     *                « Choisir un autre endroit »), true to leave it set down there
     */
    public static void openFor(final Block hutBlock, final BlockPos at, final boolean setDown)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
        {
            return;
        }
        if (!on && !BaguettePortee.ouvre())
        {
            return;
        }
        if (ChoixStyle.doitChoisir())
        {
            // A hut block set by hand: the style first too, then this very hut in that style
            minecraft.setScreen(StyleScreen.premierChoix(() -> openFor(hutBlock, at, setDown)));
            return;
        }
        StructurePacks.ensureSelectedPack();
        StylePacks.ensureOfferedSelection();
        final StructurePackMeta selected = StructurePacks.getSelectedPack();
        if (selected == null)
        {
            open();
            return;
        }
        CatalogueIndex.of(selected.getName(), minecraft.level.registryAccess()).whenCompleteAsync((entries, error) -> {
            final CatalogueIndex.Entry entry = entries == null ? null : entries.stream().filter(e -> e.hut() == hutBlock).findFirst().orElse(null);
            if (entry != null && begin(entry, 0))
            {
                surface = at.below();
                applyPosition();
                placed = setDown;
                minecraft.setScreen(new BuildModeScreen(entry.buildingId()));
            }
            else
            {
                open();
            }
        }, minecraft);
    }

    /**
     * Starts tracing a path by hand instead of placing a building: points on the ground, priced by their length. From the
     * catalogue when the mode is not up yet (the caller then shows a {@link BuildModeScreen}), or from the mode itself. A path
     * left unfinished since the view was opened is taken up where it was.
     */
    public static void beginPath()
    {
        oublierGestes();
        chantier = null;
        range = null;
        key = KEY;
        supplies = null;
        switching = false;
        RenderingCache.removeBlueprint(KEY);
        pack = null;
        variants = List.of();
        variantIndex = 0;
        name = "Chemin";
        buildingId = "";
        hut = false;
        surface = null;
        hauteurFixe = false;
        SolApercu.vider();
        placed = false;
        message = null;
        checks = List.of();
        checksKey = null;
        if (PathTool.points() == 0)
        {
            PathTool.reset();
        }
        terraOutil = false;
        TerraTool.reset();
        DeplacementMode.reset();
        path = true;
    }

    /**
     * From the catalogue: the build mode opens on tracing a path.
     */
    public static void openPath()
    {
        beginPath();
        Minecraft.getInstance().setScreen(new BuildModeScreen());
    }

    /** A path is being traced. */
    static boolean forPath()
    {
        return path;
    }

    /**
     * Starts the terraforming tool instead of placing a building: a brush held on the ground, free (conception v2, 2.6). From the
     * catalogue when the mode is not up yet (the caller then shows a {@link BuildModeScreen}).
     */
    public static void beginTerra()
    {
        beginPath();
        path = false;
        name = "Terraformation";
        terraOutil = true;
    }

    /** From the catalogue: the build mode opens on the terraforming tool. */
    public static void openTerra()
    {
        beginTerra();
        Minecraft.getInstance().setScreen(new BuildModeScreen());
    }

    /** The moving tool ({@link DeplacementMode}), its hands empty: it turns itself on right after. */
    static void beginDeplacer()
    {
        beginPath();
        path = false;
        name = "Déplacer";
    }

    /** The terraforming tool is in use. */
    public static boolean forTerra()
    {
        return terraOutil;
    }

    /** The ship floats: the water's surface is its ground. */
    static boolean aimsAtWater()
    {
        return supplies != null && !isCamp();
    }

    /** The starting camp or ship is being placed. */
    static boolean forSupplies()
    {
        return supplies != null;
    }

    static boolean isCamp()
    {
        return supplies != null && ((AbstractBlueprintManipulationWindowAccessor) supplies).interregne$groundstyle() == Constants.GROUNDSTYLE_LEGACY_CAMP;
    }

    /** Whether the player is picking another style for the camp or ship being placed: that pick holds, not his town's style. */
    public static boolean changeDeStyle()
    {
        return switching;
    }

    /**
     * The window to choose another style opens over the mode; the plan loads again when it is done.
     */
    static void chooseStyle()
    {
        if (supplies != null)
        {
            switching = true;
            final Minecraft minecraft = Minecraft.getInstance();
            minecraft.setScreen(StyleScreen.changer("Choisis le style de ta ville", StructurePacks.getSelectedPack().getName(), minecraft.screen, () -> {
                final BlueprintPreviewData ghost = RenderingCache.getOrCreateBlueprintPreviewData(SUPPLIES_KEY);
                ghost.setBlueprint(null);
                new WindowSupplies(ghost.getPos(), WindowSuppliesInvoker.interregne$type()).open();
            }));
        }
    }

    /**
     * Height of the anchor over the ground block: the building's own tag, and for the camp or the ship the one MineColonies uses
     * for them (the ground levels they sink into).
     */
    private static int anchorHeight()
    {
        if (supplies == null)
        {
            return anchorHeight;
        }
        final BlueprintPreviewData data = RenderingCache.getBlueprintPreviewData(SUPPLIES_KEY);
        final Blueprint blueprint = data == null ? null : data.getBlueprint();
        if (blueprint == null)
        {
            return 1;
        }
        return BlueprintTagUtils.getGroundAnchorOffsetFromGroundLevels(blueprint, BlueprintTagUtils.getNumberOfGroundLevels(blueprint, isCamp() ? 1 : 3));
    }

    /**
     * Puts the blueprint in the ghost, with this rotation, keeping its place when it already has one.
     */
    private static boolean load(final CatalogueIndex.Ref ref, final RotationMirror rotation)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            return false;
        }
        final Blueprint blueprint = ref.load(minecraft.level.registryAccess());
        if (blueprint == null)
        {
            return false;
        }
        // Read here, on the blueprint as the file has it: setRotationMirror below turns it in place, and the side is turned
        // once, at drawing time, with the ghost's rotation
        door = DOORS.computeIfAbsent(ref.pack() + "|" + ref.file(), k -> Optional.ofNullable(doorOf(blueprint))).orElse(null);
        // A fresh preview each time, so no rotation of the previous building carries over
        RenderingCache.removeBlueprint(KEY);
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        data.setBlueprint(blueprint);
        data.setRotationMirror(rotation);
        // What the building will look like: the plan's placeholders show the ground that will be there, not their own dotted blocks
        data.setRenderBlocksNice(true);
        data.setSolidSubstitutionOverride(Blocks.GRASS_BLOCK.defaultBlockState());
        pack = ref.pack();
        anchorHeight = AncreSol.decalage(blueprint);
        return true;
    }

    @Nullable
    static Door doorOf(final Blueprint blueprint)
    {
        if (blueprint.getRotationMirror() != RotationMirror.NONE)
        {
            // Never the case for a blueprint just read from its file; a turned one would give a side already turned
            return null;
        }
        try
        {
            final BlueprintGrid grid = new BlueprintGrid(blueprint);
            if (!grid.hasHut())
            {
                return null;
            }
            final DoorSide.Result result = DoorSide.find(grid);
            final Direction facade = DoorSide.hutFacing(grid);
            return result == null && facade == null ? null : new Door(result, grid.hut(), facade);
        }
        catch (final RuntimeException e)
        {
            // The front is a help: a plan it cannot read is placed without it
            InterregneMod.LOGGER.warn("L'Interregne: no door side for {}", blueprint.getFileName(), e);
            return null;
        }
    }

    /**
     * The side of the ghost its entrance faces (or, without a door found, its hut block), turned and mirrored as the ghost is,
     * or null when there is no front to show.
     */
    @Nullable
    public static Direction doorSide()
    {
        if (door == null || door.side() == null || !hut || supplies != null || path || !hasBuilding())
        {
            return null;
        }
        return DoorSide.rotate(door.side(), RenderingCache.getOrCreateBlueprintPreviewData(key).getRotationMirror());
    }

    /**
     * UiShot ({@code client/dev/tuto/PorteShots}): this blueprint's ghost set down on this ground block, turned this way, as
     * a player would have placed it. The caller then shows a {@link BuildModeScreen}. False when the plan cannot be read.
     */
    public static boolean showForUiShot(final CatalogueIndex.Ref ref, final String label, final BlockPos ground, final RotationMirror rotation)
    {
        oublierGestes();
        chantier = null;
        range = null;
        key = KEY;
        supplies = null;
        switching = false;
        path = false;
        PathTool.reset();
        terraOutil = false;
        TerraTool.reset();
        DeplacementMode.reset();
        if (!load(ref, rotation))
        {
            return false;
        }
        variants = List.of(ref);
        variantIndex = 0;
        name = label;
        buildingId = "";
        hut = true;
        surface = ground;
        decalage = 0;
        hauteurFixe = true;
        SolApercu.vider();
        placed = true;
        ordered = false;
        message = null;
        checks = List.of();
        checksKey = null;
        applyPosition();
        return true;
    }

    /**
     * The next (or previous) variant of the building, where the ghost stands and turned the same way.
     */
    static void switchVariant(final int step)
    {
        if (variants.size() < 2 || !hasBuilding())
        {
            return;
        }
        choisirVariante(Math.floorMod(variantIndex + step, variants.size()));
    }

    /** This variant (from 0), where the ghost stands and turned the same way; nothing when the building has no such one. */
    static void choisirVariante(final int next)
    {
        if (next == variantIndex || next >= variants.size() || !hasBuilding())
        {
            return;
        }
        final BlockPos milieu = milieu();
        if (changerDePlan(next, RenderingCache.getOrCreateBlueprintPreviewData(key).getRotationMirror()))
        {
            surface = milieu == null ? surface : centrer(milieu);
            applyPosition();
        }
    }

    /**
     * Loads this variant in the ghost's place. A preview without a position hides its plan: neither its middle nor the
     * advised height could be read from it, so the new one starts where the old one stood.
     */
    private static boolean changerDePlan(final int variante, final RotationMirror rotation)
    {
        final BlockPos pos = mainsVides ? null : RenderingCache.getOrCreateBlueprintPreviewData(key).getPos();
        if (!load(variants.get(variante), rotation))
        {
            return false;
        }
        variantIndex = variante;
        if (pos != null)
        {
            RenderingCache.getOrCreateBlueprintPreviewData(key).setPos(pos);
        }
        return true;
    }

    public static int variantCount()
    {
        return variants.size();
    }

    public static int variantIndex()
    {
        return variantIndex;
    }

    public static boolean hasBuilding()
    {
        if (path || terraOutil || chantier != null || mainsVides)
        {
            // Watching a site: the ghost is put aside, a click or a key must not wake an empty one (Escape would then only drop it)
            return false;
        }
        if (supplies != null)
        {
            // The camp's plan loads in the background: there is a ghost only once it is in
            final BlueprintPreviewData data = RenderingCache.getBlueprintPreviewData(SUPPLIES_KEY);
            return data != null && data.getBlueprint() != null;
        }
        return pack != null && RenderingCache.hasBlueprint(KEY);
    }

    public static String name()
    {
        return name;
    }

    public static boolean active()
    {
        return on;
    }

    /** The ghost is set down and waits for the player's confirmation. */
    public static boolean placed()
    {
        return placed;
    }

    /** A building's placement order was sent since this building was chosen. */
    public static boolean ordered()
    {
        return ordered;
    }

    /** The ground block the ghost stands on, or null. */
    @Nullable
    static BlockPos surface()
    {
        return surface;
    }

    /** The ghost has a position, from the mouse or from a click. */
    static boolean hasPosition()
    {
        return path ? PathTool.hasCursor() : terraOutil ? TerraTool.hasCursor() : surface != null;
    }

    /**
     * Lifts the camera above the player and hides the HUD, once per session.
     */
    static void ensureStarted()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (on || minecraft.player == null)
        {
            return;
        }
        on = true;
        savedHideGui = minecraft.options.hideGui;
        minecraft.options.hideGui = true;
        final BlockPos player = minecraft.player.blockPosition();
        final BlockPos aDeplacer = DeplacementMode.depart();
        // Only the ground around the player is loaded: farther, the view flies over a hole and the ghost has nothing to stand on
        final double charge = Math.max(48, minecraft.options.getEffectiveRenderDistance() * 16 - 64);
        // North at the top until the player has turned the view himself, then his way, everywhere (R32). Opened from his own look,
        // the town turned at every opening and he lost where he had built (naif-3, 084, 107, 142)
        final OrientationVue.Vue vue = OrientationVue.ouverture(OrientationVue.INCLINAISON);
        if (aDeplacer != null)
        {
            surLeBatiment(aDeplacer, vue);
            return;
        }
        if (!ClientTutorial.guide())
        {
            ouvrir(player, vue, player, portee(Math.min(RANGE, charge)));
            return;
        }
        // During the tutorial, over the town hall (over the player before the town), high enough to see every building (tour 1, E2)
        final IColonyView town = ClientTutorial.colony();
        final IBuildingView hall = town == null ? null : town.getTownHall();
        final double loin = hall == null ? 0 : Math.sqrt(hall.getPosition().atY(0).distSqr(player.atY(0)));
        if (hall == null || loin > charge)
        {
            ouvrir(player, vue, player, portee(Math.min(RANGE, charge)));
            return;
        }
        final BlockPos centre = hall.getPosition();
        ouvrir(centre, vue, player, portee(Math.min(RANGE + loin, charge)));
        AerialCamera.standBackAtLeast(vueVille(centre, town.getBuildings().stream().map(IBuildingView::getPosition).toList()));
    }

    /** From its sheet: over the building, loaded here but maybe far from the player. */
    private static void surLeBatiment(final BlockPos batiment, final OrientationVue.Vue vue)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final BlockPos player = minecraft.player.blockPosition();
        final double charge = Math.max(48, minecraft.options.getEffectiveRenderDistance() * 16 - 64);
        ouvrir(batiment, vue, player, portee(Math.min(RANGE + Math.sqrt(batiment.atY(0).distSqr(player.atY(0))), charge)));
    }

    /** Same when the view was already open, over somewhere else; it keeps the way it is turned. */
    static void rejoindre(final BlockPos batiment)
    {
        if (on && Minecraft.getInstance().player != null)
        {
            surLeBatiment(batiment, new OrientationVue.Vue(AerialCamera.yaw(), AerialCamera.pitch()));
        }
    }

    /**
     * How far the view may go. Over his town, its lands alone stop it ({@link #retenir}): the ground comes as it moves
     * ({@code pvp.VueVille}). It used to stop some hundred blocks from the player, halfway across the town (retour S23).
     */
    private static double portee(final double sansVille)
    {
        return Minecraft.getInstance().player.isCreative() ? RANGE_CREATIF
                 : fr.kodistan.interregne.client.colony.VilleJoueur.aUneVille() ? Double.MAX_VALUE : sansVille;
    }

    private static void ouvrir(final BlockPos at, final OrientationVue.Vue vue, final BlockPos autour, final double portee)
    {
        AerialCamera.start(at, vue.lacet(), autour, portee);
        AerialCamera.rotate(0, vue.inclinaison() - AerialCamera.pitch());
        retenir();
    }

    /**
     * The view stays over the player's town, or from its edge it would still fly over the neighbour's; without a town, it goes
     * anywhere but over another's. Free for an admin.
     */
    private static void retenir()
    {
        // Asked at each move: the town may be founded while the view is open
        AerialCamera.retenir((x, z) -> Minecraft.getInstance().player.isCreative()
          || (fr.kodistan.interregne.client.colony.VilleJoueur.aUneVille() ? BaguettePortee.constructible(x, z) : BaguettePortee.survolable(x, z)));
    }

    /**
     * How far the camera stands back to show a town whose buildings are at these places around its centre: enough for the
     * farthest one and a margin, never closer than the usual 60.
     */
    static double vueVille(final BlockPos centre, final List<BlockPos> batiments)
    {
        double loin = 0;
        for (final BlockPos pos : batiments)
        {
            loin = Math.max(loin, Math.sqrt(Math.pow(pos.getX() - centre.getX(), 2) + Math.pow(pos.getZ() - centre.getZ(), 2)));
        }
        return Mth.clamp(60 + loin * 1.3, 60, AerialCamera.MAX_DISTANCE);
    }

    /**
     * Ends the session: the camera comes back to the player, the ghost goes away.
     */
    public static void end()
    {
        if (on)
        {
            on = false;
            AerialCamera.stop();
            Minecraft.getInstance().options.hideGui = savedHideGui;
        }
        RenderingCache.removeBlueprint(KEY);
        if (supplies != null)
        {
            // What the window's own "cancel" clears, without its closing of whatever screen is on top
            HighlightManager.clearHighlightsForKey(SUPPLIES_HIGHLIGHTS);
            RenderingCache.removeBlueprint(SUPPLIES_KEY);
            supplies = null;
        }
        oublierGestes();
        chantier = null;
        range = null;
        key = KEY;
        switching = false;
        path = false;
        PathTool.reset();
        terraOutil = false;
        TerraTool.reset();
        DeplacementMode.reset();
        pack = null;
        message = null;
        placed = false;
        ordered = false;
        surface = null;
        decalage = 0;
        hauteurFixe = false;
        SolApercu.vider();
        variants = List.of();
        door = null;
    }

    // --- Position ---

    /**
     * The mouse points at this block of ground: while the ghost is not set down it follows.
     */
    static void aim(final BlockHitResult hit)
    {
        if (path)
        {
            PathTool.aim(hit);
        }
        else if (terraOutil)
        {
            TerraTool.aim(hit);
        }
        else
        {
            if (hasBuilding() && !placed)
            {
                surface = centrer(hit.getBlockPos());
                applyPosition();
            }
        }
    }

    // --- Watching the building rise ---

    /**
     * The order has left: the view stays where it is, without the ghost, over the building going up.
     *
     * @param autre whether another of the same building may follow: its ghost comes back when the player asks ({@link #encore})
     * @param poses how many of this building the town had before the order
     */
    static void regarder(final boolean autre, final int poses)
    {
        oublierGestes();
        ordreA = Util.getMillis();
        avantOrdre = poses;
        refuse = false;
        annulee = false;
        chantier = footprint();
        aMontrer = MONTRER_S;
        vueTouchee = false;
        range = RenderingCache.removeBlueprint(key);
        murs = chantier == null || range == null || range.getBlueprint() == null ? null : murs(chantier, surface == null ? chantier.minY() : surface.getY(), range.getBlueprint());
        encore = autre;
        placed = false;
        checks = List.of();
        checksKey = null;
        SolApercu.vider();
        if (chantier == null)
        {
            // The starting camp: its plan is gone with its window
            chantier = new BoundingBox(0, 0, 0, 0, 0, 0);
        }
    }

    /** Whether the view still goes to the site by itself, for this frame of {@code seconds}. */
    static boolean montre(final double seconds)
    {
        aMontrer = regarde() ? aMontrer - seconds : 0;
        return aMontrer > 0;
    }

    /** The player has moved the view: it is his. */
    static void vueAuJoueur()
    {
        if (aMontrer > 0)
        {
            AerialCamera.glisser(0, 0);
        }
        aMontrer = 0;
        vueTouchee = true;
    }

    /** The view does not climb with the walls and the roof going up, whoever holds it. */
    static void tenirLaVue()
    {
        AerialCamera.chantier(surface == null ? null : chantier, surface == null ? 0 : surface.getY() + 1);
    }

    /**
     * The box of the walls and roofs, in the world: the lot is as large and as high as the last level needs, a lawn at first.
     * The whole lot, no higher than the walls, for a quarry or a field, whose shed is not the site: a university stands on 18 %
     * of its lot, a farm's shed on 3 to 6 %.
     */
    private static BoundingBox murs(final BoundingBox lot, final int sol, final Blueprint plan)
    {
        if (plan.getSizeX() != lot.getXSpan() || plan.getSizeZ() != lot.getZSpan())
        {
            return lot;
        }
        BoundingBox murs = null;
        final BlockPos coin = new BlockPos(lot.minX(), lot.maxY() - plan.getSizeY() + 1, lot.minZ());
        // From three blocks over the ground: no path, no flower, no garden lamp
        for (final BlockPos pos : BlockPos.betweenClosed(0, Math.max(0, sol + 3 - coin.getY()), 0, plan.getSizeX() - 1, plan.getSizeY() - 1, plan.getSizeZ() - 1))
        {
            final var state = plan.getBlockState(pos);
            if (state != null && !state.isAir() && !(state.getBlock() instanceof com.ldtteam.structurize.blocks.schematic.BlockSubstitution))
            {
                final BlockPos ici = pos.offset(coin);
                murs = murs == null ? new BoundingBox(ici) : murs.encapsulate(ici);
            }
        }
        if (murs == null)
        {
            return lot;
        }
        final boolean champ = buildingId.contains("quarry") || buildingId.equals("farmer") || buildingId.equals("plantation");
        return champ || murs.getXSpan() * murs.getZSpan() * 10 < lot.getXSpan() * lot.getZSpan()
                 ? new BoundingBox(lot.minX(), lot.minY(), lot.minZ(), lot.maxX(), murs.maxY(), lot.maxZ()) : murs;
    }

    /** The corners of the building going up, from its ground up (a quarry's pit does not count), or null without a plan. */
    @Nullable
    static List<Vec3> coinsDuChantier()
    {
        if (chantier == null || range == null || surface == null || murs == null)
        {
            return null;
        }
        final double haut = Math.max(surface.getY(), murs.maxY()) + 1;
        final List<Vec3> coins = new ArrayList<>();
        for (final double y : new double[] {surface.getY(), haut})
        {
            for (final int x : new int[] {murs.minX(), murs.maxX() + 1})
            {
                coins.add(new Vec3(x, y, murs.minZ()));
                coins.add(new Vec3(x, y, murs.maxZ() + 1));
            }
        }
        return coins;
    }

    /** The player is watching what he has just ordered go up. */
    public static boolean regarde()
    {
        return chantier != null;
    }

    /** The order has only just left: a click now is still the one that sent it. */
    static boolean vientDeCommander()
    {
        return regarde() && Util.getMillis() - ordreA < DOUBLE_CLIC_MS;
    }

    /** Watching, and another of the same building may be placed: the ghost never comes back by itself, it would hide the site. */
    static boolean encore()
    {
        // Nothing came of the order, though no refusal was recognised: the ghost can still be had back
        return chantier != null && range != null && (encore || hut && !PlacementClose.TOWN_HALL.equals(buildingId) && !apparu() && Util.getMillis() - ordreA > SANS_NOUVELLE_MS);
    }

    /** The town shows the building ordered. */
    private static boolean apparu()
    {
        return hut && ClientTutorial.placed(buildingId) > avantOrdre;
    }

    /**
     * The server has refused the order being watched (a red line by chat, {@link #onChat}): the ghost comes back where it was
     * set down, under the refusal. Not when the hut is there already (refused for want of money): the site waits, there is
     * nothing to place again.
     *
     * @return whether the ghost came back
     */
    static boolean refusRecu()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (annulee && regarde() && range != null && range.getPos() != null && minecraft.level != null && !apparu()
              && !(minecraft.level.getBlockEntity(range.getPos()) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding))
        {
            annulee = false;
            reprendre(true);
            return true;
        }
        if (!refuse)
        {
            return false;
        }
        refuse = false;
        if (!regarde() || range == null || apparu() || hut && minecraft.level != null && range.getPos() != null
              && minecraft.level.getBlockEntity(range.getPos()) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding)
        {
            return false;
        }
        reprendre(true);
        return true;
    }

    /** Whether this block is on the site being watched, or against it. */
    static boolean surLeChantier(final BlockPos pos)
    {
        return chantier != null && pos.getX() >= chantier.minX() - 1 && pos.getX() <= chantier.maxX() + 1 && pos.getZ() >= chantier.minZ() - 1
                 && pos.getZ() <= chantier.maxZ() + 1;
    }

    /**
     * The ghost comes back.
     *
     * @param pose set down where it was (the server refused the order), or following the mouse
     */
    static void reprendre(final boolean pose)
    {
        if (range == null)
        {
            return;
        }
        oublierGestes();
        RenderingCache.queue(key, range);
        placed = pose && surface != null;
        if (!pose)
        {
            decalage = 0;
        }
        chantier = null;
        range = null;
    }

    /** The order is given up from the window it opened: the ghost comes back where it was set down. False when there is none. */
    public static boolean renoncer()
    {
        if (!on || !regarde() || range == null)
        {
            return false;
        }
        reprendre(true);
        fermerFenetre();
        return true;
    }

    /**
     * To call by a window the server opened over the view (the town's name, the farm's crop) when the player is done with it:
     * back to the building going up, or to the game when he came from there.
     */
    public static void fermerFenetre()
    {
        if (!vueTouchee)
        {
            // Behind the window the view stood still
            aMontrer = MONTRER_S;
        }
        Minecraft.getInstance().setScreen(on ? new BuildModeScreen(buildingId) : null);
    }

    /**
     * Sets the ghost down on the ground block under the mouse (or moves it there when it is already down); when a path is being
     * traced, sets a point of it there.
     */
    static void setDown(final BlockHitResult hit)
    {
        if (path)
        {
            PathTool.add(hit);
        }
        else if (hasBuilding())
        {
            surface = centrer(hit.getBlockPos());
            applyPosition();
            placed = true;
        }
    }

    /** Where the ground block under the anchor goes for the middle of the footprint to be on this block. */
    private static BlockPos centrer(final BlockPos milieu)
    {
        final Blueprint plan = RenderingCache.getOrCreateBlueprintPreviewData(key).getBlueprint();
        if (plan == null)
        {
            // Not read yet: the mouse centres it on the next frame
            return milieu;
        }
        final BlockPos ancre = plan.getPrimaryBlockOffset();
        return milieu.offset(ancre.getX() - (plan.getSizeX() - 1) / 2, 0, ancre.getZ() - (plan.getSizeZ() - 1) / 2);
    }

    /** The reverse of {@link #centrer}: the block in the middle of the footprint, or null without a place. */
    @Nullable
    private static BlockPos milieu()
    {
        if (surface == null || !hasBuilding())
        {
            return null;
        }
        return surface.subtract(centrer(BlockPos.ZERO));
    }

    /** Sets the ghost down where it is, if it has a place. */
    static void setDownHere()
    {
        placed = hasBuilding() && surface != null;
    }

    /** Takes the ghost back to the mouse. */
    static void pickUp()
    {
        placed = false;
        decalage = 0;
    }

    /** Lets go of the ghost in hand: the view stays, empty-handed, until the catalogue gives another building. */
    static void lacher()
    {
        RenderingCache.removeBlueprint(KEY);
        mainsVides = true;
        placed = false;
        surface = null;
        decalage = 0;
        checks = List.of();
        checksKey = null;
        SolApercu.vider();
    }

    /** The ghost was let go of ({@link #lacher}): nothing is loading, a building is to be chosen. */
    static boolean mainsVides()
    {
        return mainsVides;
    }

    // --- Undo and redo ---

    /** Nothing before this moment can be undone: another ghost, or an order that has left. */
    private static void oublierGestes()
    {
        mainsVides = false;
        HISTORIQUE.vider();
    }

    /** The ghost now, or null when there is nothing to undo about it (a path, the brush, a site being watched, a plan loading). */
    @Nullable
    private static Pose pose()
    {
        if (mainsVides)
        {
            return new Pose(variantIndex, RotationMirror.NONE, null, 0, true);
        }
        return !hasBuilding() ? null
                 : new Pose(variantIndex, RenderingCache.getOrCreateBlueprintPreviewData(key).getRotationMirror(), placed ? surface : null, decalage, false);
    }

    /**
     * Runs a gesture of the player on the ghost, and notes it for Ctrl+Z if it changed something.
     *
     * @param suite the key is still held since the gesture before: one Ctrl+Z takes back the whole of it
     */
    static void geste(final boolean suite, final Runnable action)
    {
        final Pose avant = pose();
        action.run();
        if (!suite && avant != null && !avant.equals(pose()))
        {
            HISTORIQUE.noter(avant);
        }
    }

    static void annuler()
    {
        if (path)
        {
            PathTool.annuler();
            return;
        }
        final Pose present = pose();
        remettre(present == null ? null : HISTORIQUE.annuler(present));
    }

    static void retablir()
    {
        if (path)
        {
            PathTool.retablir();
            return;
        }
        final Pose present = pose();
        remettre(present == null ? null : HISTORIQUE.retablir(present));
    }

    /** Whether Ctrl+Z would do something now. */
    static boolean annulable()
    {
        final Pose present = path || terraOutil ? null : pose();
        return path ? PathTool.annulable() : terraOutil ? TerraTool.annulables() > 0 : present != null && HISTORIQUE.annulable(present);
    }

    /** Whether Ctrl+Y would do something now. */
    static boolean retablissable()
    {
        return path ? PathTool.retablissable() : terraOutil ? TerraTool.retablissables() > 0 : pose() != null && HISTORIQUE.retablissable();
    }

    private static void remettre(@Nullable final Pose pose)
    {
        if (pose == null)
        {
            return;
        }
        if (pose.mainsVides())
        {
            lacher();
            return;
        }
        final BlockPos milieu = milieu();
        if (mainsVides || pose.variante() != variantIndex)
        {
            if (!changerDePlan(pose.variante(), pose.rotation()))
            {
                return;
            }
            mainsVides = false;
        }
        else
        {
            RenderingCache.getOrCreateBlueprintPreviewData(key).setRotationMirror(pose.rotation());
        }
        placed = pose.sol() != null;
        decalage = pose.decalage();
        // Back in hand, it stays under the mouse until the next frame aims it
        surface = placed ? pose.sol() : milieu == null ? null : centrer(milieu);
        applyPosition();
    }

    /**
     * Whether a ray (from the camera through the mouse) goes through the ghost.
     */
    static boolean hitsGhost(final Vec3 from, final Vec3 to)
    {
        final BoundingBox box = footprint();
        return box != null
                 && new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1).clip(from, to).isPresent();
    }

    /**
     * Moves the ghost by whole blocks.
     */
    static void nudge(final int dx, final int dy, final int dz)
    {
        if (surface != null && hasBuilding())
        {
            if (terra())
            {
                // The height follows the ground: Ctrl ↑↓ moves it off the advised one, a little only
                final int borne = Config.TERRA_DECALAGE.get();
                decalage = Mth.clamp(decalage + dy, -borne, borne);
                surface = surface.offset(dx, 0, dz);
            }
            else
            {
                surface = surface.offset(dx, dy, dz);
            }
            applyPosition();
        }
    }

    /**
     * A building with a hut placed from the catalogue: its ground is prepared by the server, its height is the ground's
     * (terrain/Sol). The camp, the ship, decorations and the catalogue's grounds keep the height under the mouse.
     */
    static boolean terra()
    {
        return hut && supplies == null && !path && !hauteurFixe && pack != null && Config.TERRA_SOL_AUTO.get();
    }

    /**
     * The anchor goes where the blueprint's ground level meets the ground block.
     */
    private static void applyPosition()
    {
        applyPosition(false);
    }

    /**
     * @param jusquAuBout whether to wait for the neighbours' plans, which may draw the height
     */
    private static void applyPosition(final boolean jusquAuBout)
    {
        if (surface == null || !hasBuilding())
        {
            return;
        }
        if (terra())
        {
            surface = new BlockPos(surface.getX(), hauteurTerra(surface, jusquAuBout), surface.getZ());
        }
        final BlockPos pos = surface.above(anchorHeight());
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        // Only a real change: setting the position may send it to the server
        if (!pos.equals(data.getPos()))
        {
            data.setPos(pos);
        }
    }

    /**
     * The ground height P for a ghost whose ground block is aimed at {@code aimed}: the advised one with the player's offset,
     * or the aimed one when no free ground of the footprint is read.
     */
    private static int hauteurTerra(final BlockPos aimed, final boolean jusquAuBout)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        final BlockPos anchor = aimed.above(anchorHeight);
        final BoundingBox box = footprintAt(data.getBlueprint(), anchor);
        if (box == null || minecraft.level == null)
        {
            return aimed.getY();
        }
        final int p = SolApercu.hauteurConseillee(minecraft.level, box, new PlacementCheck.Plan(pack, subPath(data.getBlueprint()), data.getRotationMirror()),
          anchor, buildingId, decalage, jusquAuBout);
        return p == Sol.SANS_HAUTEUR ? aimed.getY() : p;
    }

    static void rotate(final Rotation rotation)
    {
        if (hasBuilding())
        {
            // Around its middle: about the hut block, it would jump off the spot chosen
            final BlockPos milieu = milieu();
            RenderingCache.getOrCreateBlueprintPreviewData(key).rotate(rotation);
            if (milieu != null)
            {
                surface = centrer(milieu);
                applyPosition();
            }
        }
    }

    static void mirror()
    {
        if (hasBuilding())
        {
            // Around its middle: about the hut block, it would jump off the spot chosen
            final BlockPos milieu = milieu();
            RenderingCache.getOrCreateBlueprintPreviewData(key).mirror();
            if (milieu != null)
            {
                surface = centrer(milieu);
                applyPosition();
            }
        }
    }

    /**
     * The ground the ghost covers, once it has a place and its blueprint is loaded.
     */
    @Nullable
    static BoundingBox footprint()
    {
        if (!hasBuilding())
        {
            return null;
        }
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        return footprintAt(data.getBlueprint(), data.getPos());
    }

    /** The ground a blueprint covers with its anchor there. */
    @Nullable
    private static BoundingBox footprintAt(@Nullable final Blueprint blueprint, @Nullable final BlockPos anchor)
    {
        if (blueprint == null || anchor == null)
        {
            return null;
        }
        final BlockPos zero = anchor.subtract(blueprint.getPrimaryBlockOffset());
        return new BoundingBox(zero.getX(), zero.getY(), zero.getZ(), zero.getX() + blueprint.getSizeX() - 1, zero.getY() + blueprint.getSizeY() - 1,
          zero.getZ() + blueprint.getSizeZ() - 1);
    }

    // --- Checks ---

    /**
     * Once a frame, before {@link #checks}: the ground under the ghost follows it.
     *
     * @param jusquAuBout whether to wait for the ground of this very spot (the order is about to leave)
     */
    static void suivreSol(final boolean jusquAuBout)
    {
        if (DeplacementMode.actif())
        {
            DeplacementMode.suivre();
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (SolApercu.hauteurProvisoire() && terra())
        {
            // Set down before the neighbours' plans were read: the height they draw is still to come, no move will ask for it
            applyPosition(jusquAuBout);
        }
        final BoundingBox box = path || terraOutil ? null : footprint();
        if (box == null || minecraft.level == null || !terra())
        {
            SolApercu.vider();
            return;
        }
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        final PlacementCheck.Plan plan = new PlacementCheck.Plan(pack, subPath(data.getBlueprint()), data.getRotationMirror());
        if (jusquAuBout)
        {
            SolApercu.terminer(minecraft.level, box, plan, data.getPos(), anchorHeight, buildingId);
        }
        else
        {
            SolApercu.actualiser(minecraft.level, box, plan, data.getPos(), anchorHeight, buildingId);
        }
    }

    /**
     * What the client can tell of the spot (colony, free ground, uniqueness, the ground to prepare), made again when the ghost moved or now and then.
     */
    static List<PlacementCheck.Row> checks()
    {
        return checks(false);
    }

    /**
     * @param commande whether the order is about to leave: every neighbour's plan is waited for
     */
    static List<PlacementCheck.Row> checks(final boolean commande)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (path)
        {
            checks = PathTool.checks();
            return checks;
        }
        if (DeplacementMode.actif())
        {
            checks = DeplacementMode.checks();
            return checks;
        }
        if (terraOutil)
        {
            // The brush shows what it does on the ground itself: no lines of checks
            checks = List.of();
            return checks;
        }
        final BoundingBox box = footprint();
        if (box == null || minecraft.level == null)
        {
            return List.of();
        }
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        final Etat stamp = new Etat(box, variantIndex, buildingId, data.getRotationMirror(), SolApercu.version());
        final long now = Util.getMillis();
        if (!stamp.equals(checksKey) || now - checksAt > CHECK_EVERY_MS)
        {
            checksKey = stamp;
            checksAt = now;
            final PlacementCheck.Plan plan = new PlacementCheck.Plan(pack, subPath(data.getBlueprint()), data.getRotationMirror());
            if (!PlacementCheck.complet(commande, () -> checks = supplies != null && minecraft.player != null
              ? PlacementCheck.ofSupplies(minecraft.level, isCamp(), data.getPos(), data.getBlueprint(), minecraft.player)
              : avecPrix(PlacementCheck.of(minecraft.level, box, data.getPos(), buildingId, hut, plan, terra() ? SolApercu.plan() : null))))
            {
                checksKey = null;
            }
        }
        return checks;
    }

    /** What the server will charge for this building or this decoration (InstantBuilder), 0 when it is free. */
    static int prix()
    {
        if (gratuit())
        {
            return 0;
        }
        if (hut)
        {
            return buildingId.isEmpty() ? 0 : BuildCosts.forLevel(buildingId, 1);
        }
        final long blocs = blocs();
        return blocs == 0 ? 0 : BuildCosts.forDecoration(blocs);
    }

    private static boolean gratuit()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return supplies != null || path || terraOutil || !Config.INSTANT_BUILD.get() || minecraft.player == null || minecraft.player.isCreative();
    }

    /** The plan whose blocks were counted last: turning it does not change their number, its variant does. */
    @Nullable
    private static Blueprint compte;
    private static long blocsComptes;

    /** The blocks of the decoration, counted as the server does to price it; 0 while its plan loads. */
    private static long blocs()
    {
        final Blueprint plan = RenderingCache.getOrCreateBlueprintPreviewData(key).getBlueprint();
        if (plan == null)
        {
            return 0;
        }
        if (plan != compte)
        {
            compte = plan;
            blocsComptes = plan.getBlockInfoAsList().stream().filter(info -> !info.getState().isAir()).count();
        }
        return blocsComptes;
    }

    /** The missing money, then the missing crates, come last: a spot refused for itself says so first. */
    private static List<PlacementCheck.Row> avecPrix(final List<PlacementCheck.Row> lignes)
    {
        final int prix = prix();
        final Minecraft minecraft = Minecraft.getInstance();
        if (prix <= 0 || minecraft.player == null)
        {
            return lignes;
        }
        final PlayerMainInvWrapper sac = new PlayerMainInvWrapper(minecraft.player.getInventory());
        final long avoir = Wallet.value(sac) + ClientTreasury.of(ClientTutorial.colony());
        if (avoir < prix)
        {
            lignes.add(new PlacementCheck.Row(Ui.State.BAD, "Il te faut " + Wallet.couronnes(prix, null) + " (tu en as " + Wallet.format(avoir) + ")"));
        }
        if (!hut)
        {
            final Map<Crate, Integer> manque = new EnumMap<>(Crate.class);
            CrateRequirements.forDecoration(blocs()).forEach((caisse, nombre) -> {
                final int la = CrateStores.count(sac, caisse) + ClientCrateStock.get(caisse);
                if (la < nombre)
                {
                    manque.put(caisse, nombre - la);
                }
            });
            if (!manque.isEmpty())
            {
                lignes.add(new PlacementCheck.Row(Ui.State.BAD, "Il te manque " + CrateRequirements.describe(manque)));
            }
        }
        return lignes;
    }

    /**
     * Nothing can be set down as things are, and the dock says why: the server would refuse the spot, or the hands are empty.
     * The tutorial then keeps quiet (« Choisis l'endroit, puis clique »), as it does while a building is being moved.
     */
    public static boolean refuse()
    {
        return mainsVides || DeplacementMode.actif() || hasBuilding() && hasPosition() && worst() == Ui.State.BAD;
    }

    /**
     * Whether the reason the spot is refused now, as the sheet and the grey button say it, is the barracks out of the town.
     */
    public static boolean caserneDeborde()
    {
        return hasBuilding() && PlacementCheck.CASERNE_DEBORDE.equals(PlacementCheck.refus(checks));
    }

    static Ui.State worst()
    {
        Ui.State worst = Ui.State.OK;
        for (final PlacementCheck.Row row : checks)
        {
            if (row.state() == Ui.State.BAD)
            {
                return Ui.State.BAD;
            }
            if (row.state() == Ui.State.WAIT)
            {
                worst = Ui.State.WAIT;
            }
        }
        return worst;
    }

    /** Blocks of ground the server will move under the ghost where it stands, 0 when the ground is flat or not ours to prepare. */
    static int blocsAAplanir()
    {
        final Sol.Plan sol = terra() ? SolApercu.plan() : null;
        return sol != null && sol.verdict() == Sol.Verdict.APLANIR ? sol.blocs() : 0;
    }

    // --- Order ---

    /**
     * Sends the placement order for the ghost where it stands, the way the build tool window did. False when nothing is placed
     * yet. The server answers only by chat, when it refuses.
     */
    static boolean send()
    {
        if (path)
        {
            return PathTool.send();
        }
        if (terraOutil)
        {
            // Nothing to validate: the brush acts while the click is held
            return false;
        }
        if (!hasBuilding())
        {
            return false;
        }
        if (supplies != null)
        {
            // MineColonies' window checks the ground again and sends the order; on a refusal it outlines the faulty blocks and says so
            // in the chat. Done, it clears the plan: that is how a success is known.
            ((AbstractBlueprintManipulationWindowAccessor) supplies).interregne$confirm();
            if (RenderingCache.hasBlueprint(SUPPLIES_KEY))
            {
                return false;
            }
            HighlightManager.clearHighlightsForKey(SUPPLIES_HIGHLIGHTS);
            supplies = null;
            key = KEY;
            return true;
        }
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        final Blueprint blueprint = data.getBlueprint();
        if (blueprint == null || data.getPos() == null)
        {
            return false;
        }
        final String subPath = subPath(blueprint);
        // Survival also in creative: our server checks (unique huts, overlap) and the creative shortcut live in that handler
        new BuildToolPlacementMessage(BuildToolPlacementMessage.HandlerType.Survival, "minecolonies", pack, subPath, data.getPos(), data.getRotationMirror())
          .sendToServer();
        ordered = true;
        return true;
    }

    /**
     * The blueprint's path inside its pack, as the order names it ({@code fundamentals/warehouse1.blueprint}), or null.
     */
    @Nullable
    private static String subPath(@Nullable final Blueprint blueprint)
    {
        final StructurePackMeta meta = pack == null || blueprint == null ? null : StructurePacks.getStructurePack(pack);
        return meta == null ? null : meta.getSubPath(blueprint.getFilePath().resolve(blueprint.getFileName() + ".blueprint"));
    }

    /**
     * The last chat line the server sent during the last few seconds (a refusal, mostly), or null.
     */
    @Nullable
    static Component recentMessage()
    {
        return message != null && Util.getMillis() - messageAt < MESSAGE_MS ? message : null;
    }

    static void clearMessage()
    {
        message = null;
    }

    /** Also the lines the tutorial keeps out of the chat (BruitDuDebut): « Chantier lancé » still shows on the plate. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onChat(final ClientChatReceivedEvent event)
    {
        if (on)
        {
            // The chat is hidden with the HUD: the refusals the server sends are shown by the screen
            message = event.getMessage();
            messageAt = Util.getMillis();
            // Noted here: the next line, or a window opened meanwhile, must not hide it
            annulee |= regarde() && fr.kodistan.interregne.colony.FarmChoice.ANNULEE.equals(message.getString());
            refuse |= regarde() && messageAt - ordreA < REFUS_MS && BuildModeScreen.refus(message);
            if (path && BuildModeScreen.refus(message))
            {
                PathTool.refuse();
            }
        }
    }

    /**
     * Whatever takes the screen from the mode (death, disconnection, another mod) ends it: it must not leave the camera up.
     */
    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (!on)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        // Choosing another style opens the gallery over the mode: closed without a choice, the camp keeps its style
        if (minecraft.screen instanceof BuildModeScreen)
        {
            switching = false;
        }
        final boolean choosing = switching && minecraft.screen != null;
        if (minecraft.screen == null && regarde() && avant instanceof ParchmentScreen && minecraft.player != null && minecraft.level != null)
        {
            // A window the server had opened over the view has closed: the player did not ask to leave the view
            fermerFenetre();
        }
        avant = minecraft.screen;
        if (minecraft.player == null || minecraft.level == null
              || !(minecraft.screen instanceof BuildModeScreen || minecraft.screen instanceof ParchmentScreen || choosing))
        {
            end();
        }
    }

    // --- Footprint on the ground ---

    private static final float[][] COLORS = {
      {0.30f, 0.80f, 0.30f},
      {1.00f, 0.72f, 0.15f},
      {0.95f, 0.25f, 0.20f}};
    /** Width of the rim drawn inside the footprint's edge, the only mark left over the building (retour 1). */
    private static final float LISERE = 0.22f;

    /**
     * Under the ghost: only a rim along its footprint's edge, in the colour of the checks (green, amber or red), on the ground to
     * be; around it the ground the server will prepare ({@link SolApercu}), the pit drawn before the ghost; in front, the
     * front ({@link FaceAvant}). The v1 diagnosis ({@link SolApercu#dev}) puts the v1 veil back over the whole footprint.
     */
    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (!on)
        {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES)
        {
            if (DeplacementMode.actif())
            {
                DeplacementMode.renderAvant(event);
                return;
            }
            // The pit under and around the ghost: before Structurize draws the ghost (after the block entities or the
            // translucent blocks), so that the building stands over it (naif j1, 020; retour 1)
            if (!path && !terraOutil && footprint() != null && terra() && nouveauSol(SolApercu.plan()))
            {
                SolApercu.dessinerFosse(event, placed);
            }
            final BoundingBox emprise = path || terraOutil || surface == null ? null : footprint();
            if (emprise != null)
            {
                // A pit is almost all under the ground: seen through it, or nothing of it shows
                final boolean puits = !hut && supplies == null && surface.getY() - emprise.minY() > emprise.maxY() - surface.getY();
                SolApercu.percer(event, emprise, puits ? emprise.minY() - 1 : surface.getY());
            }
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (DeplacementMode.actif() || mainsVides)
        {
            DeplacementMode.render(event);
            return;
        }
        if (path)
        {
            PathTool.render(event);
            return;
        }
        if (terraOutil)
        {
            TerraTool.render(event);
            return;
        }
        final BoundingBox box = footprint();
        if (box == null || minecraft.level == null)
        {
            return;
        }
        final float[] rgb = couleur();
        final Sol.Plan sol = terra() ? SolApercu.plan() : null;
        final boolean nouveauSol = nouveauSol(sol);
        final boolean voile = SolApercu.dev("v1") && !SolApercu.dev("sansvoile");
        final float fill = placed ? 0.28f : 0.18f;
        final float edge = placed ? 0.85f : 0.55f;
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final Matrix4f matrix = pose.last().pose();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        for (int x = box.minX(); x <= box.maxX(); x++)
        {
            for (int z = box.minZ(); z <= box.maxZ(); z++)
            {
                final boolean rim = x == box.minX() || x == box.maxX() || z == box.minZ() || z == box.maxZ();
                if (!minecraft.level.hasChunk(x >> 4, z >> 4) || !rim && !voile)
                {
                    continue;
                }
                if (voile)
                {
                    // v1, for the diagnosis only: the whole footprint, over the modified columns' faces
                    if (nouveauSol && SolApercu.modifiee(x, z))
                    {
                        continue;
                    }
                    final float y = (nouveauSol ? sol.hauteur() + 1 : minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)) + 0.03f;
                    flat(out, matrix, x, z, x + 1, z + 1, y, rgb, rim ? edge : fill);
                    continue;
                }
                // Over the pit's floor (P + 1.04): the rim is never under it
                final float y = (nouveauSol && surface != null ? surface.getY() + 1 : minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)) + 0.08f;
                if (x == box.minX())
                {
                    flat(out, matrix, x, z, x + LISERE, z + 1, y, rgb, edge);
                }
                if (x == box.maxX())
                {
                    flat(out, matrix, x + 1 - LISERE, z, x + 1, z + 1, y, rgb, edge);
                }
                if (z == box.minZ())
                {
                    flat(out, matrix, x, z, x + 1, z + LISERE, y, rgb, edge);
                }
                if (z == box.maxZ())
                {
                    flat(out, matrix, x, z + 1 - LISERE, x + 1, z + 1, y, rgb, edge);
                }
            }
        }
        final BoundingBox gene = supplies == null ? PlacementCheck.gene() : null;
        if (gene != null)
        {
            contour(out, matrix, minecraft.level, gene, COLORS[2], edge);
        }
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
        if (nouveauSol || sol != null && sol.refus())
        {
            SolApercu.dessiner(event, placed);
        }
        face(event, box, minecraft);
    }

    /** The edge of a building's room on the ground, as the footprint's own rim. */
    private static void contour(final VertexConsumer out, final Matrix4f matrix, final net.minecraft.world.level.Level level, final BoundingBox b,
      final float[] rgb, final float alpha)
    {
        for (int x = b.minX(); x <= b.maxX(); x++)
        {
            for (int z = b.minZ(); z <= b.maxZ(); z += x == b.minX() || x == b.maxX() ? 1 : Math.max(1, b.maxZ() - b.minZ()))
            {
                if (!level.hasChunk(x >> 4, z >> 4))
                {
                    continue;
                }
                final float y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 0.08f;
                if (x == b.minX())
                {
                    flat(out, matrix, x, z, x + LISERE, z + 1, y, rgb, alpha);
                }
                if (x == b.maxX())
                {
                    flat(out, matrix, x + 1 - LISERE, z, x + 1, z + 1, y, rgb, alpha);
                }
                if (z == b.minZ())
                {
                    flat(out, matrix, x, z, x + 1, z + LISERE, y, rgb, alpha);
                }
                if (z == b.maxZ())
                {
                    flat(out, matrix, x, z + 1 - LISERE, x + 1, z + 1, y, rgb, alpha);
                }
            }
        }
    }

    /** Dev switch {@code journal}: the depth probe of the pit, at every stage ({@link SolApercu#sonder}). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderSonde(final RenderLevelStageEvent event)
    {
        SolApercu.sonder(event);
    }

    /** A flat rectangle, drawn from both faces (the camera may be anywhere above). */
    static void flat(final VertexConsumer out, final Matrix4f matrix, final float x0, final float z0, final float x1, final float z1, final float y,
      final float[] rgb, final float a)
    {
        out.addVertex(matrix, x0, y, z0).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(matrix, x0, y, z1).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(matrix, x1, y, z1).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(matrix, x1, y, z0).setColor(rgb[0], rgb[1], rgb[2], a);
    }

    /**
     * The front of the ghost: on the side of its entrance, the band, the chevrons and the word « Entrée » from the door's
     * column, or from the middle of the wall the hut block faces when the plan has no door found.
     */
    private static void face(final RenderLevelStageEvent event, final BoundingBox box, final Minecraft minecraft)
    {
        final Direction side = doorSide();
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        if (side == null || data.getPos() == null || minecraft.level == null || door == null)
        {
            return;
        }
        Integer porte = null;
        if (!door.milieu())
        {
            // The door's cell, turned about the hut block as the ghost is, then in the world
            final BlockPos cell = data.getPos().offset(data.getRotationMirror().applyToPos(door.result().cell().subtract(door.hut())));
            porte = side.getAxis() == Direction.Axis.Z ? cell.getX() : cell.getZ();
        }
        final net.minecraft.world.level.Level level = minecraft.level;
        FaceAvant.dessiner(event, box, side, porte, (x, z) -> SolApercu.solFutur(level, x, z), placed);
    }

    private static boolean nouveauSol(@Nullable final Sol.Plan sol)
    {
        return sol != null && (sol.verdict() == Sol.Verdict.OK || sol.verdict() == Sol.Verdict.APLANIR);
    }

    /** The colour of the checks' verdict: green, amber or red. */
    static float[] couleur()
    {
        return COLORS[switch (worst())
        {
            case OK -> 0;
            case WAIT -> 1;
            case BAD -> 2;
        }];
    }

    // --- Dev switch of the preview ---

    /**
     * Dev client only: {@code /apercu_dev <jetons>} sets the system property {@code interregne.apercu} read by
     * {@link SolApercu#dev} (diagnosis of the v1 layers, front of a plan without a door), {@code /apercu_dev} alone clears it;
     * {@code /apercu_dev shaders on|off} turns Iris on with the Solas pack, or off again (captures under the shader).
     */
    @SubscribeEvent
    public static void onCommands(final RegisterClientCommandsEvent event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        event.getDispatcher().register(Commands.literal("apercu_dev")
          .executes(context -> {
              System.clearProperty("interregne.apercu");
              return 1;
          })
          .then(Commands.literal("shaders").then(Commands.argument("on", BoolArgumentType.bool()).executes(context -> {
              shaders(BoolArgumentType.getBool(context, "on"));
              return 1;
          })))
          .then(Commands.argument("jetons", StringArgumentType.greedyString()).executes(context -> {
              System.setProperty("interregne.apercu", StringArgumentType.getString(context, "jetons"));
              return 1;
          })));
    }

    /** Iris with the first Solas pack of the shaderpacks folder, or no shader; saved, then reloaded. */
    public static void shaders(final boolean on)
    {
        try
        {
            final Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            final Object config = iris.getMethod("getIrisConfig").invoke(null);
            String pack = "";
            if (on)
            {
                final java.nio.file.Path dossier = (java.nio.file.Path) iris.getMethod("getShaderpacksDirectory").invoke(null);
                try (var fichiers = java.nio.file.Files.list(dossier))
                {
                    pack = fichiers.map(f -> f.getFileName().toString()).filter(n -> n.startsWith("Solas") && n.endsWith(".zip")).findFirst().orElse("");
                }
            }
            config.getClass().getMethod("setShaderPackName", String.class).invoke(config, pack);
            config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, on && !pack.isEmpty());
            config.getClass().getMethod("save").invoke(config);
            iris.getMethod("reload").invoke(null);
            InterregneMod.LOGGER.info("[apercu_dev] shaders {} ({})", on && !pack.isEmpty() ? "allumés" : "coupés", pack);
        }
        catch (final ReflectiveOperationException | java.io.IOException | RuntimeException e)
        {
            InterregneMod.LOGGER.warn("[apercu_dev] shaders non changés", e);
        }
    }
}
