package fr.kodistan.interregne.client.build;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.network.messages.BuildToolPlacementMessage;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.BuildToolMode;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The build mode: the player picks a building in the catalogue, the camera rises above the colony and the building's
 * ghost follows the mouse over the ground. Replaces Structurize's build tool window. This holds the session (the camera,
 * the hidden HUD), the building being placed and the order sent to the server; {@link BuildModeScreen} is its face.
 * <p>
 * The ghost is Structurize's own: it draws whatever sits in its rendering cache under the key "blueprint", which is also
 * what MineColonies reads to show the neighbouring buildings at their maximum level while the wand is in hand.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class BuildMode
{
    private static final String KEY = "blueprint";
    /** How far from where the mode started the camera may roam: the chunks around the player are the ones the client has. */
    private static final double RANGE = 110;
    private static final long MESSAGE_MS = 7000;

    private static boolean on;
    private static boolean savedHideGui;
    @Nullable
    private static String pack;
    private static String name = "";
    /** Height of the anchor over the ground block it stands on, from the blueprint's own ground-level tag. */
    private static int anchorHeight = 1;
    @Nullable
    private static Component message;
    private static long messageAt;

    private BuildMode()
    {
    }

    /**
     * The wand was used: the catalogue asks what to build, then the camera takes over.
     */
    public static void open()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
        {
            return;
        }
        CatalogueScreen.open(minecraft.player.blockPosition(), null);
    }

    /**
     * Makes the blueprint of this catalogue entry the one being placed. False when it cannot be loaded.
     */
    public static boolean begin(final CatalogueIndex.Ref ref, final String label)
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
        // A fresh preview each time, so no rotation of the previous building carries over
        RenderingCache.removeBlueprint(KEY);
        RenderingCache.getOrCreateBlueprintPreviewData(KEY).setBlueprint(blueprint);
        pack = ref.pack();
        name = label;
        anchorHeight = BlueprintTagUtils.getGroundAnchorOffset(blueprint, 1);
        message = null;
        return true;
    }

    public static boolean hasBuilding()
    {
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
        AerialCamera.start(minecraft.player.blockPosition(), minecraft.player.getYRot(), RANGE);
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
        pack = null;
        message = null;
    }

    /**
     * The mouse points at this block of ground: the building's anchor goes where the blueprint's ground level meets it.
     */
    static void aim(final BlockHitResult hit)
    {
        if (!hasBuilding())
        {
            return;
        }
        final BlockPos pos = hit.getBlockPos().above(anchorHeight);
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(KEY);
        // Only a real change: setting the position may send it to the server
        if (!pos.equals(data.getPos()))
        {
            data.setPos(pos);
        }
    }

    static void rotate(final Rotation rotation)
    {
        if (hasBuilding())
        {
            RenderingCache.getOrCreateBlueprintPreviewData(KEY).rotate(rotation);
        }
    }

    static void mirror()
    {
        if (hasBuilding())
        {
            RenderingCache.getOrCreateBlueprintPreviewData(KEY).mirror();
        }
    }

    /**
     * Sends the placement order for the ghost where it stands, the way the build tool window did. False when nothing is placed
     * yet. The server answers only by chat, when it refuses.
     */
    static boolean send()
    {
        if (!hasBuilding())
        {
            return false;
        }
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData(KEY);
        final Blueprint blueprint = data.getBlueprint();
        if (blueprint == null || data.getPos() == null)
        {
            return false;
        }
        final String subPath = StructurePacks.getStructurePack(pack).getSubPath(blueprint.getFilePath().resolve(blueprint.getFileName() + ".blueprint"));
        BuildToolMode.beforePlacement();
        // Survival also in creative: our server checks (unique huts, overlap) and the creative shortcut live in that handler
        new BuildToolPlacementMessage(BuildToolPlacementMessage.HandlerType.Survival, "minecolonies", pack, subPath, data.getPos(), data.getRotationMirror())
          .sendToServer();
        return true;
    }

    /**
     * The last chat line the server sent during the last few seconds (a refusal, mostly), or null.
     */
    @Nullable
    static Component recentMessage()
    {
        return message != null && Util.getMillis() - messageAt < MESSAGE_MS ? message : null;
    }

    @SubscribeEvent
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
        if (minecraft.player == null || minecraft.level == null || !(minecraft.screen instanceof BuildModeScreen || minecraft.screen instanceof ParchmentScreen))
        {
            end();
        }
    }
}
