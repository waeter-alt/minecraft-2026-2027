package fr.kodistan.interregne.client.walls;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallTrace;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * The aerial wall planner's world side: the mouse ray onto the terrain, as the wall sees it (through trees and grass), and
 * the ghost of the wall drawn in the world. The camera is the build mode's ({@link AerialCamera}); the screen drives both.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class WallPlanner
{
    private static boolean active;

    private static final Long2ObjectOpenHashMap<Terrain.Probe> PROBES = new Long2ObjectOpenHashMap<>();

    @Nullable
    private static WallLayout ghost;
    @Nullable
    private static WallTrace.Point cursor;
    private static boolean cursorClosing;
    /**
     * The colony's limits, as unit edges {x, z, dir}: dir 0 runs from (x, z) to (x + 1, z), dir 1 from (x, z) to (x, z + 1).
     */
    private static java.util.List<int[]> border = java.util.List.of();

    /**
     * Shows the colony's limits on the ground.
     */
    static void border(final java.util.List<int[]> edges)
    {
        border = edges;
    }

    private WallPlanner()
    {
    }

    /**
     * Lifts the shared aerial camera above {@code at}, free to roam within {@code range} blocks of {@code anchor} (the town hall).
     */
    static void start(final BlockPos at, final float startYaw, final BlockPos anchor, final double range)
    {
        active = true;
        AerialCamera.start(at, startYaw, anchor, range);
        PROBES.clear();
        ghost = null;
        cursor = null;
    }

    static void stop()
    {
        active = false;
        FORGIVING = false;
        AerialCamera.stop();
        ghost = null;
        cursor = null;
        border = java.util.List.of();
        PROBES.clear();
        PLANS.clear();
        boites = java.util.List.of();
        emprises = (x, z) -> false;
    }

    public static boolean active()
    {
        return active;
    }

    static Terrain.Probe probe(final int x, final int z)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            return Terrain.Probe.UNKNOWN;
        }
        final long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
        Terrain.Probe probe = PROBES.get(key);
        if (probe == null)
        {
            final java.util.function.LongPredicate roads = cell -> ClientRoads.at((int) (cell >> 32), (int) cell) != null;
            // An upgrade or a repair reads as the server's forgiving reader; a new or retraced wall by the town's rules
            probe = FORGIVING ? fr.kodistan.interregne.walls.WallLayout.overRoad(Terrain.probe(minecraft.level, x, z, WallPlanner::forgivable), x, z, roads)
                      : fr.kodistan.interregne.walls.WallGround.probe(minecraft.level, x, z, emprises, FRESH || OWN.contains(key), roads);
            if (probe.loaded())
            {
                PROBES.put(key, probe);
            }
        }
        return probe;
    }

    /**
     * The footprints of the town's buildings, where a wall may not go (see {@link fr.kodistan.interregne.walls.WallGround}).
     */
    private static fr.kodistan.interregne.terrain.SondeSol.Intouchable emprises = (x, z) -> false;
    private static java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> boites = java.util.List.of();
    private static final Map<String, java.util.Optional<com.ldtteam.structurize.blueprints.v1.Blueprint>> PLANS = new HashMap<>();

    /**
     * Reads the town's buildings again, each box at its highest level as the server takes it (a building whose hut
     * block is not loaded here is unknown: the server still refuses a wall through it, and says so). True when they
     * changed: the terrain is then read again.
     */
    static boolean batiments(final com.minecolonies.api.colony.IColonyView colony)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> found = new java.util.ArrayList<>();
        final java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> standing = new java.util.ArrayList<>();
        if (minecraft.level != null)
        {
            final net.minecraft.world.level.levelgen.structure.BoundingBox everywhere = new net.minecraft.world.level.levelgen.structure.BoundingBox(
              -30_000_000, minecraft.level.getMinBuildHeight(), -30_000_000, 30_000_000, minecraft.level.getMaxBuildHeight(), 30_000_000);
            for (final com.minecolonies.api.colony.buildings.views.IBuildingView building : colony.getBuildings())
            {
                if (!(minecraft.level.getBlockEntity(building.getPosition()) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding hut))
                {
                    continue;
                }
                final net.minecraft.util.Tuple<BlockPos, BlockPos> corners = hut.getSchematicCorners();
                if (corners == null || corners.getA() == null || corners.getB() == null)
                {
                    continue;
                }
                final net.minecraft.world.level.levelgen.structure.BoundingBox current =
                  net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(building.getPosition().offset(corners.getA()), building.getPosition().offset(corners.getB()));
                standing.add(current);
                found.add(building.getStructurePack() == null || building.getStructurePath() == null ? current
                            : fr.kodistan.interregne.colony.PlacementOverlap.existingBox(minecraft.level, current, building.getBuildingLevel(), building.getBuildingMaxLevel(),
                              building.getStructurePack(), building.getStructurePath(), building.getPosition(), building.getRotationMirror(), everywhere, WallPlanner::plan));
            }
        }
        debout = standing;
        if (found.equals(boites))
        {
            return false;
        }
        boites = found;
        emprises = fr.kodistan.interregne.walls.WallGround.emprises(found);
        PROBES.clear();
        return true;
    }

    @Nullable
    private static com.ldtteam.structurize.blueprints.v1.Blueprint plan(final String pack, final String path)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return PLANS.computeIfAbsent(pack + "|" + path, key -> {
            try
            {
                return java.util.Optional.ofNullable(com.ldtteam.structurize.storage.StructurePacks.getBlueprint(pack, path, true, minecraft.level.registryAccess()));
            }
            catch (final RuntimeException e)
            {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    /**
     * Cells of the colony's own built wall: the terrain is read through its blocks there, as the ground it was built on.
     */
    private static final java.util.Set<Long> OWN = new java.util.HashSet<>();

    /**
     * Tracing a colony's first wall: wall blocks left by a site cut short before it was ever recorded are read
     * through like its own, as the server does on the new trace.
     */
    private static boolean FRESH;

    /**
     * An upgrade or a repair of the standing wall: every non-natural block is read through, as the server does.
     */
    private static boolean FORGIVING;

    static void forgiving(final boolean on)
    {
        if (FORGIVING != on)
        {
            FORGIVING = on;
            PROBES.clear();
        }
    }

    private static boolean forgivable(final net.minecraft.world.level.block.state.BlockState state)
    {
        return fr.kodistan.interregne.walls.WallBlocks.isWallBlock(state) || !Terrain.natural(state);
    }

    static void fresh(final boolean on)
    {
        FRESH = on;
        PROBES.clear();
    }

    static void own(final java.util.Collection<Long> cells)
    {
        OWN.clear();
        OWN.addAll(cells);
        PROBES.clear();
    }

    static void forgetTerrain()
    {
        PROBES.clear();
    }

    static void show(@Nullable final WallLayout layout, @Nullable final WallTrace.Point at, final boolean closing, @Nullable final WallTrace.Point gate)
    {
        ghost = layout;
        cursor = at;
        cursorClosing = closing;
        gatePreview = gate;
    }

    @Nullable
    private static WallTrace.Point gatePreview;

    /**
     * The column under the mouse, given in screen fractions (0..1 from the top left), or null when it points at the
     * sky or the camera matrices are not known yet.
     */
    @Nullable
    static WallTrace.Point pick(final double fx, final double fy)
    {
        final Vec3[] ray = AerialCamera.ray(fx, fy);
        if (ray == null)
        {
            return null;
        }
        final Vec3 dir = ray[1].subtract(ray[0]).normalize();
        double x = ray[0].x;
        double y = ray[0].y;
        double z = ray[0].z;
        final double step = 0.4;
        for (int i = 0; i < 1200; i++)
        {
            final Terrain.Probe probe = probe((int) Math.floor(x), (int) Math.floor(z));
            if (probe.loaded() && y <= probe.ground() + 1)
            {
                return new WallTrace.Point((int) Math.floor(x), (int) Math.floor(z));
            }
            x += dir.x * step;
            y += dir.y * step;
            z += dir.z * step;
        }
        return null;
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (active && event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
        {
            drawGhost(event);
        }
    }

    // --- Ghost ---

    /**
     * The ghost stands this far off the block faces: drawn exactly on them, over a wall already built (an upgrade, a
     * retouch), it fought the real blocks for the same depth and flickered.
     */
    private static final float LIFT = 0.03f;

    private static final float[] OK = {0.35f, 0.70f, 1.0f, 0.38f};
    private static final float[] OK_TOWER = {0.25f, 0.55f, 0.95f, 0.45f};
    private static final float[] BLOCKED = {1.0f, 0.22f, 0.18f, 0.50f};
    private static final float[] OUTSIDE = {1.0f, 0.62f, 0.15f, 0.45f};
    private static final float[] CURSOR = {1.0f, 1.0f, 1.0f, 0.55f};
    private static final float[] CLOSING = {0.40f, 0.95f, 0.40f, 0.60f};

    private static void drawGhost(final RenderLevelStageEvent event)
    {
        if (ghost == null && cursor == null && border.isEmpty() && boites.isEmpty())
        {
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final Matrix4f matrix = pose.last().pose();
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());

        drawBorder(out, matrix);
        drawEmprises(out, matrix);
        if (ghost != null)
        {
            final Map<Long, WallLayout.Column> byCell = new HashMap<>();
            for (final WallLayout.Column column : ghost.columns())
            {
                byCell.put(key(column.x(), column.z()), column);
            }
            for (final WallLayout.Column column : ghost.columns())
            {
                final float[] color = color(column.status(), false);
                column(out, matrix, column, byCell, color);
            }
            for (final WallLayout.Tower tower : ghost.towers())
            {
                tower(out, matrix, tower, color(tower.status(), true));
            }
            for (final WallLayout.Gate gate : ghost.gates())
            {
                final boolean preview = gatePreview != null && gatePreview.x() == gate.x() && gatePreview.z() == gate.z();
                gate(out, matrix, gate, gate.status() != WallLayout.Status.OK ? color(gate.status(), false) : preview ? GATE_PREVIEW : GATE);
            }
        }
        if (cursor != null)
        {
            final Terrain.Probe probe = probe(cursor.x(), cursor.z());
            if (!probe.loaded())
            {
                buffers.endBatch(RenderType.debugQuads());
                pose.popPose();
                return;
            }
            final float y = probe.ground() + 1;
            box(out, matrix, cursor.x() - 0.1f, y, cursor.z() - 0.1f, cursor.x() + 1.1f, y + 0.25f, cursor.z() + 1.1f, cursorClosing ? CLOSING : CURSOR);
        }
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    private static final float[] BORDER = {0.44f, 0.88f, 0.72f, 0.85f};
    private static final float BORDER_HEIGHT = 5f;

    /**
     * The colony's limits: a low glowing curtain standing on the ground, fading upward, unlike anything the wall uses.
     */
    private static void drawBorder(final VertexConsumer out, final Matrix4f m)
    {
        for (final int[] edge : border)
        {
            final int x = edge[0];
            final int z = edge[1];
            final boolean alongX = edge[2] == 0;
            final Terrain.Probe a = probe(x, z);
            final Terrain.Probe b = alongX ? probe(x, z - 1) : probe(x - 1, z);
            if (!a.loaded() && !b.loaded())
            {
                continue;
            }
            final float y0 = Math.max(a.loaded() ? a.ground() : Integer.MIN_VALUE, b.loaded() ? b.ground() : Integer.MIN_VALUE) + 1.02f;
            final float y1 = y0 + BORDER_HEIGHT;
            final float x1 = alongX ? x + 1 : x;
            final float z1 = alongX ? z : z + 1;
            out.addVertex(m, x, y0, z).setColor(BORDER[0], BORDER[1], BORDER[2], BORDER[3]);
            out.addVertex(m, x1, y0, z1).setColor(BORDER[0], BORDER[1], BORDER[2], BORDER[3]);
            out.addVertex(m, x1, y1, z1).setColor(BORDER[0], BORDER[1], BORDER[2], 0f);
            out.addVertex(m, x, y1, z).setColor(BORDER[0], BORDER[1], BORDER[2], 0f);
            // A bright line along the foot, readable from high up
            final float w = 0.5f;
            if (alongX)
            {
                quad(out, m, BORDER, x, y0 + 0.01f, z - w, x, y0 + 0.01f, z + w, x1, y0 + 0.01f, z + w, x1, y0 + 0.01f, z - w);
            }
            else
            {
                quad(out, m, BORDER, x - w, y0 + 0.01f, z, x - w, y0 + 0.01f, z1, x + w, y0 + 0.01f, z1, x + w, y0 + 0.01f, z);
            }
        }
    }

    private static final float[] EMPRISE = {1.0f, 0.93f, 0.72f, 0.60f};

    /**
     * The footprints a wall may not enter, each as a low pale kerb on the ground: a building's room is wider than what
     * stands today (it grows with its levels), and a wall refused "for nothing one can see" is the worst refusal.
     */
    private static void drawEmprises(final VertexConsumer out, final Matrix4f m)
    {
        for (final net.minecraft.world.level.levelgen.structure.BoundingBox box : boites)
        {
            final int x0 = box.minX() - 1;
            final int z0 = box.minZ() - 1;
            final int x1 = box.maxX() + 2;
            final int z1 = box.maxZ() + 2;
            for (int x = x0; x < x1; x++)
            {
                kerb(out, m, x, z0, x + 1, z0, probe(x, z0 - 1));
                kerb(out, m, x, z1, x + 1, z1, probe(x, z1));
            }
            for (int z = z0; z < z1; z++)
            {
                kerb(out, m, x0, z, x0, z + 1, probe(x0 - 1, z));
                kerb(out, m, x1, z, x1, z + 1, probe(x1, z));
            }
        }
    }

    private static void kerb(final VertexConsumer out, final Matrix4f m, final float ax, final float az, final float bx, final float bz, final Terrain.Probe outside)
    {
        if (!outside.loaded())
        {
            return;
        }
        final float y = outside.ground() + 1.03f;
        final float w = 0.3f;
        final boolean alongX = az == bz;
        if (alongX)
        {
            quad(out, m, EMPRISE, ax, y, az - w, ax, y, az + w, bx, y, az + w, bx, y, az - w);
        }
        else
        {
            quad(out, m, EMPRISE, ax - w, y, az, ax - w, y, bz, ax + w, y, bz, ax + w, y, az);
        }
        out.addVertex(m, ax, y, az).setColor(EMPRISE[0], EMPRISE[1], EMPRISE[2], 0.35f);
        out.addVertex(m, bx, y, bz).setColor(EMPRISE[0], EMPRISE[1], EMPRISE[2], 0.35f);
        out.addVertex(m, bx, y + 1.2f, bz).setColor(EMPRISE[0], EMPRISE[1], EMPRISE[2], 0f);
        out.addVertex(m, ax, y + 1.2f, az).setColor(EMPRISE[0], EMPRISE[1], EMPRISE[2], 0f);
    }

    private static java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> debout = java.util.List.of();

    /**
     * Dev trials only: the ground read with the buildings' boxes as they stand today, not at their highest level, to
     * measure what the choice between the two costs a wall.
     */
    static fr.kodistan.interregne.walls.WallLayout.Ground solBatimentsDebout()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final fr.kodistan.interregne.terrain.SondeSol.Intouchable now = fr.kodistan.interregne.walls.WallGround.emprises(debout);
        final Map<Long, Terrain.Probe> memo = new HashMap<>();
        return (x, z) -> memo.computeIfAbsent(key(x, z), k -> fr.kodistan.interregne.walls.WallGround.probe(minecraft.level, x, z, now, false,
          cell -> ClientRoads.at((int) (cell >> 32), (int) cell) != null));
    }

    /**
     * The town's buildings' boxes as last read (see {@link #batiments}).
     */
    static java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> boites()
    {
        return boites;
    }

    /**
     * A round tower as it will stand: its cells, outer sides only, and merlons on every other block of its rim.
     */
    private static void tower(final VertexConsumer out, final Matrix4f m, final WallLayout.Tower tower, final float[] color)
    {
        final float y0 = tower.bottom();
        final float y1 = tower.top() + 1 + LIFT;
        for (int dx = 0; dx < tower.size(); dx++)
        {
            for (int dz = 0; dz < tower.size(); dz++)
            {
                final int x = tower.x() + dx;
                final int z = tower.z() + dz;
                if (!tower.covers(x, z))
                {
                    continue;
                }
                quad(out, m, color, x - LIFT, y1, z - LIFT, x - LIFT, y1, z + 1 + LIFT, x + 1 + LIFT, y1, z + 1 + LIFT, x + 1 + LIFT, y1, z - LIFT);
                final boolean north = !tower.covers(x, z - 1);
                final boolean south = !tower.covers(x, z + 1);
                final boolean west = !tower.covers(x - 1, z);
                final boolean east = !tower.covers(x + 1, z);
                if (north)
                {
                    wall(out, m, color, y0, y1, x, z - LIFT, x + 1, z - LIFT);
                }
                if (south)
                {
                    wall(out, m, color, y0, y1, x + 1, z + 1 + LIFT, x, z + 1 + LIFT);
                }
                if (west)
                {
                    wall(out, m, color, y0, y1, x - LIFT, z + 1, x - LIFT, z);
                }
                if (east)
                {
                    wall(out, m, color, y0, y1, x + 1 + LIFT, z, x + 1 + LIFT, z + 1);
                }
                if ((north || south || west || east) && ((x + z) & 1) == 0)
                {
                    box(out, m, x - LIFT, y1, z - LIFT, x + 1 + LIFT, y1 + 1, z + 1 + LIFT, color);
                }
            }
        }
    }

    private static final float[] GATE = {1.0f, 0.80f, 0.25f, 0.50f};
    private static final float[] GATE_PREVIEW = {1.0f, 0.93f, 0.55f, 0.45f};

    /**
     * A gatehouse: its two turrets, the lintel over the passage and a thin strip on the passage floor.
     */
    private static void gate(final VertexConsumer out, final Matrix4f m, final WallLayout.Gate gate, final float[] color)
    {
        final int half = WallLayout.GATE_HALF;
        final int inner = WallLayout.PASSAGE_HALF;
        final int depth = gate.depth();
        // Corners of a span along the wall (from a to b inclusive) and across it, as a box
        gateBox(out, m, gate, -half, -inner - 1, -depth, depth, gate.floor() + 1, gate.crest() + 3, color);
        gateBox(out, m, gate, inner + 1, half, -depth, depth, gate.floor() + 1, gate.crest() + 3, color);
        gateBox(out, m, gate, -inner, inner, -depth, depth, gate.crest(), gate.crest() + 2, color);
        gateBox(out, m, gate, -inner, inner, -depth, depth, gate.floor() + 1, gate.floor() + 1.1f, color);
    }

    private static void gateBox(final VertexConsumer out, final Matrix4f m, final WallLayout.Gate gate, final int along0, final int along1,
      final int across0, final int across1, final float y0, final float y1, final float[] color)
    {
        final int ax = gate.x() + along0 * gate.ux() - across0 * gate.uz();
        final int az = gate.z() + along0 * gate.uz() + across0 * gate.ux();
        final int bx = gate.x() + along1 * gate.ux() - across1 * gate.uz();
        final int bz = gate.z() + along1 * gate.uz() + across1 * gate.ux();
        box(out, m, Math.min(ax, bx) - LIFT, y0, Math.min(az, bz) - LIFT, Math.max(ax, bx) + 1 + LIFT, y1 + LIFT, Math.max(az, bz) + 1 + LIFT, color);
    }

    private static float[] color(final WallLayout.Status status, final boolean tower)
    {
        return switch (status)
        {
            case OK -> tower ? OK_TOWER : OK;
            case BLOCKED -> BLOCKED;
            case OUTSIDE -> OUTSIDE;
        };
    }

    /**
     * A wall column: its top, and each side only where the neighbour does not cover it, so the translucent ghost
     * does not stack into a dark mush.
     */
    private static void column(final VertexConsumer out, final Matrix4f m, final WallLayout.Column c, final Map<Long, WallLayout.Column> byCell,
      final float[] color)
    {
        final float x0 = c.x() - LIFT;
        final float z0 = c.z() - LIFT;
        final float x1 = c.x() + 1 + LIFT;
        final float z1 = c.z() + 1 + LIFT;
        final float y0 = c.bottom();
        final float y1 = c.top() + 1 + LIFT;
        quad(out, m, color, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        // north (-z), south (+z), west (-x), east (+x)
        side(out, m, color, byCell.get(key(c.x(), c.z() - 1)), y0, y1, x0, z0, x1, z0);
        side(out, m, color, byCell.get(key(c.x(), c.z() + 1)), y0, y1, x1, z1, x0, z1);
        side(out, m, color, byCell.get(key(c.x() - 1, c.z())), y0, y1, x0, z1, x0, z0);
        side(out, m, color, byCell.get(key(c.x() + 1, c.z())), y0, y1, x1, z0, x1, z1);
    }

    private static void side(final VertexConsumer out, final Matrix4f m, final float[] color, @Nullable final WallLayout.Column neighbour,
      final float y0, final float y1, final float ax, final float az, final float bx, final float bz)
    {
        if (neighbour == null)
        {
            wall(out, m, color, y0, y1, ax, az, bx, bz);
            return;
        }
        final float nTop = neighbour.top() + 1 + LIFT;
        final float nBottom = neighbour.bottom();
        if (y1 > nTop)
        {
            wall(out, m, color, Math.max(y0, nTop), y1, ax, az, bx, bz);
        }
        if (y0 < nBottom)
        {
            wall(out, m, color, y0, Math.min(y1, nBottom), ax, az, bx, bz);
        }
    }

    private static void wall(final VertexConsumer out, final Matrix4f m, final float[] color, final float y0, final float y1, final float ax,
      final float az, final float bx, final float bz)
    {
        quad(out, m, color, ax, y0, az, bx, y0, bz, bx, y1, bz, ax, y1, az);
    }

    private static void box(final VertexConsumer out, final Matrix4f m, final float x0, final float y0, final float z0, final float x1,
      final float y1, final float z1, final float[] color)
    {
        quad(out, m, color, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(out, m, color, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        wall(out, m, color, y0, y1, x0, z0, x1, z0);
        wall(out, m, color, y0, y1, x1, z1, x0, z1);
        wall(out, m, color, y0, y1, x0, z1, x0, z0);
        wall(out, m, color, y0, y1, x1, z0, x1, z1);
    }

    private static void quad(final VertexConsumer out, final Matrix4f m, final float[] c, final float ax, final float ay, final float az,
      final float bx, final float by, final float bz, final float cx, final float cy, final float cz, final float dx, final float dy, final float dz)
    {
        out.addVertex(m, ax, ay, az).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, bx, by, bz).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, cx, cy, cz).setColor(c[0], c[1], c[2], c[3]);
        out.addVertex(m, dx, dy, dz).setColor(c[0], c[1], c[2], c[3]);
    }

    private static long key(final int x, final int z)
    {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
