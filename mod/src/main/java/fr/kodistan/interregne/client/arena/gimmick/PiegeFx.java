package fr.kodistan.interregne.client.arena.gimmick;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.arena.gimmick.PiegeGimmick;
import fr.kodistan.interregne.arena.gimmick.PiegePresses;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The effects of Piège on the client:
 * <ul>
 *   <li>during the Surge the fog flashes a cold electric blue at random, and the screen crackles: a faint cyan veil,
 *   scan lines running down, a few specks of noise, now and then a torn band ({@link #renderStatic}, drawn under every
 *   HUD layer, so never over the crosshair nor the arena's HUD);</li>
 *   <li>a slab marked for an arc lights up and pulses until it strikes; the arc itself flashes the fog;</li>
 *   <li>under a press about to fall, its shadow on the floor, darker and wider until the blow ({@link PiegePresses#FX_SHADOW}).</li>
 * </ul>
 */
final class PiegeFx
{
    private static final Random RANDOM = new Random();
    /** Ticks left of the current flash of the fog. */
    private static int flash;
    /** The static's torn band: the time it shows until, and the next time one comes. */
    private static long tearUntil;
    private static long nextTear;
    private static int tearY;
    private static int tearHeight;
    /** The veil's tint: cyan at 12 %. */
    private static final int VEIL = 0x1F7FE8FF;

    /** A rectangle on the floor at {@code y}, from {@code start}, for {@code ticks}: a press's shadow or an arc's slab. */
    private record Patch(double x0, double z0, double x1, double z1, double y, long start, int ticks, int color, boolean shadow)
    {
    }

    private static final List<Patch> PATCHES = new CopyOnWriteArrayList<>();
    /** How long a shadow stays once the head is down (it is under the head then, hidden by it). */
    private static final int SHADOW_AFTER = 6;

    private PiegeFx()
    {
    }

    private static boolean surging()
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        return state != null && "piege".equals(state.arena()) && PiegeGimmick.SURGE.equals(state.event())
          && state.phase() == ArenaGimmickPayload.ACTIVE;
    }

    static void onFx(final ArenaFxPayload payload)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || payload.points().isEmpty())
        {
            return;
        }
        final long now = minecraft.level.getGameTime();
        if (PiegePresses.FX_SHADOW.equals(payload.kind()) && payload.points().size() >= 2)
        {
            final Vec3 a = payload.points().get(0);
            final Vec3 b = payload.points().get(1);
            add(new Patch(Math.min(a.x, b.x), Math.min(a.z, b.z), Math.max(a.x, b.x), Math.max(a.z, b.z), a.y, now, Math.max(1, payload.ticks()),
              PiegePresses.SHADOW_COLOR, true));
        }
        else if (PiegeGimmick.FX_ARC_WARN.equals(payload.kind()))
        {
            final Vec3 top = payload.points().get(0);
            add(new Patch(top.x - 0.5, top.z - 0.5, top.x + 0.5, top.z + 0.5, top.y, now, Math.max(1, payload.ticks()), payload.color(), false));
        }
        else if (PiegeGimmick.FX_ARC.equals(payload.kind()))
        {
            final Vec3 at = payload.points().get(0);
            if (minecraft.player != null && minecraft.player.position().distanceToSqr(at) < 24 * 24)
            {
                flash = Math.max(flash, 3);
            }
        }
    }

    private static void add(final Patch patch)
    {
        PATCHES.removeIf(old -> old.x0() == patch.x0() && old.z0() == patch.z0() && old.y() == patch.y());
        PATCHES.add(patch);
    }

    static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused() || minecraft.level == null)
        {
            return;
        }
        if (flash > 0)
        {
            flash--;
        }
        else if (surging() && RANDOM.nextInt(12) == 0)
        {
            flash = 2 + RANDOM.nextInt(3);
        }
    }

    /** The shadows of the presses about to fall, and the slabs about to be struck, as quads on the floor. */
    static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || PATCHES.isEmpty())
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            PATCHES.clear();
            return;
        }
        final long now = minecraft.level.getGameTime();
        PATCHES.removeIf(patch -> now > patch.start() + patch.ticks() + (patch.shadow() ? SHADOW_AFTER : 0) || now < patch.start() - 200);
        if (PATCHES.isEmpty())
        {
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final Matrix4f matrix = pose.last().pose();
        final VertexConsumer fill = buffers.getBuffer(RenderType.debugQuads());
        final float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (final Patch patch : PATCHES)
        {
            final int c = patch.color();
            final float r = ((c >> 16) & 0xFF) / 255F;
            final float g = ((c >> 8) & 0xFF) / 255F;
            final float b = (c & 0xFF) / 255F;
            final float t = Math.min(1F, Math.max(0F, (now - patch.start() + partial) / patch.ticks()));
            final double inset;
            final float a;
            if (patch.shadow())
            {
                inset = (1 - t) * 0.2;
                a = 0.25F + 0.5F * t;
            }
            else
            {
                // the slab pulses faster and brighter towards the strike
                inset = 0.04;
                a = 0.3F + 0.4F * t * (0.5F + 0.5F * (float) Math.sin((now + partial) * (0.6 + 1.2 * t)));
            }
            final double w = patch.x1() - patch.x0();
            final double d = patch.z1() - patch.z0();
            final float x0 = (float) (patch.x0() + w * inset);
            final float x1 = (float) (patch.x1() - w * inset);
            final float z0 = (float) (patch.z0() + d * inset);
            final float z1 = (float) (patch.z1() - d * inset);
            final float y = (float) patch.y() + 0.02F;
            // both windings: seen from above whatever the culling
            fill.addVertex(matrix, x0, y, z0).setColor(r, g, b, a);
            fill.addVertex(matrix, x0, y, z1).setColor(r, g, b, a);
            fill.addVertex(matrix, x1, y, z1).setColor(r, g, b, a);
            fill.addVertex(matrix, x1, y, z0).setColor(r, g, b, a);
            fill.addVertex(matrix, x0, y, z0).setColor(r, g, b, a);
            fill.addVertex(matrix, x1, y, z0).setColor(r, g, b, a);
            fill.addVertex(matrix, x1, y, z1).setColor(r, g, b, a);
            fill.addVertex(matrix, x0, y, z1).setColor(r, g, b, a);
        }
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    static void onFogColor(final ViewportEvent.ComputeFogColor event)
    {
        if (flash > 0 && surging())
        {
            final int c = PiegeGimmick.SURGE_COLOR;
            event.setRed(((c >> 16) & 0xFF) / 255F);
            event.setGreen(((c >> 8) & 0xFF) / 255F);
            event.setBlue((c & 0xFF) / 255F);
        }
    }

    /**
     * The Surge's crackling screen: a constant faint cyan veil (no flashing), thin dark scan lines running down, a bright
     * band sweeping down every 1.2 s, a few specks of noise, and every 0.5 to 1.5 s a torn band shifted by one pixel.
     */
    static void renderStatic(final GuiGraphics graphics, final DeltaTracker delta)
    {
        if (!surging())
        {
            return;
        }
        final int width = graphics.guiWidth();
        final int height = graphics.guiHeight();
        final long now = System.currentTimeMillis();
        graphics.fill(0, 0, width, height, VEIL);
        final int scroll = (int) ((now / 40) % 3);
        for (int y = scroll; y < height; y += 3)
        {
            graphics.fill(0, y, width, y + 1, 0x14000000);
        }
        final int sweep = (int) ((now % 1200) * (height + 12) / 1200) - 6;
        graphics.fill(0, sweep, width, sweep + 4, 0x167FE8FF);
        graphics.fill(0, sweep + 1, width, sweep + 2, 0x18FFFFFF);
        final Random noise = new Random(now / 50);
        for (int i = 0; i < 40; i++)
        {
            final int x = noise.nextInt(Math.max(1, width));
            final int y = noise.nextInt(Math.max(1, height));
            graphics.fill(x, y, x + 1, y + 1, noise.nextBoolean() ? 0x50FFFFFF : 0x507FE8FF);
        }
        if (now >= nextTear)
        {
            tearUntil = now + 90;
            nextTear = now + 500 + RANDOM.nextInt(1000);
            tearHeight = 6 + RANDOM.nextInt(14);
            tearY = RANDOM.nextInt(Math.max(1, height - tearHeight));
        }
        if (now < tearUntil)
        {
            graphics.fill(1, tearY, width, tearY + tearHeight, 0x247FE8FF);
            graphics.fill(0, tearY, width, tearY + 1, 0x30FFFFFF);
            graphics.fill(0, tearY + tearHeight - 1, width, tearY + tearHeight, 0x30000000);
        }
    }
}
