package fr.kodistan.interregne.client.build;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.routes.HandPath;
import fr.kodistan.interregne.routes.HandPathPayload;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The path traced by hand, in the build mode: each click puts a point on the ground, the points are joined by straight runs,
 * the length gives the price and one confirmation sends the points to the server, which works everything out again. The
 * same {@link HandPath} analysis runs here and there, so the colours drawn on the ground are what the server will say.
 */
final class PathTool
{
    /** Same pace as the building's checks: the colony's data reaches the client after a while. */
    private static final long REFRESH_MS = 1200;

    private static final PathClicks CLICKS = new PathClicks();
    private static final List<BlockPos> POINTS = CLICKS.points();
    @Nullable
    private static BlockPos cursor;

    /** One block column of the path as drawn: its top, and what the analysis says of it. */
    private record Column(int x, int z, float y, HandPath.Status status, boolean centre, boolean tentative)
    {
    }

    private static List<Column> columns = List.of();
    private static float[] pointHeights = new float[0];
    private static int length;
    private static List<PlacementCheck.Row> rows = List.of();
    @Nullable
    private static IColonyView colony;
    private static String stamp = "";
    private static long stampAt;

    /** The line of the last path sent, kept as long as the server may refuse it. */
    private static List<BlockPos> envoye = List.of();
    private static long envoyeA;
    private static final long REPONSE_MS = 5000;

    private PathTool()
    {
    }

    static void reset()
    {
        CLICKS.clear();
        envoye = List.of();
        cursor = null;
        columns = List.of();
        pointHeights = new float[0];
        length = 0;
        rows = List.of();
        colony = null;
        stamp = "";
    }

    static int points()
    {
        return POINTS.size();
    }

    static boolean hasCursor()
    {
        return cursor != null;
    }

    /** A run is started and its line follows the mouse. */
    static boolean tracing()
    {
        return CLICKS.open();
    }

    /** The mouse points at this block of ground. */
    static void aim(final BlockHitResult hit)
    {
        cursor = hit.getBlockPos();
    }

    /** A click on the ground block under the mouse: starts a run, or sets its end ({@link PathClicks}). */
    static void add(final BlockHitResult hit)
    {
        CLICKS.click(hit.getBlockPos());
        stamp = "";
    }

    /** Takes back the run being traced, or else the last run set down. */
    static boolean undo()
    {
        final boolean undone = CLICKS.undo();
        stamp = "";
        return undone;
    }

    /** Wipes the whole line; Ctrl+Z gives it back. */
    static void effacer()
    {
        CLICKS.effacer();
        stamp = "";
    }

    static void annuler()
    {
        CLICKS.annuler();
        stamp = "";
    }

    static void retablir()
    {
        CLICKS.retablir();
        stamp = "";
    }

    static boolean annulable()
    {
        return CLICKS.annulable();
    }

    static boolean retablissable()
    {
        return CLICKS.retablissable();
    }

    private static boolean same(final BlockPos a, final BlockPos b)
    {
        return PathClicks.same(a, b);
    }

    // --- Analysis ---

