package fr.kodistan.interregne.client.arena.gimmick;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.arena.gimmick.PiegeGimmick;
import fr.kodistan.interregne.arena.gimmick.PiegePresses;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The effects of Piège on the client: during the Surge the fog flashes a cold electric blue at random, like a lab whose
 * power surges; while one holds the scientist's key, a golden tint and a few sparks of wax around oneself; under a press
 * about to fall, its shadow on the floor, darker and wider until the blow ({@link PiegePresses#FX_SHADOW}).
 */
final class PiegeFx
{
    private static final Random RANDOM = new Random();
    /** Ticks left of the current flash of the Surge, and of the key. */
    private static int flash;
    private static int keyTicks;

    /** A shadow under a head: the floor's rectangle at {@code y}, from {@code start} to the blow {@code ticks} later. */
    private record Shadow(double x0, double z0, double x1, double z1, double y, long start, int ticks)
    {
    }

    private static final List<Shadow> SHADOWS = new CopyOnWriteArrayList<>();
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
        if (PiegeGimmick.FX_KEY.equals(payload.kind()))
        {
            keyTicks = payload.ticks();
        }
        else if (PiegePresses.FX_SHADOW.equals(payload.kind()) && payload.points().size() >= 2)
        {
            final Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null)
            {
                return;
            }
            final Vec3 a = payload.points().get(0);
            final Vec3 b = payload.points().get(1);
            final Shadow shadow = new Shadow(Math.min(a.x, b.x), Math.min(a.z, b.z), Math.max(a.x, b.x), Math.max(a.z, b.z), a.y,
              minecraft.level.getGameTime(), Math.max(1, payload.ticks()));
            SHADOWS.removeIf(old -> old.x0() == shadow.x0() && old.z0() == shadow.z0() && old.y() == shadow.y());
            SHADOWS.add(shadow);
        }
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
        if (keyTicks > 0)
        {
            keyTicks--;
            final Player self = minecraft.player;
            if (self != null && keyTicks % 4 == 0)
            {
                minecraft.level.addParticle(ParticleTypes.WAX_ON, self.getX() + RANDOM.nextGaussian() * 0.4, self.getY() + 0.4 + RANDOM.nextDouble() * 1.4,
                  self.getZ() + RANDOM.nextGaussian() * 0.4, 0, 0.02, 0);
            }
        }
    }

    /** The shadows of the presses about to fall: dark, from 60 % of the head's size and faint to its full size. */
    static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || SHADOWS.isEmpty())
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            SHADOWS.clear();
            return;
        }
        final long now = minecraft.level.getGameTime();
        SHADOWS.removeIf(shadow -> now > shadow.start() + shadow.ticks() + SHADOW_AFTER || now < shadow.start() - 200);
        if (SHADOWS.isEmpty())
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
        final int c = PiegePresses.SHADOW_COLOR;
        final float r = ((c >> 16) & 0xFF) / 255F;
        final float g = ((c >> 8) & 0xFF) / 255F;
        final float b = (c & 0xFF) / 255F;
        for (final Shadow shadow : SHADOWS)
        {
            final float t = Math.min(1F, Math.max(0F, (now - shadow.start() + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / shadow.ticks()));
            final double inset = (1 - t) * 0.2;
            final double w = shadow.x1() - shadow.x0();
            final double d = shadow.z1() - shadow.z0();
            final float x0 = (float) (shadow.x0() + w * inset);
            final float x1 = (float) (shadow.x1() - w * inset);
            final float z0 = (float) (shadow.z0() + d * inset);
            final float z1 = (float) (shadow.z1() - d * inset);
            final float y = (float) shadow.y() + 0.02F;
            final float a = 0.25F + 0.5F * t;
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
        else if (keyTicks > 0)
        {
            final float k = 0.25F;
            event.setRed(event.getRed() * (1 - k) + k * 1.0F);
            event.setGreen(event.getGreen() * (1 - k) + k * 0.79F);
            event.setBlue(event.getBlue() * (1 - k) + k * 0.24F);
        }
    }
}
