package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.arena.ArenaTrapParts;
import fr.kodistan.interregne.arena.ArenaTraps;
import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import fr.kodistan.interregne.client.arena.GimmickFx;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Client side of the traps and consoles: the console's light (a tint, green when ready, red while recharging) and the
 * trap volumes drawn in the world from the {@code piege} effects of {@link ArenaTraps}: a red box that flashes during
 * the signal, then a steadier box in the trap's colour while its effect runs. Called once from {@link ArenaClientParts}.
 */
public final class TrapClientParts
{
    public static final int READY = 0x3CE03C;
    public static final int RECHARGING = 0xE02828;

    private record Box(AABB box, int color, long until, boolean signal)
    {
    }

    private static final List<Box> BOXES = new CopyOnWriteArrayList<>();

    private TrapClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        modBus.addListener(RegisterColorHandlersEvent.Block.class, event -> event.register(
          (state, level, pos, tint) -> tint == 0 ? 0xFF000000 | (state.getValue(ArenaConsoleBlock.READY) ? READY : RECHARGING) : -1,
          ArenaTrapParts.CONSOLE.get()));
        modBus.addListener(RegisterColorHandlersEvent.Item.class, event -> event.register(
          (stack, tint) -> tint == 0 ? 0xFF000000 | READY : -1, ArenaTrapParts.CONSOLE_ITEM.get()));
        GimmickFx.register(ArenaTraps.CHANNEL, TrapClientParts::onFx);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, TrapClientParts::render);
    }

    /** A {@code signal} or {@code actif} effect: the volume (two corners) for {@code ticks}; the effect replaces the signal. */
    public static void onFx(final ArenaFxPayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || payload.points().size() < 2)
        {
            return;
        }
        final AABB box = new AABB(payload.points().get(0), payload.points().get(1));
        BOXES.removeIf(old -> old.box().equals(box));
        BOXES.add(new Box(box, payload.color(), mc.level.getGameTime() + payload.ticks(), "signal".equals(payload.kind())));
    }

    private static void render(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || BOXES.isEmpty())
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null)
        {
            BOXES.clear();
            return;
        }
        final long now = mc.level.getGameTime();
        BOXES.removeIf(box -> box.until() < now);
        if (BOXES.isEmpty())
        {
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        final Matrix4f matrix = pose.last().pose();
        final VertexConsumer fill = buffers.getBuffer(RenderType.debugQuads());
        for (final Box box : BOXES)
        {
            // The signal flashes (on 3 ticks, dimmer 3 ticks), never fully off: a capture always shows it
            final float pulse = box.signal() ? ((now / 3) % 2 == 0 ? 1.0F : 0.5F) : 0.7F;
            faces(fill, matrix, box.box().inflate(0.01), box.color(), (box.signal() ? 0.28F : 0.16F) * pulse);
        }
        buffers.endBatch(RenderType.debugQuads());
        final VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (final Box box : BOXES)
        {
            final float pulse = box.signal() ? ((now / 3) % 2 == 0 ? 1.0F : 0.5F) : 0.7F;
            final int c = box.color();
            LevelRenderer.renderLineBox(pose, lines, box.box().inflate(0.02), (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, pulse);
        }
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    private static void faces(final VertexConsumer out, final Matrix4f m, final AABB b, final int color, final float a)
    {
        final float r = (color >> 16 & 255) / 255F;
        final float g = (color >> 8 & 255) / 255F;
        final float bl = (color & 255) / 255F;
        final float x0 = (float) b.minX;
        final float y0 = (float) b.minY;
        final float z0 = (float) b.minZ;
        final float x1 = (float) b.maxX;
        final float y1 = (float) b.maxY;
        final float z1 = (float) b.maxZ;
        quad(out, m, r, g, bl, a, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(out, m, r, g, bl, a, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(out, m, r, g, bl, a, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(out, m, r, g, bl, a, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(out, m, r, g, bl, a, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(out, m, r, g, bl, a, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(final VertexConsumer out, final Matrix4f m, final float r, final float g, final float b, final float a, final float ax,
      final float ay, final float az, final float bx, final float by, final float bz, final float cx, final float cy, final float cz, final float dx,
      final float dy, final float dz)
    {
        out.addVertex(m, ax, ay, az).setColor(r, g, b, a);
        out.addVertex(m, bx, by, bz).setColor(r, g, b, a);
        out.addVertex(m, cx, cy, cz).setColor(r, g, b, a);
        out.addVertex(m, dx, dy, dz).setColor(r, g, b, a);
    }
}
