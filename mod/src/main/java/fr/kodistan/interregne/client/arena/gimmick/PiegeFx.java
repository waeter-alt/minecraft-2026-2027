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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The effects of Piège on the client:
 * <ul>
 *   <li>during the Surge the fog flashes a cold electric blue at random, and the screen crackles: a faint cyan veil,
 *   scan lines running down, a few specks of noise, now and then a torn band ({@link #renderStatic}, drawn under every
 *   HUD layer, so never over the crosshair nor the arena's HUD);</li>
 *   <li>every arc slab of the lab (oxidized cut copper under a rod hung from the ceiling, found around the camera) wears a
 *   steady cyan frame for the whole Surge: the danger is readable before any arc;</li>
 *   <li>a slab marked for an arc lights up, pulses and crackles with small sparks until it strikes; the arc itself is a
 *   thick jagged bolt from the slab to the rod, held {@link #ARC_SHOWN} ticks (the server's flash lasts 6, too short to
 *   be seen, let alone captured), and it flashes the fog;</li>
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

    /** An arc on screen: from the slab's top to the rod, from {@code start}, for {@code ticks}. */
    private record Bolt(Vec3 from, Vec3 to, long start, int ticks, int color, long seed)
    {
    }

    private static final List<Bolt> BOLTS = new CopyOnWriteArrayList<>();
    /** How long an arc stays on screen: a crackling discharge 1 s long, its last {@link #ARC_FADE} ticks fading. */
    static final int ARC_SHOWN = 24;
    private static final int ARC_FADE = 8;

    /** The arc slabs found around the camera (their block), and the level they belong to. */
    private static final Set<BlockPos> SLABS = ConcurrentHashMap.newKeySet();
    private static int slabsLevel;
    private static long nextScan;
    private static final int SCAN_RADIUS = 32;
    private static final int FRAME_COLOR = PiegeGimmick.SURGE_COLOR;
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
            SLABS.add(BlockPos.containing(top.x, top.y - 0.5, top.z));
        }
        else if (PiegeGimmick.FX_ARC.equals(payload.kind()))
        {
            final Vec3 at = payload.points().get(0);
            // the Surge's arcs go from the slab up to the rod; the Overload's bolt (one point) comes down from above
            final Vec3 to = payload.points().size() >= 2 ? payload.points().get(1) : at.add(0, 10, 0);
            if (payload.points().size() >= 2)
            {
                SLABS.add(BlockPos.containing(at.x, at.y - 0.5, at.z));
            }
            BOLTS.add(new Bolt(at, to, now, Math.max(payload.ticks(), ARC_SHOWN), payload.color(), RANDOM.nextLong()));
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
        final int level = System.identityHashCode(minecraft.level);
        if (level != slabsLevel)
        {
            slabsLevel = level;
            SLABS.clear();
            BOLTS.clear();
            nextScan = 0;
        }
        final long now = minecraft.level.getGameTime();
        if (surging() && now >= nextScan)
        {
            nextScan = now + 20;
            scanSlabs(minecraft);
        }
    }

    /**
     * The arc slabs around the camera, read from the blocks: oxidized cut copper with a lightning rod pointing down 4 to
     * 13 blocks above it (the build, atelier/scripts/arene_pvp_piege.py, step 10b). Found before any arc strikes them.
     */
    private static void scanSlabs(final Minecraft minecraft)
    {
        final BlockPos centre = minecraft.gameRenderer.getMainCamera().getBlockPosition();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++)
        {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++)
            {
                for (int dy = -14; dy <= 2; dy++)
                {
                    pos.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    if (minecraft.level.getBlockState(pos).is(Blocks.WAXED_OXIDIZED_CUT_COPPER) && rodAbove(minecraft, pos))
                    {
                        SLABS.add(pos.immutable());
                    }
                }
            }
        }
    }

    private static boolean rodAbove(final Minecraft minecraft, final BlockPos slab)
    {
        for (int dy = 4; dy <= 13; dy++)
        {
            final BlockState state = minecraft.level.getBlockState(slab.above(dy));
            if (state.is(Blocks.LIGHTNING_ROD))
            {
                return state.getValue(BlockStateProperties.FACING) == Direction.DOWN;
            }
            if (!state.isAir())
            {
                return false;
            }
        }
        return false;
    }

    /**
     * The shadows of the presses about to fall, the slabs about to be struck and every arc slab during the Surge, as quads
     * on the floor; then the arcs.
     */
    static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            PATCHES.clear();
            BOLTS.clear();
            return;
        }
        final long now = minecraft.level.getGameTime();
        PATCHES.removeIf(patch -> now > patch.start() + patch.ticks() + (patch.shadow() ? SHADOW_AFTER : 0) || now < patch.start() - 200);
        BOLTS.removeIf(bolt -> now > bolt.start() + bolt.ticks() || now < bolt.start() - 200);
        final boolean frames = surging() && !SLABS.isEmpty();
        if (PATCHES.isEmpty() && BOLTS.isEmpty() && !frames)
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
        if (frames)
        {
            slabFrames(fill, matrix, now, partial);
        }
        buffers.endBatch(RenderType.debugQuads());
        final VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (final Patch patch : PATCHES)
        {
            if (!patch.shadow())
            {
                sparks(glow, matrix, camera, patch, now);
            }
        }
        for (final Bolt bolt : BOLTS)
        {
            bolt(glow, matrix, camera, bolt, now, partial);
        }
        buffers.endBatch(RenderType.lightning());
        pose.popPose();
    }

    /** Each arc slab: a steady bright cyan frame round its top and a faint fill, hatched like a warning plate. */
    private static void slabFrames(final VertexConsumer fill, final Matrix4f matrix, final long now, final float partial)
    {
        final float r = ((FRAME_COLOR >> 16) & 0xFF) / 255F;
        final float g = ((FRAME_COLOR >> 8) & 0xFF) / 255F;
        final float b = (FRAME_COLOR & 0xFF) / 255F;
        final float shimmer = 0.85F + 0.15F * (float) Math.sin((now + partial) * 0.5);
        final float border = 0.12F;
        for (final BlockPos slab : SLABS)
        {
            final float x0 = slab.getX();
            final float z0 = slab.getZ();
            final float x1 = x0 + 1;
            final float z1 = z0 + 1;
            final float y = slab.getY() + 1.015F;
            flat(fill, matrix, x0, z0, x1, z1, y, r, g, b, 0.18F);
            flat(fill, matrix, x0, z0, x1, z0 + border, y + 0.001F, r, g, b, 0.9F * shimmer);
            flat(fill, matrix, x0, z1 - border, x1, z1, y + 0.001F, r, g, b, 0.9F * shimmer);
            flat(fill, matrix, x0, z0 + border, x0 + border, z1 - border, y + 0.001F, r, g, b, 0.9F * shimmer);
            flat(fill, matrix, x1 - border, z0 + border, x1, z1 - border, y + 0.001F, r, g, b, 0.9F * shimmer);
            // two hatches across the plate
            for (int k = 0; k < 2; k++)
            {
                final float c = 0.33F + 0.34F * k;
                flat(fill, matrix, x0 + border, z0 + c - 0.04F, x1 - border, z0 + c + 0.04F, y + 0.001F, r, g, b, 0.55F * shimmer);
            }
        }
    }

    private static void flat(final VertexConsumer out, final Matrix4f matrix, final float x0, final float z0, final float x1, final float z1,
      final float y, final float r, final float g, final float b, final float a)
    {
        out.addVertex(matrix, x0, y, z0).setColor(r, g, b, a);
        out.addVertex(matrix, x0, y, z1).setColor(r, g, b, a);
        out.addVertex(matrix, x1, y, z1).setColor(r, g, b, a);
        out.addVertex(matrix, x1, y, z0).setColor(r, g, b, a);
        out.addVertex(matrix, x0, y, z0).setColor(r, g, b, a);
        out.addVertex(matrix, x1, y, z0).setColor(r, g, b, a);
        out.addVertex(matrix, x1, y, z1).setColor(r, g, b, a);
        out.addVertex(matrix, x0, y, z1).setColor(r, g, b, a);
    }

    /** A slab about to be struck crackles: short sparks jump up from it, new ones every 2 ticks. */
    private static void sparks(final VertexConsumer out, final Matrix4f matrix, final Vec3 camera, final Patch patch, final long now)
    {
        final double cx = (patch.x0() + patch.x1()) / 2;
        final double cz = (patch.z0() + patch.z1()) / 2;
        final Random random = new Random(Double.doubleToLongBits(cx * 31 + cz) ^ (now / 2));
        for (int i = 0; i < 3; i++)
        {
            final Vec3 from = new Vec3(cx + (random.nextDouble() - 0.5) * 0.8, patch.y() + 0.02, cz + (random.nextDouble() - 0.5) * 0.8);
            final Vec3 to = from.add((random.nextDouble() - 0.5) * 0.5, 0.4 + random.nextDouble() * 0.7, (random.nextDouble() - 0.5) * 0.5);
            jagged(out, matrix, camera, from, to, random, 4, 0.12, patch.color(), 0.08F, 0.7F, 0.025F);
        }
    }

    /**
     * An arc: a jagged bolt from the slab to the rod, redrawn every 2 ticks (it crackles), a wide glow round a white core,
     * two short branches and a bright disc where it hits the slab; it fades over its last {@link #ARC_FADE} ticks.
     */
    private static void bolt(final VertexConsumer out, final Matrix4f matrix, final Vec3 camera, final Bolt bolt, final long now, final float partial)
    {
        final float life = now - bolt.start() + partial;
        final float fade = Math.min(1F, Math.max(0F, (bolt.ticks() - life) / ARC_FADE));
        if (fade <= 0)
        {
            return;
        }
        final Random random = new Random(bolt.seed() ^ (now / 2));
        final float alpha = fade * (0.75F + 0.25F * random.nextFloat());
        final double length = bolt.to().distanceTo(bolt.from());
        final int segments = Math.max(4, (int) (length / 0.45));
        final List<Vec3> path = jagged(out, matrix, camera, bolt.from(), bolt.to(), random, segments, 0.32, bolt.color(), 0.32F, 0.4F * alpha,
          0.09F * alpha + 0.03F);
        for (int k = 0; k < 2 && path.size() > 3; k++)
        {
            final Vec3 start = path.get(1 + random.nextInt(path.size() - 2));
            final Vec3 end = start.add((random.nextDouble() - 0.5) * 2.4, -0.4 - random.nextDouble() * 1.0, (random.nextDouble() - 0.5) * 2.4);
            jagged(out, matrix, camera, start, end, random, 3, 0.2, bolt.color(), 0.12F, 0.3F * alpha, 0.04F);
        }
        // the hit: a bright disc on the slab
        final int c = bolt.color();
        final float r = ((c >> 16) & 0xFF) / 255F;
        final float g = ((c >> 8) & 0xFF) / 255F;
        final float b = (c & 0xFF) / 255F;
        final float s = 0.9F;
        final float y = (float) bolt.from().y + 0.03F;
        flat(out, matrix, (float) bolt.from().x - s, (float) bolt.from().z - s, (float) bolt.from().x + s, (float) bolt.from().z + s, y, r, g, b,
          0.45F * alpha);
    }

    /**
     * A jagged line from {@code from} to {@code to} in {@code segments}, each point moved sideways by up to {@code wander}
     * (the ends stay put), drawn as ribbons facing the camera: a coloured glow {@code glowWidth} wide, then a white core
     * {@code coreWidth} wide. Returns the points.
     */
    private static List<Vec3> jagged(final VertexConsumer out, final Matrix4f matrix, final Vec3 camera, final Vec3 from, final Vec3 to,
      final Random random, final int segments, final double wander, final int color, final float glowWidth, final float glowAlpha,
      final float coreWidth)
    {
        final List<Vec3> path = new ArrayList<>(segments + 1);
        for (int i = 0; i <= segments; i++)
        {
            final Vec3 on = from.lerp(to, i / (double) segments);
            path.add(i == 0 || i == segments ? on
              : on.add((random.nextDouble() - 0.5) * 2 * wander, (random.nextDouble() - 0.5) * wander * 0.5, (random.nextDouble() - 0.5) * 2 * wander));
        }
        final float r = ((color >> 16) & 0xFF) / 255F;
        final float g = ((color >> 8) & 0xFF) / 255F;
        final float b = (color & 0xFF) / 255F;
        for (int i = 0; i < segments; i++)
        {
            ribbon(out, matrix, camera, path.get(i), path.get(i + 1), glowWidth, r, g, b, glowAlpha);
            ribbon(out, matrix, camera, path.get(i), path.get(i + 1), coreWidth, 1F, 1F, 1F, Math.min(1F, glowAlpha * 2.2F));
        }
        return path;
    }

    /** A segment as a flat ribbon turned towards the camera, both faces. */
    private static void ribbon(final VertexConsumer out, final Matrix4f matrix, final Vec3 camera, final Vec3 a, final Vec3 b, final float width,
      final float r, final float g, final float bl, final float alpha)
    {
        final Vec3 along = b.subtract(a);
        final Vec3 toCamera = camera.subtract(a.add(b).scale(0.5));
        Vec3 side = along.cross(toCamera);
        if (side.lengthSqr() < 1.0E-6)
        {
            side = new Vec3(1, 0, 0);
        }
        side = side.normalize().scale(width / 2);
        final float ax0 = (float) (a.x + side.x), ay0 = (float) (a.y + side.y), az0 = (float) (a.z + side.z);
        final float ax1 = (float) (a.x - side.x), ay1 = (float) (a.y - side.y), az1 = (float) (a.z - side.z);
        final float bx0 = (float) (b.x + side.x), by0 = (float) (b.y + side.y), bz0 = (float) (b.z + side.z);
        final float bx1 = (float) (b.x - side.x), by1 = (float) (b.y - side.y), bz1 = (float) (b.z - side.z);
        out.addVertex(matrix, ax0, ay0, az0).setColor(r, g, bl, alpha);
        out.addVertex(matrix, ax1, ay1, az1).setColor(r, g, bl, alpha);
        out.addVertex(matrix, bx1, by1, bz1).setColor(r, g, bl, alpha);
        out.addVertex(matrix, bx0, by0, bz0).setColor(r, g, bl, alpha);
        out.addVertex(matrix, ax0, ay0, az0).setColor(r, g, bl, alpha);
        out.addVertex(matrix, bx0, by0, bz0).setColor(r, g, bl, alpha);
        out.addVertex(matrix, bx1, by1, bz1).setColor(r, g, bl, alpha);
        out.addVertex(matrix, ax1, ay1, az1).setColor(r, g, bl, alpha);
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
