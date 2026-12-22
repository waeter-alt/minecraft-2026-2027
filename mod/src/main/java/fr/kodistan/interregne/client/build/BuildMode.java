package fr.kodistan.interregne.client.build;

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
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.mixin.client.AbstractBlueprintManipulationWindowAccessor;
import fr.kodistan.interregne.mixin.client.WindowSuppliesInvoker;
import fr.kodistan.interregne.client.camera.AerialCamera;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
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
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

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
    /** How far from where the mode started the camera may roam: the chunks around the player are the ones the client has. */
    private static final double RANGE = 110;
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
    /** A building's placement order left during this session (the tutorial's « Valider » is then done). */
    private static boolean ordered;
    @Nullable
    private static Component message;
    private static long messageAt;

    private static List<PlacementCheck.Row> checks = List.of();
    private static String checksKey = "";
    private static long checksAt;

    /**
     * Where the loaded variant's entrance is, in the blueprint as stored (not turned), with its hut block: what the green
     * arrow is drawn from. Null for a plan without a door found (listed by DoorSideCatalogueTest) or without a hut.
     */
    @Nullable
    private static Door door;
    /** {@link DoorSide} once per variant file: a big plan's way out takes a few milliseconds to find. */
    private static final Map<String, Optional<Door>> DOORS = new ConcurrentHashMap<>();

    private record Door(DoorSide.Result result, BlockPos hut)
    {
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
        key = KEY;
        supplies = null;
        path = false;
        PathTool.reset();
        terraOutil = false;
        TerraTool.reset();
        if (refs.isEmpty() || !load(refs.get(Math.min(variant, refs.size() - 1)), RotationMirror.NONE))
        {
            return false;
        }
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
        checksKey = "";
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
        final boolean back = switching && supplies != null;
        switching = false;
        path = false;
        PathTool.reset();
        terraOutil = false;
        TerraTool.reset();
        RenderingCache.removeBlueprint(KEY);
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
        checksKey = "";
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
     * catalogue when the mode is not up yet (the caller then shows a {@link BuildModeScreen}), or from the mode itself.
     */
    public static void beginPath()
    {
        key = KEY;
        supplies = null;
        switching = false;
        RenderingCache.removeBlueprint(KEY);
        pack = null;
        variants = List.of();
        variantIndex = 0;
        name = "Chemin à la main";
        buildingId = "";
        hut = false;
        surface = null;
        hauteurFixe = false;
        SolApercu.vider();
        placed = false;
        message = null;
        checks = List.of();
        checksKey = "";
        PathTool.reset();
        terraOutil = false;
        TerraTool.reset();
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
     * Starts the terraforming tool instead of placing a building: zones stamped on the ground, priced by the blocks moved
     * (conception C). From the catalogue when the mode is not up yet (the caller then shows a {@link BuildModeScreen}).
     */
    public static void beginTerra()
    {
        beginPath();
        path = false;
        PathTool.reset();
        name = "Terraformation";
        terraOutil = true;
    }

    /** From the catalogue: the build mode opens on the terraforming tool. */
    public static void openTerra()
    {
        beginTerra();
        Minecraft.getInstance().setScreen(new BuildModeScreen());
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

    /**
     * The window to choose another style opens over the mode; the plan loads again when it is done.
     */
    static void chooseStyle()
    {
        if (supplies != null)
        {
            switching = true;
            ((WindowSuppliesInvoker) supplies).interregne$switchPack();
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
        pack = ref.pack();
        anchorHeight = BlueprintTagUtils.getGroundAnchorOffset(blueprint, 1);
        return true;
    }

    @Nullable
    private static Door doorOf(final Blueprint blueprint)
    {
        if (blueprint.getRotationMirror() != RotationMirror.NONE)
        {
            // Never the case for a blueprint just read from its file; a turned one would give a side already turned
            return null;
        }
        try
        {
            final BlueprintGrid grid = new BlueprintGrid(blueprint);
            final DoorSide.Result result = grid.hasHut() ? DoorSide.find(grid) : null;
            return result == null ? null : new Door(result, grid.hut());
        }
        catch (final RuntimeException e)
        {
            // The arrow is a help: a plan it cannot read is placed without it
            InterregneMod.LOGGER.warn("L'Interregne: no door side for {}", blueprint.getFileName(), e);
            return null;
        }
    }

    /**
     * The side of the ghost its entrance faces, turned and mirrored as the ghost is, or null when there is no arrow.
     */
    @Nullable
    public static Direction doorSide()
    {
        if (door == null || !hut || supplies != null || path || !hasBuilding())
        {
            return null;
        }
        return DoorSide.rotate(door.result().side(), RenderingCache.getOrCreateBlueprintPreviewData(key).getRotationMirror());
    }

    /**
     * UiShot ({@code client/dev/tuto/PorteShots}): this blueprint's ghost set down on this ground block, turned this way, as
     * a player would have placed it. The caller then shows a {@link BuildModeScreen}. False when the plan cannot be read.
     */
    public static boolean showForUiShot(final CatalogueIndex.Ref ref, final String label, final BlockPos ground, final RotationMirror rotation)
    {
        key = KEY;
        supplies = null;
        switching = false;
        path = false;
        PathTool.reset();
        terraOutil = false;
        TerraTool.reset();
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
        checksKey = "";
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
        final RotationMirror rotation = RenderingCache.getOrCreateBlueprintPreviewData(key).getRotationMirror();
        final int next = Math.floorMod(variantIndex + step, variants.size());
        if (load(variants.get(next), rotation))
        {
            variantIndex = next;
            applyPosition();
        }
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
        if (path || terraOutil)
        {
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
        if (!ClientTutorial.guide())
        {
            AerialCamera.start(player, minecraft.player.getYRot(), RANGE);
            return;
        }
        // During the tutorial the mode always opens the same way: north at the top, over the town hall (over the player
        // before the town), high enough to see every building (tour 1, E2). Opened from the player's own look, the town
        // turned at every opening and the player lost where he had built (naif-3, 084, 107, 142)
        final IColonyView town = ClientTutorial.colony();
        final IBuildingView hall = town == null ? null : town.getTownHall();
        if (hall == null)
        {
            AerialCamera.start(player, NORD, RANGE);
            return;
        }
        final BlockPos centre = hall.getPosition();
        AerialCamera.start(centre, NORD, centre, RANGE);
        AerialCamera.standBackAtLeast(vueVille(centre, town.getBuildings().stream().map(IBuildingView::getPosition).toList()));
    }

    /** The camera's yaw looking north: north at the top of the screen. */
    static final float NORD = 180;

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
        key = KEY;
        switching = false;
        path = false;
        PathTool.reset();
        terraOutil = false;
        TerraTool.reset();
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
        else if (hasBuilding() && !placed)
        {
            surface = hit.getBlockPos();
            applyPosition();
        }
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
        else if (terraOutil)
        {
            TerraTool.add(hit);
        }
        else if (hasBuilding())
        {
            surface = hit.getBlockPos();
            applyPosition();
            placed = true;
        }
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
        if (surface == null || !hasBuilding())
        {
            return;
        }
        if (terra())
        {
            surface = new BlockPos(surface.getX(), hauteurTerra(surface), surface.getZ());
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
    private static int hauteurTerra(final BlockPos aimed)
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
          anchor, buildingId, decalage);
        return p == Sol.SANS_HAUTEUR ? aimed.getY() : p;
    }

    static void rotate(final Rotation rotation)
    {
        if (hasBuilding())
        {
            RenderingCache.getOrCreateBlueprintPreviewData(key).rotate(rotation);
            if (terra())
            {
                applyPosition();
            }
        }
    }

    static void mirror()
    {
        if (hasBuilding())
        {
            RenderingCache.getOrCreateBlueprintPreviewData(key).mirror();
            if (terra())
            {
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
     * What the client can tell of the spot (colony, free ground, uniqueness, the ground to prepare), made again when the ghost moved or now and then.
     */
    static List<PlacementCheck.Row> checks()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (path)
        {
            checks = PathTool.checks();
            return checks;
        }
        if (terraOutil)
        {
            checks = TerraTool.checks();
            return checks;
        }
        final BoundingBox box = footprint();
        if (box == null || minecraft.level == null)
        {
            return List.of();
        }
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        final String stamp = box + "|" + variantIndex + "|" + buildingId + "|" + data.getRotationMirror();
        final long now = Util.getMillis();
        if (!stamp.equals(checksKey) || now - checksAt > CHECK_EVERY_MS)
        {
            checksKey = stamp;
            checksAt = now;
            final PlacementCheck.Plan plan = new PlacementCheck.Plan(pack, subPath(data.getBlueprint()), data.getRotationMirror());
            if (terra())
            {
                SolApercu.actualiser(minecraft.level, box, plan, data.getPos(), anchorHeight, buildingId);
            }
            else
            {
                SolApercu.vider();
            }
            checks = supplies != null && minecraft.player != null
              ? PlacementCheck.ofSupplies(minecraft.level, isCamp(), data.getPos(), data.getBlueprint(), minecraft.player)
              : PlacementCheck.of(minecraft.level, box, data.getPos(), buildingId, hut, plan, terra() ? SolApercu.plan() : null);
        }
        return checks;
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
            return TerraTool.send();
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
            end();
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
        // Choosing another style puts MineColonies' window over the mode: it comes back, or the screen closes and the mode ends
        final boolean choosing = switching && minecraft.screen != null;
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

    /**
     * The ground under the ghost, tinted by what the checks say: green, amber or red; stronger once set down. Drawn column
     * by column at the height of the terrain so a slope does not bury it.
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
            // The dig under the ghost, drawn through the ground: before Structurize draws the ghost (after the block entities or
            // the translucent blocks), so that the building covers it instead of the other way round (naif j1, 020)
            if (!path && !terraOutil && footprint() != null && terra() && nouveauSol(SolApercu.plan()))
            {
                SolApercu.dessiner(event, placed, true);
            }
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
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
        // The ground the server will prepare: the footprint lies on the new ground (P + 1), the changed columns are drawn by
        // SolApercu at their future height
        final Sol.Plan sol = terra() ? SolApercu.plan() : null;
        final boolean nouveauSol = nouveauSol(sol);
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
                if (!minecraft.level.hasChunk(x >> 4, z >> 4))
                {
                    continue;
                }
                if (nouveauSol && SolApercu.modifiee(x, z))
                {
                    continue;
                }
                final float y = (nouveauSol ? sol.hauteur() + 1 : minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)) + 0.03f;
                final boolean rim = x == box.minX() || x == box.maxX() || z == box.minZ() || z == box.maxZ();
                final float a = rim ? edge : fill;
                out.addVertex(matrix, x, y, z).setColor(rgb[0], rgb[1], rgb[2], a);
                out.addVertex(matrix, x, y, z + 1).setColor(rgb[0], rgb[1], rgb[2], a);
                out.addVertex(matrix, x + 1, y, z + 1).setColor(rgb[0], rgb[1], rgb[2], a);
                out.addVertex(matrix, x + 1, y, z).setColor(rgb[0], rgb[1], rgb[2], a);
            }
        }
        doorArrow(minecraft, box, matrix, out);
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
        if (nouveauSol)
        {
            SolApercu.dessiner(event, placed, false);
        }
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

    // --- Green door arrow ---

    private static final float[] DOOR_GREEN = {0.30f, 0.85f, 0.30f};
    /** The arrow's length outside the footprint, its shaft's half width, its head's half width and length. */
    private static final float ARROW_LENGTH = 3f;
    private static final float SHAFT_HALF = 0.22f;
    private static final float HEAD_HALF = 0.75f;
    private static final float HEAD_LENGTH = 1.25f;

    /**
     * A flat green arrow on the ground, just outside the footprint in front of the entrance, pointing out of it: the way
     * the building faces (tutoriel 1b, point 8). Green whatever the checks say, stronger once the ghost is set down.
     */
    private static void doorArrow(final Minecraft minecraft, final BoundingBox box, final Matrix4f matrix, final VertexConsumer out)
    {
        final Direction side = doorSide();
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(key);
        if (side == null || data.getPos() == null || minecraft.level == null || door == null)
        {
            return;
        }
        // The door's cell, turned about the hut block as the ghost is, then in the world
        final BlockPos cell = data.getPos().offset(data.getRotationMirror().applyToPos(door.result().cell().subtract(door.hut())));
        final int ox = side.getStepX();
        final int oz = side.getStepZ();
        // Base of the arrow: the footprint's edge on that side, across from the door
        final double baseX = ox > 0 ? box.maxX() + 1 : ox < 0 ? box.minX() : Mth.clamp(cell.getX(), box.minX(), box.maxX()) + 0.5;
        final double baseZ = oz > 0 ? box.maxZ() + 1 : oz < 0 ? box.minZ() : Mth.clamp(cell.getZ(), box.minZ(), box.maxZ()) + 0.5;
        // Laid on the highest ground under it, so a slope does not bury it
        int ground = Integer.MIN_VALUE;
        for (int i = 0; i < (int) ARROW_LENGTH; i++)
        {
            final int x = (int) Math.floor(baseX + ox * (i + 0.5));
            final int z = (int) Math.floor(baseZ + oz * (i + 0.5));
            if (minecraft.level.hasChunk(x >> 4, z >> 4))
            {
                ground = Math.max(ground, minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
            }
        }
        if (ground == Integer.MIN_VALUE)
        {
            return;
        }
        final float y = ground + 0.06f;
        final float a = placed ? 0.95f : 0.7f;
        final float neck = ARROW_LENGTH - HEAD_LENGTH;
        // u along the arrow (out of the door), v across it
        quad(out, matrix, baseX, baseZ, ox, oz, y, a, 0.15f, -SHAFT_HALF, neck, -SHAFT_HALF, neck, SHAFT_HALF, 0.15f, SHAFT_HALF);
        quad(out, matrix, baseX, baseZ, ox, oz, y, a, neck, -HEAD_HALF, ARROW_LENGTH, 0, ARROW_LENGTH, 0, neck, HEAD_HALF);
    }

    /**
     * Four (u, v) corners in the arrow's frame, drawn from both faces (the camera may be anywhere above).
     */
    private static void quad(final VertexConsumer out, final Matrix4f matrix, final double baseX, final double baseZ, final int ox, final int oz, final float y,
      final float a, final float... uv)
    {
        final float[] xs = new float[4];
        final float[] zs = new float[4];
        for (int i = 0; i < 4; i++)
        {
            final float u = uv[i * 2];
            final float v = uv[i * 2 + 1];
            // v runs to the right of the arrow: (ox, oz) turned a quarter
            xs[i] = (float) (baseX + ox * u - oz * v);
            zs[i] = (float) (baseZ + oz * u + ox * v);
        }
        for (int i = 0; i < 4; i++)
        {
            out.addVertex(matrix, xs[i], y, zs[i]).setColor(DOOR_GREEN[0], DOOR_GREEN[1], DOOR_GREEN[2], a);
        }
        for (int i = 3; i >= 0; i--)
        {
            out.addVertex(matrix, xs[i], y, zs[i]).setColor(DOOR_GREEN[0], DOOR_GREEN[1], DOOR_GREEN[2], a);
        }
    }
}
