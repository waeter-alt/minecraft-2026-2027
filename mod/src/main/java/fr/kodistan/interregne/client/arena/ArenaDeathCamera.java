package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The view of a player dead in the arena: a local entity, never added to the world, rises from the place of death to a
 * point above and behind it and looks down on it ({@code Minecraft.setCameraEntity}). The player themselves is far away
 * at the arena's death view point, invisible. Back to the player at the respawn or when leaving the arena.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ArenaDeathCamera
{
    private static final double UP = 10;
    private static final double BACK = 8;
    private static final long RISE_MS = 900;

    @Nullable
    private static Marker camera;
    private static Vec3 from = Vec3.ZERO;
    private static Vec3 to = Vec3.ZERO;
    private static float startPitch;
    private static float pitch;
    private static long startedAt;

    private ArenaDeathCamera()
    {
    }

    static void start(final Vec3 death)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
        {
            return;
        }
        final float yaw = minecraft.player.getYRot();
        final double radians = Math.toRadians(yaw);
        from = death.add(0, minecraft.player.getEyeHeight(), 0);
        // Behind the place of death along the way the player looked, so the view keeps their bearings
        final Vec3 wanted = new Vec3(death.x + Math.sin(radians) * BACK, death.y + UP, death.z - Math.cos(radians) * BACK);
        // Under a ceiling or a bridge the point above would be inside the blocks: stop half a block short of them
        final HitResult hit = minecraft.level.clip(new ClipContext(from, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, minecraft.player));
        to = hit.getType() == HitResult.Type.MISS ? wanted : from.lerp(hit.getLocation(), Math.max(0, 1 - 0.5 / Math.max(0.5, from.distanceTo(hit.getLocation()))));
        pitch = (float) Math.toDegrees(Math.atan2(to.y - death.y, Math.max(0.01, Math.hypot(to.x - death.x, to.z - death.z))));
        if (camera == null || camera.level() != minecraft.level)
        {
            camera = new Marker(EntityType.MARKER, minecraft.level);
        }
        startPitch = minecraft.player.getXRot();
        camera.moveTo(from.x, from.y, from.z, yaw, startPitch);
        camera.setOldPosAndRot();
        startedAt = Util.getMillis();
        minecraft.setCameraEntity(camera);
    }

    public static void stop()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (camera != null && minecraft.getCameraEntity() == camera && minecraft.player != null)
        {
            minecraft.setCameraEntity(minecraft.player);
        }
        camera = null;
    }

    public static boolean active()
    {
        return camera != null;
    }

    @SubscribeEvent
    public static void onClientTick(final ClientTickEvent.Post event)
    {
        if (camera == null)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || camera.level() != minecraft.level || minecraft.getCameraEntity() != camera)
        {
            // A new world or dimension, or something else took the camera
            camera = null;
            return;
        }
        final float t = Mth.clamp((Util.getMillis() - startedAt) / (float) RISE_MS, 0f, 1f);
        final float eased = 1f - (1f - t) * (1f - t) * (1f - t);
        camera.setOldPosAndRot();
        final Vec3 at = from.lerp(to, eased);
        camera.setPos(at.x, at.y, at.z);
        camera.setXRot(Mth.lerp(eased, startPitch, pitch));
    }

    /** No first-person hand floating in front of the view from above. */
    @SubscribeEvent
    public static void onRenderHand(final RenderHandEvent event)
    {
        if (camera != null)
        {
            event.setCanceled(true);
        }
    }
}
