package fr.kodistan.interregne.client.tutorial;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The big gold arrow above the building the current step points at (the town hall, the Dépôt, the Mine, a site), drawn
 * by code with quads: neither a block nor an entity, so no model. Point down, 3 blocks tall, 4 blocks above the roof,
 * turning slowly and bobbing. Same size up to 16 blocks away, then it grows with the distance (up to ×15, 240 blocks), so
 * it keeps the same size on screen, about an eighth of its height: a 1.5 block arrow was a few pixels at 56 blocks. A
 * grown arrow also floats higher, so the roof's front edge, seen from the ground far away, does not hide its point.
 * <p>
 * Close to the hut block, or under a roof near it ({@link ArrowAim}), it shrinks to 0.4 and turns just over the hut block:
 * inside the building it shows the block to click, not the ceiling.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class WorldArrows
{
    private static final float HEIGHT      = 3f;
    private static final float ABOVE_ROOF  = 4f;
    private static final int   NO_ROOF     = 8;
    private static final int   ROOF_REACH  = 8;
    /** How much higher the arrow floats per step of growth, in blocks. */
    private static final float LIFT        = 2f;
    private static final double SAME_SIZE  = 16;
    private static final float MAX_SCALE   = 15f;
    /** Within this distance, a tip above the screen's top comes down in front of the façade. */
    private static final double FACADE_REACH = 28;
    private static final float SHAFT       = 0.32f;
    private static final float HEAD        = 0.9f;
    private static final float HEAD_H      = 1.4f;

    private static final float[] LIGHT = {1.00f, 0.84f, 0.30f, 0.95f};
    private static final float[] MID   = {0.92f, 0.70f, 0.18f, 0.95f};
    private static final float[] DARK  = {0.70f, 0.50f, 0.08f, 0.95f};

    private WorldArrows()
    {
    }

    /**
     * Where the arrow's tip floats for this hut block, close or far as the camera stands now ({@link #near}). The HUD's
     * edge arrow aims at the same point.
     */
    public static Vec3 arrowPoint(final BlockPos target)
    {
        return arrowPoint(target, near(target));
    }

    /**
     * Where the arrow's tip floats for this hut block, at its normal size.
     * <ul>
     * <li>close: just over the hut block itself ({@link ArrowAim#NEAR_TIP}), so inside the building it points at the block
     * the player must click, not at the ceiling (Duncan's point 6);</li>
     * <li>far: 4 blocks over the highest roof around it (sampled on the loaded height map), or 8 blocks over the hut block
     * when its chunk is not loaded.</li>
     * </ul>
     */
    public static Vec3 arrowPoint(final BlockPos target, final boolean near)
    {
        if (near)
        {
            return new Vec3(target.getX() + 0.5, target.getY() + ArrowAim.NEAR_TIP, target.getZ() + 0.5);
        }
        final ClientLevel level = Minecraft.getInstance().level;
        int top = target.getY() + NO_ROOF;
        if (level != null && level.hasChunkAt(target))
        {
            int highest = target.getY() + 1;
            for (int dx = -ROOF_REACH; dx <= ROOF_REACH; dx += 2)
            {
                for (int dz = -ROOF_REACH; dz <= ROOF_REACH; dz += 2)
                {
                    final BlockPos at = target.offset(dx, 0, dz);
                    if (level.hasChunkAt(at))
                    {
                        highest = Math.max(highest, level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()));
                    }
                }
            }
            top = highest;
        }
        return new Vec3(target.getX() + 0.5, top + ABOVE_ROOF, target.getZ() + 0.5);
    }

    /**
     * Where the arrow shows now: {@link #arrowPoint(BlockPos, boolean)}, except close to a tall building, where the tip
     * over its roof is above the top of the screen: there it comes down in front of the façade facing the player, at eye
     * height (tour 1, T10: announced, but nowhere on screen).
     */
    public static Vec3 pointe(final BlockPos target)
    {
        final boolean near = near(target);
        final Vec3 tip = arrowPoint(target, near);
        final Minecraft minecraft = Minecraft.getInstance();
        if (near || minecraft.level == null)
        {
            return tip;
        }
        final Vec3 eye = minecraft.gameRenderer.getMainCamera().getPosition();
        final double horizontal = Math.hypot(tip.x - eye.x, tip.z - eye.z);
        final double elevation = Math.toDegrees(Math.atan2(tip.y - eye.y, Math.max(0.1, horizontal)));
        if (horizontal > FACADE_REACH || elevation < minecraft.options.fov().get() / 2.0 * 0.7)
        {
            return tip;
        }
        // The building's box, else a few blocks around its hut block
        double x0 = target.getX() - 3;
        double z0 = target.getZ() - 3;
        double x1 = target.getX() + 4;
        double z1 = target.getZ() + 4;
        if (minecraft.level.getBlockEntity(target) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding hut
            && hut.getSchematicCorners() != null && hut.getSchematicCorners().getA() != null && hut.getSchematicCorners().getB() != null)
        {
            final BlockPos a = hut.getInWorldCorners().getA();
            final BlockPos b = hut.getInWorldCorners().getB();
            x0 = Math.min(a.getX(), b.getX());
            z0 = Math.min(a.getZ(), b.getZ());
            x1 = Math.max(a.getX(), b.getX()) + 1;
            z1 = Math.max(a.getZ(), b.getZ()) + 1;
        }
        final double fx = Math.max(x0, Math.min(x1, eye.x));
        final double fz = Math.max(z0, Math.min(z1, eye.z));
        final double dx = eye.x - fx;
        final double dz = eye.z - fz;
        final double d = Math.hypot(dx, dz);
        if (d < 2)
        {
            return tip;
        }
        // 1.5 blocks out from the wall, toward the player; the tip a little under the eye, the shaft above it
        return new Vec3(fx + dx / d * 1.5, eye.y - 0.6, fz + dz / d * 1.5);
    }

    /**
     * Whether the camera is close to this hut block ({@link ArrowAim#near}): in the open within 10 blocks, or under a roof
     * within 16.
     */
    public static boolean near(final BlockPos target)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null)
        {
            return false;
        }
        final Vec3 eye = minecraft.gameRenderer.getMainCamera().getPosition();
        final boolean underRoof = !level.canSeeSky(BlockPos.containing(eye));
        return ArrowAim.near(target.getX() + 0.5 - eye.x, target.getY() + 0.5 - eye.y, target.getZ() + 0.5 - eye.z, underRoof);
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !ClientTutorial.actif())
        {
            return;
        }
        final BlockPos target = ClientTutorial.cibleMonde();
        if (target == null)
        {
            return;
        }
        final boolean near = near(target);
        final Vec3 tip = pointe(target);
        final Vec3 camera = event.getCamera().getPosition();
        final double distance = camera.distanceTo(tip);
        final boolean facade = !near && !tip.equals(arrowPoint(target, false));
        final float scale = near ? ArrowAim.NEAR_SCALE : facade || distance <= SAME_SIZE ? 1f : (float) Math.min(MAX_SCALE, distance / SAME_SIZE);
        final float time = (net.minecraft.Util.getMillis() % 100_000L) / 1000f;
        final float bob = 0.25f * scale * (float) Math.sin(time * 3f);

        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(tip.x - camera.x, tip.y - camera.y + LIFT * Math.max(0, scale - 1) + bob, tip.z - camera.z);
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.YP.rotationDegrees(time * 45f % 360f));
        final Matrix4f m = pose.last().pose();
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        arrow(out, m);
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    /**
     * The arrow in local units: tip at the origin, pointing down, shaft above the head.
     */
    private static void arrow(final VertexConsumer out, final Matrix4f m)
    {
        // Head: a square pyramid, base at HEAD_H, tip at 0 (each triangle as a quad with its tip doubled)
        final float b = HEAD_H;
        face(out, m, MID, 0, 0, 0, 0, 0, 0, -HEAD, b, -HEAD, HEAD, b, -HEAD);
        face(out, m, LIGHT, 0, 0, 0, 0, 0, 0, HEAD, b, -HEAD, HEAD, b, HEAD);
        face(out, m, MID, 0, 0, 0, 0, 0, 0, HEAD, b, HEAD, -HEAD, b, HEAD);
        face(out, m, DARK, 0, 0, 0, 0, 0, 0, -HEAD, b, HEAD, -HEAD, b, -HEAD);
        face(out, m, DARK, -HEAD, b, -HEAD, HEAD, b, -HEAD, HEAD, b, HEAD, -HEAD, b, HEAD);
        // Shaft: a box from the head's base to the top
        final float s = SHAFT;
        final float y0 = b;
        final float y1 = HEIGHT;
        face(out, m, MID, -s, y0, -s, s, y0, -s, s, y1, -s, -s, y1, -s);
        face(out, m, LIGHT, s, y0, -s, s, y0, s, s, y1, s, s, y1, -s);
        face(out, m, MID, s, y0, s, -s, y0, s, -s, y1, s, s, y1, s);
        face(out, m, DARK, -s, y0, s, -s, y0, -s, -s, y1, -s, -s, y1, s);
        face(out, m, LIGHT, -s, y1, -s, s, y1, -s, s, y1, s, -s, y1, s);
    }

    /**
     * One quad, both windings: the arrow turns, and whichever side faces the camera must show.
     */
    private static void face(final VertexConsumer out, final Matrix4f m, final float[] c,
      final float x1, final float y1, final float z1, final float x2, final float y2, final float z2,
      final float x3, final float y3, final float z3, final float x4, final float y4, final float z4)
    {
        out.addVertex(m, x1, y1, z1).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, x2, y2, z2).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, x3, y3, z3).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, x4, y4, z4).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, x4, y4, z4).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, x3, y3, z3).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, x2, y2, z2).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, x1, y1, z1).setColor(c[0], c[1], c[2], c[3]);
    }
}
