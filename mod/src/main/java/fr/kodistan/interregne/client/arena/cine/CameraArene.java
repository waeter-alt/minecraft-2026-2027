package fr.kodistan.interregne.client.arena.cine;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The camera of the arena's staged views (first welcome, respawn screen): a local entity, never in the world, placed anew
 * at each frame by the film that holds it. Nothing is asked of the server and nobody else sees anything. It lets go by
 * itself when the world changes or when something else takes the camera.
 * <p>
 * The game is held in the first person view meanwhile: in the back view Minecraft pulls the camera four blocks away from
 * where the film puts it, and Shoulder Surfing turns it its own way. The player's view comes back with the camera.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class CameraArene
{
    /** One frame's view. {@code fov} in degrees, vertical. */
    public record Vue(Vec3 oeil, Vec3 cible, double fov)
    {
    }

    /** Gives the view of the frame about to be drawn; null keeps the last one. */
    public interface Film
    {
        @Nullable
        Vue image();
    }

    @Nullable
    private static Marker camera;
    @Nullable
    private static Film film;
    @Nullable
    private static Vue vue;
    /** The player's own view, to give back; null when the camera is not held. */
    @Nullable
    private static CameraType avant;
    private static boolean epaule;

    private CameraArene()
    {
    }

    /** Takes the camera, or passes it from one film to the next without a jump back to the player. */
    public static void tourner(final Film nouveau)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
        {
            return;
        }
        if (camera == null || camera.level() != minecraft.level)
        {
            camera = new Marker(EntityType.MARKER, minecraft.level);
            final Vec3 yeux = minecraft.player.getEyePosition();
            camera.moveTo(yeux.x, yeux.y, yeux.z, minecraft.player.getYRot(), minecraft.player.getXRot());
            camera.setOldPosAndRot();
            arreter(minecraft.player);
        }
        film = nouveau;
        premierePersonne(minecraft);
        minecraft.setCameraEntity(camera);
        poser();
    }

    /**
     * The game reads the keys only for the entity that holds the camera, and leaves the last ones on: a player who came in
     * walking went on for ten blocks behind the film, out of the room, and the server was told of it only at the end.
     */
    private static void arreter(final LocalPlayer joueur)
    {
        joueur.xxa = 0;
        joueur.zza = 0;
        joueur.setJumping(false);
        joueur.setSprinting(false);
        joueur.setDeltaMovement(0, joueur.getDeltaMovement().y, 0);
    }

    /** Back to the player's eyes. Harmless when the camera is not held. */
    public static void couper()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (camera != null && minecraft.getCameraEntity() == camera && minecraft.player != null)
        {
            minecraft.setCameraEntity(minecraft.player);
        }
        lacher(minecraft);
    }

    private static void lacher(final Minecraft minecraft)
    {
        camera = null;
        film = null;
        vue = null;
        if (avant != null)
        {
            minecraft.options.setCameraType(avant);
            if (epaule)
            {
                Epaule.rendre();
            }
        }
        avant = null;
        epaule = false;
    }

    /** Another view set during a film (dismounting, the end of a Rage) is the one the player gets back. */
    private static void premierePersonne(final Minecraft minecraft)
    {
        final CameraType actuelle = minecraft.options.getCameraType();
        if (avant == null || actuelle != CameraType.FIRST_PERSON)
        {
            avant = actuelle;
            epaule = ModList.get().isLoaded("shouldersurfing") && Epaule.active();
        }
        if (actuelle != CameraType.FIRST_PERSON)
        {
            minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        }
    }

    /** Apart, so that a game without Shoulder Surfing never loads its classes. */
    private static final class Epaule
    {
        static boolean active()
        {
            return com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing.getInstance().isShoulderSurfing();
        }

        static void rendre()
        {
            com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing.getInstance()
              .changePerspective(com.github.exopandora.shouldersurfing.api.client.Perspective.SHOULDER_SURFING);
        }
    }

    public static boolean active()
    {
        return camera != null;
    }

    /** The view of the last frame, null when the camera is not held. */
    @Nullable
    public static Vue vue()
    {
        return vue;
    }

    private static void poser()
    {
        final Vue image = film == null ? null : film.image();
        if (image == null || camera == null)
        {
            return;
        }
        vue = image;
        final Vec3 vers = image.cible().subtract(image.oeil());
        final float yaw = (float) (Mth.atan2(vers.z, vers.x) * Mth.RAD_TO_DEG) - 90;
        final float pitch = (float) -(Mth.atan2(vers.y, Math.hypot(vers.x, vers.z)) * Mth.RAD_TO_DEG);
        camera.moveTo(image.oeil().x, image.oeil().y, image.oeil().z, yaw, pitch);
        // No interpolation between ticks: the film already gives one view per frame
        camera.setOldPosAndRot();
    }

    @SubscribeEvent
    public static void onFrame(final RenderFrameEvent.Pre event)
    {
        if (camera == null)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || camera.level() != minecraft.level || minecraft.getCameraEntity() != camera)
        {
            lacher(minecraft);
            return;
        }
        premierePersonne(minecraft);
        poser();
    }

    @SubscribeEvent
    public static void onFov(final ViewportEvent.ComputeFov event)
    {
        if (camera != null && vue != null)
        {
            event.setFOV(vue.fov());
        }
    }

    @SubscribeEvent
    public static void onRenderHand(final RenderHandEvent event)
    {
        if (camera != null)
        {
            event.setCanceled(true);
        }
    }
}
