package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.giant.GiantAnimatable;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Third person while the local player is a giant (docs/oneshot/arenes-geant-conception.md, 4.1): a giant seen from its
 * own eyes would only show its fists. First person is put back to the back view, even after F5; the view from before
 * comes back at the Rage's end, only if it was changed here. Shoulder Surfing already works in the back view: left as
 * it is.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class GiantCamera
{
    /**
     * The giant's framing, on top of the usual third-person camera: further back, higher and to the side, so that the
     * hunched back never covers the crosshair (Duncan, 2026-12-12). In blocks, for a giant of {@link #TUNED_SCALE} (they
     * were tuned on it), and grown with the giant ({@link #back()}...): the giant got half as tall again on 2026-12-14.
     * With Shoulder Surfing, added to its own offset (CombatCameraPlugin), the side one on the side it already leans to;
     * without it, by CameraMixin.
     */
    public static final double BACK = 3.0;
    public static final double UP = 1.1;
    public static final double SIDE = 1.4;
    public static final double TUNED_SCALE = 1.5;

    /** The local giant's size against the one the offsets were tuned on, never under 1. */
    private static double grown()
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? 1 : Math.max(1, mc.player.getScale() / TUNED_SCALE);
    }

    public static double back()
    {
        return BACK * grown();
    }

    public static double up()
    {
        return UP * grown();
    }

    public static double side()
    {
        return SIDE * grown();
    }

    /** The view to give back at the end, null when this class changed nothing. */
    @Nullable
    private static CameraType before;

    private GiantCamera()
    {
    }

    /** Whether the local player is a giant seen from behind: the framing above applies. */
    public static boolean framed()
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.player != null && GiantAnimatable.isGiant(mc.player) && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK;
    }

    /** Further back without Shoulder Surfing (it sets its own distance, CombatCameraPlugin adds to it). */
    @SubscribeEvent
    public static void onDistance(final CalculateDetachedCameraDistanceEvent event)
    {
        if (framed() && !shoulderSurfing())
        {
            event.setDistance(event.getDistance() + (float) back());
        }
    }

    /**
     * The vanilla camera's position moved up and to the right of the screen, stopped short of a wall (called by
     * CameraMixin at the end of the camera's setup, only without Shoulder Surfing).
     */
    public static Vec3 offset(final BlockGetter level, final Entity entity, final Vec3 from, final Vector3f up, final Vector3f left)
    {
        final double u = up();
        final double s = side();
        final Vec3 to = from.add(up.x() * u - left.x() * s, up.y() * u - left.y() * s, up.z() * u - left.z() * s);
        final BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
        if (hit.getType() == HitResult.Type.MISS)
        {
            return to;
        }
        final Vec3 way = to.subtract(from);
        final double length = way.length();
        final double kept = Math.max(0, from.distanceTo(hit.getLocation()) - 0.2);
        return length < 1.0e-6 ? from : from.add(way.scale(kept / length));
    }

    /** Shoulder Surfing loaded and on: its own camera, which CombatCameraPlugin frames. */
    public static boolean shoulderSurfing()
    {
        return ModList.get().isLoaded("shouldersurfing") && Shoulder.on();
    }

    /** Only loaded with that mod. */
    private static final class Shoulder
    {
        static boolean on()
        {
            return com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing.getInstance().isShoulderSurfing();
        }
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
        {
            return;
        }
        if (GiantAnimatable.isGiant(mc.player))
        {
            if (mc.options.getCameraType() == CameraType.FIRST_PERSON)
            {
                if (before == null)
                {
                    before = CameraType.FIRST_PERSON;
                }
                set(mc, CameraType.THIRD_PERSON_BACK);
            }
        }
        else
        {
            giveBack(mc);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        giveBack(Minecraft.getInstance());
    }

    private static void giveBack(final Minecraft mc)
    {
        if (before != null)
        {
            final CameraType view = before;
            before = null;
            set(mc, view);
        }
    }

    private static void set(final Minecraft mc, final CameraType view)
    {
        if (mc.options.getCameraType() == view)
        {
            return;
        }
        final boolean wasFirst = mc.options.getCameraType().isFirstPerson();
        mc.options.setCameraType(view);
        if (wasFirst != view.isFirstPerson())
        {
            // As vanilla's F5 does when it crosses first person
            mc.levelRenderer.needsUpdate();
        }
    }
}
