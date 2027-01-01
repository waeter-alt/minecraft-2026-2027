package fr.kodistan.interregne.client.camera;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A free camera hovering above the ground, for screens that act on the world from above (the build mode, the wall planner). The focus point
 * slides over the terrain, the camera stands back from it along the view. Applied by CameraMixin. The ground height is the
 * highest of a small area around the focus and eases slowly, so a ravine or a tree does not make the view jump; the camera
 * never goes lower than a few blocks over it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class AerialCamera
{
    public static final float MIN_PITCH = 35;
    public static final float MAX_PITCH = 88;
    public static final double MIN_DISTANCE = 10;
    public static final double MAX_DISTANCE = 110;
    /** The camera never gets lower than this over the highest ground near the focus. */
    private static final double MIN_CLEARANCE = 5;
    /** The ground is sampled on a square this many blocks either side of the focus. */
    private static final int SAMPLE = 2;
    /** Radius of the ring that tells a pit from low ground. */
    private static final int RIM = 14;
    /** How many blocks of foliage a mouse ray goes through before giving up. */
    private static final int FOLIAGE_PASSES = 24;

    private static boolean active;
    private static double anchorX;
    private static double anchorZ;
    private static double range;
    private static double focusX;
    private static double focusY;
    private static double focusZ;
    private static float yaw;
    private static float pitch = 58;
    private static double distance = 40;
    /** The farthest the view may stand back; a screen may raise it for itself ({@link #cadrer}), until the camera stops. */
    private static double maxDistance = MAX_DISTANCE;

    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f VIEW = new Matrix4f();
    private static boolean matrices;
    /** Where the focus may go, on top of the range ({@link #retenir}); null for anywhere. */
    @Nullable
    private static Terres terres;
    /** What is left of a slide the game asked for ({@link #glisser}). */
    private static double glisseX;
    private static double glisseZ;
    @Nullable
    private static BoundingBox chantier;
    private static int solChantier;

    private AerialCamera()
    {
    }

    /**
     * Starts above {@code at}, facing {@code startYaw}, free to roam within {@code roamRange} blocks of that point.
     */
    public static void start(final BlockPos at, final float startYaw, final double roamRange)
    {
        start(at, startYaw, at, roamRange);
    }

    /**
     * Same, free to roam within {@code roamRange} blocks of {@code roamCentre} rather than of where it starts (the wall planner
     * roams around the town hall).
     */
    public static void start(final BlockPos at, final float startYaw, final BlockPos roamCentre, final double roamRange)
    {
        active = true;
        anchorX = roamCentre.getX() + 0.5;
        anchorZ = roamCentre.getZ() + 0.5;
        range = roamRange;
        focusX = at.getX() + 0.5;
        focusY = at.getY();
        focusZ = at.getZ() + 0.5;
        yaw = startYaw;
        matrices = false;
        glisseX = 0;
        glisseZ = 0;
        terres = null;
    }

    /** The columns the focus may stand over. */
    @FunctionalInterface
    public interface Terres
    {
        boolean permet(double x, double z);
    }

    /** Until the camera stops or starts again, keeps the focus over these lands; one that is already out of them moves freely. */
    public static void retenir(final Terres ou)
    {
        terres = ou;
    }

    public static void stop()
    {
        active = false;
        terres = null;
        matrices = false;
        maxDistance = MAX_DISTANCE;
        distance = Math.min(distance, MAX_DISTANCE);
    }

    /**
     * Sets the whole view at once (the wall planner opens straight, north up, the whole town in the picture);
     * {@code farthest} is how far the wheel may then stand back, never less than {@link #MAX_DISTANCE}.
     */
    public static void cadrer(final float newYaw, final float newPitch, final double newDistance, final double farthest)
    {
        maxDistance = Math.max(MAX_DISTANCE, farthest);
        yaw = newYaw;
        pitch = Mth.clamp(newPitch, MIN_PITCH, MAX_PITCH);
        distance = Mth.clamp(newDistance, MIN_DISTANCE, maxDistance);
    }

    public static boolean active()
    {
        return active;
    }

    /** The chunk the view is over. */
    public static net.minecraft.world.level.ChunkPos foyer()
    {
        return new net.minecraft.world.level.ChunkPos((int) Math.floor(focusX) >> 4, (int) Math.floor(focusZ) >> 4);
    }

    public static float yaw()
    {
        return yaw;
    }

    public static float pitch()
    {
        return pitch;
    }

    public static double distance()
    {
        return distance;
    }

    /**
     * Where the camera stands: back from the focus point along the view, never closer to the ground than the clearance.
     */
    public static Vec3 position()
    {
        final double p = Math.toRadians(pitch);
        final double y = Math.toRadians(yaw);
        final double horizontal = Math.cos(p) * distance;
        return new Vec3(focusX + Math.sin(y) * horizontal, focusY + Math.max(Math.sin(p) * distance, MIN_CLEARANCE), focusZ - Math.cos(y) * horizontal);
    }

    public static void rotate(final double dYaw, final double dPitch)
    {
        yaw = (float) (yaw + dYaw);
        pitch = (float) Mth.clamp(pitch + dPitch, MIN_PITCH, MAX_PITCH);
    }

    /** Stands back at least this far from the focus (the tutorial's first look at the whole town). */
    public static void standBackAtLeast(final double atLeast)
    {
        distance = Mth.clamp(Math.max(distance, atLeast), MIN_DISTANCE, maxDistance);
    }

    public static void zoom(final double factor)
    {
        distance = Mth.clamp(distance * factor, MIN_DISTANCE, maxDistance);
    }

    /** For the next {@link #move} only: on this lot the ground is at {@code sol}, whatever is being built on it. */
    public static void chantier(@Nullable final BoundingBox lot, final int sol)
    {
        chantier = lot;
        solChantier = sol;
    }

    /** Slides the focus by this much over about half a second; the player's own keys put an end to it. */
    public static void glisser(final double dx, final double dz)
    {
        glisseX = dx;
        glisseZ = dz;
    }

    /**
     * Slides the focus over the ground: forward along the view, right across it, kept within range of the start point.
     */
    public static void move(final double forward, final double right, final double seconds)
    {
        if (forward != 0 || right != 0)
        {
            glisser(0, 0);
        }
        final double avantX = focusX;
        final double avantZ = focusZ;
        final double part = Math.min(1, seconds * 6);
        focusX += glisseX * part;
        focusZ += glisseZ * part;
        glisser(glisseX * (1 - part), glisseZ * (1 - part));
        final double y = Math.toRadians(yaw);
        focusX += -Math.sin(y) * forward - Math.cos(y) * right;
        focusZ += Math.cos(y) * forward - Math.sin(y) * right;
        final double dx = focusX - anchorX;
        final double dz = focusZ - anchorZ;
        final double far = Math.sqrt(dx * dx + dz * dz);
        if (far > range)
        {
            focusX = anchorX + dx * range / far;
            focusZ = anchorZ + dz * range / far;
        }
        if (terres != null && !terres.permet(focusX, focusZ) && terres.permet(avantX, avantZ))
        {
            // Along the border when one of the two directions stays inside, else no farther
            if (terres.permet(focusX, avantZ))
            {
                focusZ = avantZ;
            }
            else
            {
                focusZ = terres.permet(avantX, focusZ) ? focusZ : avantZ;
                focusX = avantX;
            }
        }
        final double ground = groundAround((int) Math.floor(focusX), (int) Math.floor(focusZ));
        chantier = null;
        if (!Double.isNaN(ground))
        {
            // Up quickly so the ground never swallows the view, down slowly so a hole does not drop it
            final double speed = ground > focusY ? 6 : 1.5;
            focusY += (ground - focusY) * Math.min(1, seconds * speed);
        }
    }

    /**
     * The highest ground within a few blocks of the column, NaN when none of it is loaded.
     */
    private static double groundAround(final int x, final int z)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            return Double.NaN;
        }
        double best = Double.NaN;
        for (int dx = -SAMPLE; dx <= SAMPLE; dx++)
        {
            for (int dz = -SAMPLE; dz <= SAMPLE; dz++)
            {
                final int bx = x + dx;
                final int bz = z + dz;
                if (minecraft.level.hasChunk(bx >> 4, bz >> 4))
                {
                    // MOTION_BLOCKING is one of the heightmaps the server sends to clients
                    final boolean bati = chantier != null && bx >= chantier.minX() && bx <= chantier.maxX() && bz >= chantier.minZ() && bz <= chantier.maxZ();
                    final int ground = bati ? solChantier : minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
                    if (ground > minecraft.level.getMinBuildHeight() && (Double.isNaN(best) || ground > best))
                    {
                        best = ground;
                    }
                }
            }
        }
        return Math.max(best, pitRim(minecraft.level, x, z));
    }

    /**
     * The lowest ground on a ring around the column. Higher than the ground below only in a pit: digging under the focus took
     * the view down into the hole with it.
     */
    private static double pitRim(final Level level, final int x, final int z)
    {
        double lowest = Double.MAX_VALUE;
        for (int i = 0; i < 8; i++)
        {
            final int bx = x + (int) Math.round(RIM * Math.cos(i * Math.PI / 4));
            final int bz = z + (int) Math.round(RIM * Math.sin(i * Math.PI / 4));
            if (!level.hasChunk(bx >> 4, bz >> 4))
            {
                return -Double.MAX_VALUE;
            }
            lowest = Math.min(lowest, level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz));
        }
        return lowest;
    }

    /**
     * The block under the mouse, given in screen fractions (0..1 from the top left), or null when the mouse points at the
     * sky, at ground that is not loaded, or when the camera matrices are not known yet.
     */
    @Nullable
    public static BlockHitResult pick(final double fx, final double fy)
    {
        return pick(fx, fy, false);
    }

    /**
     * Same; {@code water} makes the surface of the water count as ground (a ship floats), instead of the bed under it. A tree
     * is looked through: the ray goes on through its leaves and trunk to the ground it grows on, so a building is never aimed
     * onto a crown.
     */
    @Nullable
    public static BlockHitResult pick(final double fx, final double fy, final boolean water)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final Vec3[] ray = ray(fx, fy);
        if (ray == null || minecraft.level == null || minecraft.player == null)
        {
            return null;
        }
        final Vec3 direction = ray[1].subtract(ray[0]).normalize();
        Vec3 from = ray[0];
        for (int pass = 0; pass < FOLIAGE_PASSES; pass++)
        {
            final BlockHitResult hit = minecraft.level.clip(new ClipContext(from, ray[1], ClipContext.Block.COLLIDER,
              water ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE, minecraft.player));
            if (hit.getType() != HitResult.Type.BLOCK)
            {
                return null;
            }
            if (!foliage(minecraft.level, hit.getBlockPos()))
            {
                return hit;
            }
            // On past this block: a start inside a block hits that block again, so go a block's width further each time
            from = hit.getLocation().add(direction.scale(1.05));
        }
        return null;
    }

    /**
     * Leaves, and the logs of a natural tree: what a crown is made of.
     */
    private static boolean foliage(final Level level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        return state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) && Terrain.treeLog(level, pos);
    }

    /**
     * The ray from the camera through the mouse (screen fractions, 0..1 from the top left): its start and its far end, or
     * null while the camera matrices are not known yet.
     */
    @Nullable
    public static Vec3[] ray(final double fx, final double fy)
    {
        if (!matrices)
        {
            return null;
        }
        final Matrix4f inverse = new Matrix4f(PROJECTION).mul(VIEW).invert();
        final float ndcX = (float) (fx * 2 - 1);
        final float ndcY = (float) (1 - fy * 2);
        final Vector3f near = inverse.transformProject(ndcX, ndcY, -1, new Vector3f());
        final Vector3f far = inverse.transformProject(ndcX, ndcY, 1, new Vector3f());
        final Vector3f dir = new Vector3f(far).sub(near).normalize();
        final Vec3 camera = position();
        final Vec3 from = new Vec3(camera.x + near.x, camera.y + near.y, camera.z + near.z);
        return new Vec3[] {from, from.add(dir.x * 400, dir.y * 400, dir.z * 400)};
    }

    /**
     * Where a world point falls on the screen (fractions, 0..1 from the top left), or null when it is behind the camera or
     * the matrices are not known yet.
     */
    @Nullable
    public static double[] ecran(final Vec3 point)
    {
        if (!matrices)
        {
            return null;
        }
        final Vec3 camera = position();
        final org.joml.Vector4f clip = new Matrix4f(PROJECTION).mul(VIEW)
          .transform(new org.joml.Vector4f((float) (point.x - camera.x), (float) (point.y - camera.y), (float) (point.z - camera.z), 1));
        if (clip.w <= 0.01f)
        {
            return null;
        }
        return new double[] {(clip.x / clip.w + 1) / 2, (1 - clip.y / clip.w) / 2};
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (active && event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY)
        {
            PROJECTION.set(event.getProjectionMatrix());
            VIEW.set(event.getModelViewMatrix());
            matrices = true;
        }
    }

    /** The camera is far above the player: no first-person hand in the picture. */
    @SubscribeEvent
    public static void onRenderHand(final RenderHandEvent event)
    {
        if (active)
        {
            event.setCanceled(true);
        }
    }
}