    /**
     * What the analysis says of the points set so far (and of the run to the mouse, drawn lighter), made again when something
     * moved or now and then.
     */
    static List<PlacementCheck.Row> checks()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || POINTS.isEmpty())
        {
            columns = List.of();
            length = 0;
            rows = List.of();
            return rows;
        }
        final String now = POINTS + "|" + (cursor == null || !CLICKS.open() ? "" : cursor.getX() + "," + cursor.getZ());
        final long time = Util.getMillis();
        if (!now.equals(stamp) || time - stampAt > REFRESH_MS)
        {
            stamp = now;
            stampAt = time;
            analyse(minecraft);
        }
        return rows;
    }

    private static void analyse(final Minecraft minecraft)
    {
        final var level = minecraft.level;
        final List<int[]> set = new ArrayList<>();
        for (final BlockPos point : POINTS)
        {
            set.add(new int[] {point.getX(), point.getZ()});
        }
        final int confirmed = HandPath.line(set).size();
        final List<int[]> preview = new ArrayList<>(set);
        if (CLICKS.open() && cursor != null && !same(POINTS.getLast(), cursor))
        {
            preview.add(new int[] {cursor.getX(), cursor.getZ()});
        }
        colony = IColonyManager.getInstance().getClosestColonyView(level, POINTS.getFirst());
        final IColonyView view = colony;
        final HandPath.Claim claim = (x, z) -> view != null && view.isCoordInColony(level, new BlockPos(x, 64, z));
        final HandPath.Plan plan = HandPath.analyse(preview, (x, z) -> Terrain.probe(level, x, z), claim);

        final Map<Long, Column> map = new LinkedHashMap<>();
        for (int i = 0; i < plan.cells().size(); i++)
        {
            final HandPath.Cell cell = plan.cells().get(i);
            final boolean tentative = i >= confirmed;
            for (int dz = -HandPath.HALF_WIDTH; dz <= HandPath.HALF_WIDTH; dz++)
            {
                for (int dx = -HandPath.HALF_WIDTH; dx <= HandPath.HALF_WIDTH; dx++)
                {
                    final int x = cell.x() + dx;
                    final int z = cell.z() + dz;
                    final long key = BlockPos.asLong(x, 0, z);
                    if (dx == 0 && dz == 0)
                    {
                        map.put(key, new Column(x, z, cell.ground() + 1.03f, cell.status(), true, tentative));
                    }
                    else if (!map.containsKey(key))
                    {
                        // The sides are only laid where the ground is free and the colony's: where it is not, they are left out
                        final Terrain.Probe probe = Terrain.probe(level, x, z);
                        if (probe.loaded() && !probe.water() && !probe.blocked() && claim.covers(x, z))
                        {
                            map.put(key, new Column(x, z, probe.ground() + 1.03f, HandPath.Status.OK, false, tentative));
                        }
                    }
                }
            }
        }
        columns = List.copyOf(map.values());
        pointHeights = new float[POINTS.size()];
        for (int i = 0; i < POINTS.size(); i++)
        {
            final Terrain.Probe probe = Terrain.probe(level, POINTS.get(i).getX(), POINTS.get(i).getZ());
            pointHeights[i] = (probe.loaded() ? probe.ground() : POINTS.get(i).getY()) + 1;
        }

        length = confirmed;
        final List<HandPath.Cell> done = plan.cells().subList(0, Math.min(confirmed, plan.cells().size()));
        final int bad = (int) done.stream().filter(cell -> cell.status() != HandPath.Status.OK).count();
        final List<PlacementCheck.Row> out = new ArrayList<>();
        final String refusal = HandPath.refusal(new HandPath.Plan(done, bad));
        if (POINTS.size() < 2)
        {
            // No text: the bottom plate says which click is awaited; the row only keeps the tool not valid
            out.add(new PlacementCheck.Row(Ui.State.WAIT, ""));
        }
        else if (refusal != null)
        {
            out.add(new PlacementCheck.Row(Ui.State.BAD, refusal));
        }
        else
        {
            out.add(new PlacementCheck.Row(Ui.State.OK, "Chemin praticable"));
        }
        rows = out;
    }

    /** Whether what is set so far can be sent: two points, nothing the server would refuse. */
    static boolean valid()
    {
        return POINTS.size() >= 2 && colony != null && rows.stream().allMatch(row -> row.state() == Ui.State.OK);
    }

    // --- Price ---

    static long price()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null && minecraft.player.isCreative() ? 0 : BuildCosts.forPath(length);
    }

    /** What the player and the colony's treasury can pay together. */
    static long owned()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null)
        {
            return 0;
        }
        return Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory())) + ClientTreasury.of(colony);
    }

    // --- Order ---

    /**
     * Sends the points; the server charges the length and starts the works, and answers by chat.
     */
    static boolean send()
    {
        if (!valid() || colony == null)
        {
            return false;
        }
        final List<Integer> flat = new ArrayList<>();
        for (final BlockPos point : POINTS)
        {
            flat.add(point.getX());
            flat.add(point.getZ());
        }
        PacketDistributor.sendToServer(new HandPathPayload(colony.getID(), flat));
        final List<BlockPos> trace = List.copyOf(POINTS);
        CLICKS.clear();
        stamp = "";
        envoye = trace;
        envoyeA = Util.getMillis();
        return true;
    }

    /** The server refused the path just sent: its line comes back, unless another one was started meanwhile. */
    static void refuse()
    {
        if (!envoye.isEmpty() && POINTS.isEmpty() && Util.getMillis() - envoyeA < REPONSE_MS)
        {
            CLICKS.restore(envoye);
            stamp = "";
        }
        envoye = List.of();
    }

    // --- Drawing ---

    private static final float[] OK = {0.30f, 0.80f, 0.30f};
    private static final float[] SIDE = {0.60f, 0.90f, 0.50f};
    private static final float[] BAD = {0.95f, 0.25f, 0.20f};
    private static final float[] POST = {1.0f, 1.0f, 1.0f};
    private static final float[] LAST = {1.0f, 0.85f, 0.25f};

    static void render(final RenderLevelStageEvent event)
    {
        if (columns.isEmpty() && POINTS.isEmpty())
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
        for (final Column column : columns)
        {
            final float[] rgb = column.status() != HandPath.Status.OK ? BAD : column.centre() ? OK : SIDE;
            final float alpha = (column.centre() ? 0.55f : 0.32f) * (column.tentative() ? 0.6f : 1f);
            flat(out, matrix, column.x(), column.y(), column.z(), rgb, alpha);
        }
        for (int i = 0; i < POINTS.size() && i < pointHeights.length; i++)
        {
            final BlockPos point = POINTS.get(i);
            post(out, matrix, point.getX(), pointHeights[i], point.getZ(), i == POINTS.size() - 1 && CLICKS.open() ? LAST : POST);
        }
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    private static void flat(final VertexConsumer out, final Matrix4f m, final float x, final float y, final float z, final float[] rgb, final float a)
    {
        out.addVertex(m, x, y, z).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(m, x, y, z + 1).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(m, x + 1, y, z + 1).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(m, x + 1, y, z).setColor(rgb[0], rgb[1], rgb[2], a);
    }

    /**
     * A thin post standing on the point, so it reads from high above.
     */
    private static void post(final VertexConsumer out, final Matrix4f m, final float bx, final float y, final float bz, final float[] rgb)
    {
        final float x0 = bx + 0.35f;
        final float x1 = bx + 0.65f;
        final float z0 = bz + 0.35f;
        final float z1 = bz + 0.65f;
        final float y1 = y + 1.6f;
        final float a = 0.9f;
        quad(out, m, rgb, a, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(out, m, rgb, a, x0, y, z0, x1, y, z0, x1, y1, z0, x0, y1, z0);
        quad(out, m, rgb, a, x1, y, z1, x0, y, z1, x0, y1, z1, x1, y1, z1);
        quad(out, m, rgb, a, x0, y, z1, x0, y, z0, x0, y1, z0, x0, y1, z1);
        quad(out, m, rgb, a, x1, y, z0, x1, y, z1, x1, y1, z1, x1, y1, z0);
    }

    private static void quad(final VertexConsumer out, final Matrix4f m, final float[] rgb, final float a, final float ax, final float ay, final float az,
      final float bx, final float by, final float bz, final float cx, final float cy, final float cz, final float dx, final float dy, final float dz)
    {
        out.addVertex(m, ax, ay, az).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(m, bx, by, bz).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(m, cx, cy, cz).setColor(rgb[0], rgb[1], rgb[2], a);
        out.addVertex(m, dx, dy, dz).setColor(rgb[0], rgb[1], rgb[2], a);
    }
}
