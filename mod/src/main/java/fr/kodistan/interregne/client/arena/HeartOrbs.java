package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

/**
 * A heart taken (retours 3, critère 7): a dozen glowing orbs leave the place it was taken, six for the health bar and
 * six for the food bar, and the two bars swell for {@value #PULSE} ticks when the first ones land. The path is a pure
 * function of the orb and of its progress (HeartOrbsTest); only the place it starts from is read on the camera, once.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class HeartOrbs
{
    static final int ORBS = 12;
    /** Ticks between two orbs of the same bar. */
    static final float STAGGER = 0.8F;
    /** Ticks an orb flies. */
    static final float FLIGHT = 11F;
    /** Ticks the bars swell, from the first landing. */
    static final int PULSE = 8;
    static final float GROWTH = 0.22F;
    /** Everything is over: the last orbs landed before the end of the swell. */
    static final float END = FLIGHT + PULSE;
    /** The lowest an orb starts, in the screen's height: under it, the flight to the bars would not be seen. */
    static final float LOWEST_START = 0.62F;
    /** The middle of each bar from the screen's centre, and above its bottom. */
    private static final float BAR_FROM_CENTRE = 50.5F;
    private static final float BAR_ABOVE_BOTTOM = 34.5F;

    @Nullable
    private static Vec3 source;
    /** Where the orbs leave from, as shares of the screen; null until the first frame. */
    @Nullable
    private static float[] start;
    private static int color;
    private static long startedAt;
    /** UiShot: the age held still, in milliseconds; negative while the clock runs. */
    private static long held = -1;
    @Nullable
    private static ResourceLocation swollen;

    private HeartOrbs()
    {
    }

    static void start(final Vec3 from, final int rgb)
    {
        source = from;
        start = null;
        color = rgb;
        startedAt = System.currentTimeMillis();
    }

    /** UiShot: the animation held at this age, until {@link #clear}. */
    public static void hold(final long ageMillis)
    {
        held = ageMillis;
    }

    public static void clear()
    {
        source = null;
        held = -1;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The path, pure

    static float delay(final int orb)
    {
        return orb / 2 * STAGGER;
    }

    /** 0 while the orb waits and as it leaves, 1 once it is in its bar. */
    static float progress(final int orb, final float ticks)
    {
        return Math.clamp((ticks - delay(orb)) / FLIGHT, 0F, 1F);
    }

    /** Even orbs go to the health bar, left of the centre; odd ones to the food bar, right of it. */
    static float side(final int orb)
    {
        return orb % 2 == 0 ? -1F : 1F;
    }

    /** Where the orb lands: along its bar. */
    static float[] end(final int orb, final int width, final int height)
    {
        return new float[] {width / 2F + side(orb) * (BAR_FROM_CENTRE + (orb / 2 - 2.5F) * 6F), height - BAR_ABOVE_BOTTOM};
    }

    /** The orb's place: it bursts out of the start to its bar's side, then dives on the bar from above. */
    static float[] at(final int orb, final float progress, final float startX, final float startY, final int width, final int height)
    {
        final float[] end = end(orb, width, height);
        final int rank = orb / 2;
        final float unit = height / 250F;
        final float x1 = startX + side(orb) * (16F + 9F * rank) * unit;
        final float y1 = startY - (36F - 9F * rank) * unit;
        final float x2 = end[0] + side(orb) * (6F + 4F * rank) * unit;
        final float y2 = end[1] - (48F - 4F * rank) * unit;
        final float t = progress * progress * (3F - 2F * progress);
        final float u = 1F - t;
        final float a = u * u * u;
        final float b = 3F * u * u * t;
        final float c = 3F * u * t * t;
        final float d = t * t * t;
        return new float[] {a * startX + b * x1 + c * x2 + d * end[0], a * startY + b * y1 + c * y2 + d * end[1]};
    }

    /** The bars' size: 1, then up and back over {@value #PULSE} ticks from the first landing. */
    static float pulse(final float ticks)
    {
        if (ticks <= FLIGHT || ticks >= END)
        {
            return 1F;
        }
        return 1F + GROWTH * Mth.sin((float) Math.PI * (ticks - FLIGHT) / PULSE);
    }

    /**
     * The screen's place of a point given from the camera, as shares of the width and height, brought back where a
     * flight to the bars shows: a heart taken at one's own feet is under or behind the view.
     *
     * @param forward    along the view
     * @param right      to the right of the view
     * @param up         above the view
     * @param tanHalfFov tangent of half the vertical field of view
     */
    static float[] project(final double forward, final double right, final double up, final double tanHalfFov, final double aspect)
    {
        if (forward < 0.1)
        {
            return new float[] {(float) (0.5 + Math.clamp(right, -1, 1) * 0.2), LOWEST_START};
        }
        final double x = 0.5 + right / (forward * tanHalfFov * aspect) / 2;
        final double y = 0.5 - up / (forward * tanHalfFov) / 2;
        return new float[] {(float) Math.clamp(x, 0.12, 0.88), (float) Math.clamp(y, 0.2, LOWEST_START)};
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Drawing

    private static float ticks()
    {
        return (held >= 0 ? held : System.currentTimeMillis() - startedAt) / 50F;
    }

    private static boolean running()
    {
        if (source != null && ticks() >= END)
        {
            source = null;
        }
        return source != null && ClientArena.inArena();
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_heart_orbs"), HeartOrbs::render);
    }

    /** Lowest, so that nothing cancels the bar once its pose is pushed: the Post that pops it then always comes. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeBar(final RenderGuiLayerEvent.Pre event)
    {
        final float side = VanillaGuiLayers.PLAYER_HEALTH.equals(event.getName()) ? -1F
          : VanillaGuiLayers.FOOD_LEVEL.equals(event.getName()) ? 1F : 0F;
        if (side == 0F || !running())
        {
            return;
        }
        final float size = pulse(ticks());
        if (size == 1F)
        {
            return;
        }
        final float x = event.getGuiGraphics().guiWidth() / 2F + side * BAR_FROM_CENTRE;
        final float y = event.getGuiGraphics().guiHeight() - BAR_ABOVE_BOTTOM;
        final PoseStack pose = event.getGuiGraphics().pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(size, size, 1);
        pose.translate(-x, -y, 0);
        swollen = event.getName();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void afterBar(final RenderGuiLayerEvent.Post event)
    {
        if (event.getName().equals(swollen))
        {
            event.getGuiGraphics().pose().popPose();
            swollen = null;
        }
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !running())
        {
            return;
        }
        final int width = graphics.guiWidth();
        final int height = graphics.guiHeight();
        if (start == null)
        {
            start = fromCamera(mc, source, (double) width / height);
        }
        final float ticks = ticks();
        final float startX = start[0] * width;
        final float startY = start[1] * height;
        final float size = Math.max(0.7F, HitMarkerHud.scale(mc));
        for (int orb = 0; orb < ORBS; orb++)
        {
            if (ticks < delay(orb))
            {
                continue;
            }
            final float progress = progress(orb, ticks);
            if (progress >= 1F)
            {
                // A short flare where it lands
                final float since = (ticks - delay(orb) - FLIGHT) / 4F;
                if (since < 1F)
                {
                    final float[] end = end(orb, width, height);
                    orb(graphics, end[0], end[1], size * (1F + since), 0.8F * (1F - since));
                }
                continue;
            }
            // The tail first, the head over it
            for (int tail = 4; tail >= 0; tail--)
            {
                final float[] at = at(orb, Math.max(0F, progress - 0.045F * tail), startX, startY, width, height);
                orb(graphics, at[0], at[1], size * (1F - 0.15F * tail), 1F - 0.2F * tail);
            }
        }
    }

    private static float[] fromCamera(final Minecraft mc, final Vec3 point, final double aspect)
    {
        final Camera camera = mc.gameRenderer.getMainCamera();
        final Vec3 to = point.subtract(camera.getPosition());
        return project(to.dot(new Vec3(camera.getLookVector())), -to.dot(new Vec3(camera.getLeftVector())), to.dot(new Vec3(camera.getUpVector())),
          Math.tan(Math.toRadians(mc.options.fov().get()) / 2), aspect);
    }

    /** A soft halo, a coloured body and a nearly white heart, so that it reads on snow as on the dark. */
    private static void orb(final GuiGraphics graphics, final float x, final float y, final float size, final float strength)
    {
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(size * 0.5F, size * 0.5F, 1);
        disc(graphics, 11, alpha(strength * 0.25F) | color);
        disc(graphics, 7, alpha(strength * 0.85F) | color);
        disc(graphics, 3, alpha(strength) | pale(color));
        pose.popPose();
    }

    private static void disc(final GuiGraphics graphics, final int radius, final int argb)
    {
        for (int row = -radius; row < radius; row++)
        {
            final int half = (int) Math.round(Math.sqrt(radius * radius - (row + 0.5) * (row + 0.5)));
            graphics.fill(-half, row, half, row + 1, argb);
        }
    }

    private static int alpha(final float share)
    {
        return Math.clamp((int) (255 * share), 0, 255) << 24;
    }

    /** The colour, three quarters of the way to white. */
    private static int pale(final int rgb)
    {
        return ((rgb >> 16 & 0xFF) / 4 + 191) << 16 | ((rgb >> 8 & 0xFF) / 4 + 191) << 8 | ((rgb & 0xFF) / 4 + 191);
    }
}
