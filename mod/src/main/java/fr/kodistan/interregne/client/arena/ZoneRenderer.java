package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.block.PedestalBeam;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The capture zones in the world (retours 3, critère 5; mod/docs/arenes-retours-3/zones.md): the floor tinted in the
 * colour of who holds it, a lit edge, a see-through wall of light seen from far, the capture filling the foot of that
 * wall and an arc on the floor, and a thin column up to the first ceiling.
 * <p>
 * Drawn with the vanilla translucent beacon beam and a white texture of ours: no shader of ours, a player's shader pack
 * (Iris) lights it like a beacon's beam and keeps its colour and opacity.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ZoneRenderer
{
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/misc/zone_white.png");
    /** Around the ring; the progress starts north and runs clockwise. */
    private static final int SEGMENTS = 72;
    /** The sides of the circle the floor's squares are cut to. */
    private static final int CUT = 48;
    private static final float LIFT = 0.025F;
    private static final float WALL_HEIGHT = 4.5F;
    private static final float WALL_FOOT = 0.4F;
    private static final float WALL_RIM = 0.14F;
    private static final float EDGE = 0.32F;
    private static final float ARC_IN = 0.56F;
    private static final float ARC_OUT = 0.74F;
    private static final int COLUMN_MAX = 48;
    private static final int GROUND_TICKS = 20;

    /** One capture zone as this player sees it now. */
    record Zone(String key, Vec3 centre, float radius, float height, float progress, ZoneStyle.State state)
    {
    }

    /** A square of the floor cut to the circle: its corners (x, z from the centre) and its height. */
    private record Cell(float[] corners, float y)
    {
    }

    /** The relief of a zone: heights from the zone's feet. */
    private record Ground(long at, List<Cell> cells, float[] rim, float[] arc, float centre, int column)
    {
    }

    private static final Map<String, Ground> GROUNDS = new HashMap<>();
    private static final Map<String, Float> SHOWN = new HashMap<>();
    private static long lastFrame;

    private ZoneRenderer()
    {
    }

    /** The capture zones of the last state received, empty out of an arena. */
    static List<Zone> zones()
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null || state.objectives().isEmpty())
        {
            return List.of();
        }
        final Map<Integer, Float> heights = new HashMap<>();
        final ListTag details = state.extra().getList(ArenaObjectives.EXTRA_LIST, Tag.TAG_COMPOUND);
        for (int i = 0; i < details.size(); i++)
        {
            final CompoundTag tag = details.getCompound(i);
            if (tag.contains("hauteur"))
            {
                heights.put(tag.getInt("i"), tag.getFloat("hauteur"));
            }
        }
        final List<ObjectiveHud.Row> rows = ObjectiveHud.rows(state);
        final List<Zone> zones = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++)
        {
            final ObjectiveHud.Row row = rows.get(i);
            final ArenaGimmickPayload.Objective objective = row.objective();
            if (!ArenaObjectives.ZONE.equals(objective.type()) || row.radius() <= 0)
            {
                continue;
            }
            final ZoneStyle.State style = ZoneStyle.state(row.waiting(), objective.contested(), !objective.holderName().isEmpty(),
              ObjectiveHud.ownSide(objective));
            zones.add(new Zone(objective.id() + "@" + BlockPos.containing(objective.pos()).toShortString(), objective.pos(), (float) row.radius(),
              heights.getOrDefault(i, 4F), row.waiting() ? 0F : objective.progress(), style));
        }
        return zones;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        GROUNDS.clear();
        SHOWN.clear();
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !ClientArena.inArena())
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final ClientLevel level = mc.level;
        final List<Zone> zones = zones();
        if (level == null || zones.isEmpty())
        {
            return;
        }
        final long millis = System.currentTimeMillis();
        final float seconds = Math.min(0.25F, (millis - lastFrame) / 1000F);
        lastFrame = millis;
        final Vec3 camera = event.getCamera().getPosition();
        final float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        final PoseStack pose = event.getPoseStack();
        final MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // The columns first: their core is opaque, the see-through parts go over it
        for (final Zone zone : zones)
        {
            // It shows the way from afar: inside, it would only stand in front of the crosshair
            if (zone.state() == ZoneStyle.State.WAITING || within(camera, zone))
            {
                continue;
            }
            final Ground ground = ground(level, zone);
            final int rgb = ZoneStyle.alpha(zone.state(), millis) < 1F ? ZoneStyle.whiten(zone.state().rgb(), 0.6F) : zone.state().rgb();
            pose.pushPose();
            pose.translate(zone.centre().x - 0.5 - camera.x, zone.centre().y + ground.centre() - camera.y, zone.centre().z - 0.5 - camera.z);
            BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partial, 1F, level.getGameTime(), 0, ground.column(),
              0xFF000000 | rgb, 0.2F, 0.36F);
            pose.popPose();
        }
        buffers.endBatch(RenderType.beaconBeam(BeaconRenderer.BEAM_LOCATION, false));
        buffers.endBatch(RenderType.beaconBeam(BeaconRenderer.BEAM_LOCATION, true));

        final RenderType type = RenderType.beaconBeam(WHITE, true);
        final VertexConsumer out = buffers.getBuffer(type);
        for (final Zone zone : zones)
        {
            final float shown = ZoneStyle.towards(SHOWN.getOrDefault(zone.key(), zone.progress()), zone.progress(), seconds);
            SHOWN.put(zone.key(), shown);
            final boolean inside = within(camera, zone);
            pose.pushPose();
            pose.translate(zone.centre().x - camera.x, zone.centre().y - camera.y, zone.centre().z - camera.z);
            draw(out, pose.last(), zone, ground(level, zone), shown, ZoneStyle.alpha(zone.state(), millis), inside);
            pose.popPose();
        }
        buffers.endBatch(type);
    }

    static boolean within(final Vec3 camera, final Zone zone)
    {
        return ZoneStyle.inside(camera.x, camera.y, camera.z, zone.centre().x, zone.centre().y, zone.centre().z, zone.radius(), zone.height());
    }

    private static void draw(final VertexConsumer out, final PoseStack.Pose pose, final Zone zone, final Ground ground, final float progress,
      final float alpha, final boolean inside)
    {
        final int rgb = zone.state().rgb();
        final float r = zone.radius();
        final float floorAlpha = (zone.state() == ZoneStyle.State.FREE ? 0.3F : 0.42F) * (inside ? 0.7F : 1F) * alpha;
        final int floor = ZoneStyle.argb(rgb, floorAlpha);
        for (final Cell cell : ground.cells())
        {
            final float[] c = cell.corners();
            final float y = cell.y() + LIFT;
            // A fan over the cut square, each triangle as a quad with a doubled corner
            for (int i = 1; i + 1 < c.length / 2; i++)
            {
                quad(out, pose, c[0], y, c[1], floor, c[2 * i], y, c[2 * i + 1], floor,
                  c[2 * i + 2], y, c[2 * i + 3], floor, c[2 * i + 2], y, c[2 * i + 3], floor);
            }
        }

        final int filled = ZoneStyle.filled(progress, SEGMENTS);
        final int light = ZoneStyle.whiten(rgb, 0.3F);
        final int edge = ZoneStyle.argb(light, 0.95F * alpha);
        final int arcDone = ZoneStyle.argb(ZoneStyle.whiten(rgb, 0.45F), 0.92F * alpha);
        final int arcLeft = ZoneStyle.argb(rgb, 0.22F * alpha);
        // Seen from inside, the wall leaves the fight readable
        final float wall = alpha * (inside ? 0.35F : 1F);
        for (int i = 0; i < SEGMENTS; i++)
        {
            final double a0 = Math.PI * 2 * i / SEGMENTS;
            final double a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            final float x0 = (float) Math.sin(a0);
            final float z0 = (float) -Math.cos(a0);
            final float x1 = (float) Math.sin(a1);
            final float z1 = (float) -Math.cos(a1);
            final float y0 = ground.rim()[i] + LIFT + 0.01F;
            final float y1 = ground.rim()[i + 1] + LIFT + 0.01F;
            flat(out, pose, x0, z0, x1, z1, r - EDGE, r, y0, y1, edge);
            final boolean done = i < filled;
            if (filled > 0)
            {
                flat(out, pose, x0, z0, x1, z1, r * ARC_IN, r * ARC_OUT, ground.arc()[i] + LIFT + 0.01F, ground.arc()[i + 1] + LIFT + 0.01F,
                  done ? arcDone : arcLeft);
            }
            // The foot of the wall: the bar of the capture, bright where it is filled
            final int foot = ZoneStyle.argb(done ? ZoneStyle.whiten(rgb, 0.45F) : rgb, (done ? 0.95F : filled > 0 ? 0.3F : 0.7F) * wall);
            band(out, pose, r, x0, z0, x1, z1, y0, y1, 0F, WALL_FOOT, foot, foot);
            final float strength = (done ? 0.75F : filled > 0 ? 0.35F : 0.55F) * wall;
            band(out, pose, r, x0, z0, x1, z1, y0, y1, WALL_FOOT, WALL_HEIGHT, ZoneStyle.argb(rgb, strength), ZoneStyle.argb(rgb, 0.12F * wall));
            // A lit rim: the cylinder reads from far and from below, where its foot is hidden
            final int rim = ZoneStyle.argb(light, 0.85F * wall);
            band(out, pose, r, x0, z0, x1, z1, y0, y1, WALL_HEIGHT, WALL_HEIGHT + WALL_RIM, rim, rim);
        }
    }

    /** A flat ring piece between two radii, from one angle to the next. */
    private static void flat(final VertexConsumer out, final PoseStack.Pose pose, final float x0, final float z0, final float x1, final float z1,
      final float in, final float outer, final float y0, final float y1, final int argb)
    {
        quad(out, pose, x0 * in, y0, z0 * in, argb, x0 * outer, y0, z0 * outer, argb, x1 * outer, y1, z1 * outer, argb, x1 * in, y1, z1 * in, argb);
    }

    /** A piece of the wall between two heights above its foot. */
    private static void band(final VertexConsumer out, final PoseStack.Pose pose, final float r, final float x0, final float z0, final float x1,
      final float z1, final float y0, final float y1, final float from, final float to, final int low, final int high)
    {
        quad(out, pose, x0 * r, y0 + from, z0 * r, low, x1 * r, y1 + from, z1 * r, low, x1 * r, y1 + to, z1 * r, high, x0 * r, y0 + to, z0 * r, high);
    }

    /** Both sides: the zone is looked at from within as from without. */
    private static void quad(final VertexConsumer out, final PoseStack.Pose pose,
      final float ax, final float ay, final float az, final int a, final float bx, final float by, final float bz, final int b,
      final float cx, final float cy, final float cz, final int c, final float dx, final float dy, final float dz, final int d)
    {
        final Matrix4f m = pose.pose();
        vertex(out, pose, m, ax, ay, az, a);
        vertex(out, pose, m, bx, by, bz, b);
        vertex(out, pose, m, cx, cy, cz, c);
        vertex(out, pose, m, dx, dy, dz, d);
        vertex(out, pose, m, dx, dy, dz, d);
        vertex(out, pose, m, cx, cy, cz, c);
        vertex(out, pose, m, bx, by, bz, b);
        vertex(out, pose, m, ax, ay, az, a);
    }

    private static void vertex(final VertexConsumer out, final PoseStack.Pose pose, final Matrix4f m, final float x, final float y, final float z,
      final int argb)
    {
        out.addVertex(m, x, y, z).setColor(argb).setUv(0.5F, 0.5F).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0F, 1F, 0F);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The relief, read again every second (the Feu's lava moves)

    private static Ground ground(final ClientLevel level, final Zone zone)
    {
        final Ground known = GROUNDS.get(zone.key());
        final long now = level.getGameTime();
        if (known != null && now >= known.at() && now - known.at() < GROUND_TICKS)
        {
            return known;
        }
        final double cx = zone.centre().x;
        final double cz = zone.centre().z;
        final int base = (int) Math.floor(zone.centre().y);
        final float r = zone.radius();
        final List<Cell> cells = new ArrayList<>();
        for (int x = (int) Math.floor(cx - r); x <= (int) Math.floor(cx + r); x++)
        {
            for (int z = (int) Math.floor(cz - r); z <= (int) Math.floor(cz + r); z++)
            {
                final float[] corners = cut((float) (x - cx), (float) (z - cz), r);
                if (corners.length < 6)
                {
                    continue;
                }
                final double y = height(level, x, z, base, zone.height());
                if (!Double.isNaN(y))
                {
                    cells.add(new Cell(corners, (float) (y - zone.centre().y)));
                }
            }
        }
        final double middle = height(level, (int) Math.floor(cx), (int) Math.floor(cz), base, zone.height());
        final float centre = Double.isNaN(middle) ? 0F : (float) (middle - zone.centre().y);
        final BlockPos foot = BlockPos.containing(cx, zone.centre().y + centre + 0.01, cz);
        final Ground ground = new Ground(now, cells, around(level, zone, r - 0.1F), around(level, zone, r * ARC_OUT), centre,
          PedestalBeam.height(level, foot, COLUMN_MAX));
        GROUNDS.put(zone.key(), ground);
        return ground;
    }

    /** The floor at each angle of the ring, at this distance of the centre. */
    private static float[] around(final ClientLevel level, final Zone zone, final float radius)
    {
        final float[] heights = new float[SEGMENTS + 1];
        final int base = (int) Math.floor(zone.centre().y);
        for (int i = 0; i <= SEGMENTS; i++)
        {
            final double angle = Math.PI * 2 * i / SEGMENTS;
            final double y = height(level, (int) Math.floor(zone.centre().x + Math.sin(angle) * radius),
              (int) Math.floor(zone.centre().z - Math.cos(angle) * radius), base, zone.height());
            heights[i] = Double.isNaN(y) ? 0F : (float) (y - zone.centre().y);
        }
        return heights;
    }

    private static double height(final ClientLevel level, final int x, final int z, final int base, final float zoneHeight)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // Two blocks down: lower, the server counts nobody (ArenaObjectives.inHill), the wall stays level there
        return ZoneStyle.floor(y -> top(level, pos.set(x, y, z)), base, Math.max(0, (int) zoneHeight - 2), 2);
    }

    /** How high what one stands on reaches in a block: its collision, or the lava filling it; 0 for none. */
    private static double top(final ClientLevel level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.BARRIER) || state.is(Blocks.LIGHT))
        {
            return 0;
        }
        final VoxelShape shape = state.getCollisionShape(level, pos);
        if (!shape.isEmpty())
        {
            return Math.min(1, shape.max(Direction.Axis.Y));
        }
        final FluidState fluid = state.getFluidState();
        return fluid.is(FluidTags.LAVA) ? fluid.getHeight(level, pos) : 0;
    }

    /** The unit square at (x, z) from the centre, cut to the circle: its corners, x and z in turn. */
    private static float[] cut(final float x, final float z, final float radius)
    {
        List<float[]> polygon = new ArrayList<>(List.of(new float[] {x, z}, new float[] {x + 1, z}, new float[] {x + 1, z + 1},
          new float[] {x, z + 1}));
        final float inner = (float) (radius * Math.cos(Math.PI / CUT));
        for (int side = 0; side < CUT && !polygon.isEmpty(); side++)
        {
            final double angle = Math.PI * 2 * (side + 0.5) / CUT;
            final float nx = (float) Math.cos(angle);
            final float nz = (float) Math.sin(angle);
            final List<float[]> kept = new ArrayList<>();
            for (int i = 0; i < polygon.size(); i++)
            {
                final float[] a = polygon.get(i);
                final float[] b = polygon.get((i + 1) % polygon.size());
                final float da = a[0] * nx + a[1] * nz - inner;
                final float db = b[0] * nx + b[1] * nz - inner;
                if (da <= 0)
                {
                    kept.add(a);
                }
                if (da < 0 && db > 0 || da > 0 && db < 0)
                {
                    final float t = da / (da - db);
                    kept.add(new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
                }
            }
            polygon = kept;
        }
        final float[] corners = new float[polygon.size() * 2];
        for (int i = 0; i < polygon.size(); i++)
        {
            corners[2 * i] = polygon.get(i)[0];
            corners[2 * i + 1] = polygon.get(i)[1];
        }
        return corners;
    }
}
