package fr.kodistan.interregne.client.cite.editeur;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * What the NPC editor draws in the world: an outline on the NPC aimed at, another on the selected one, a label above each
 * (short key, "modifié" once edited), and at the pending
 * place a translucent ghost of it with its handles (red X, green Y, blue Z arrows at its feet, a yellow ring with a notch
 * for the way it faces). The ghost is a client-only copy, never added to the world.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class PnjGhostRenderer
{
    private static final int ALPHA = 110;

    @Nullable
    private static ShopkeeperEntity ghost;
    private static final MultiBufferSource.BufferSource TEXTE = MultiBufferSource.immediate(new ByteBufferBuilder(1536));

    private PnjGhostRenderer()
    {
    }

    /**
     * Passes everything through, with the alpha lowered: the model drawn as a ghost.
     */
    private record Faded(VertexConsumer inner) implements VertexConsumer
    {
        @Override
        public VertexConsumer addVertex(final float x, final float y, final float z)
        {
            inner.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(final int red, final int green, final int blue, final int alpha)
        {
            inner.setColor(red, green, blue, alpha * ALPHA / 255);
            return this;
        }

        @Override
        public VertexConsumer setUv(final float u, final float v)
        {
            inner.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(final int u, final int v)
        {
            inner.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(final int u, final int v)
        {
            inner.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(final float x, final float y, final float z)
        {
            inner.setNormal(x, y, z);
            return this;
        }
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (!PnjEditorMode.actif() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null)
        {
            return;
        }
        final ShopkeeperEntity sel = PnjEditorMode.selection();
        final ShopkeeperEntity hov = PnjEditorMode.survol();
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        final MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        final float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        if (sel != null)
        {
            drawGhost(mc, sel, pose, buffers, partial);
        }
        final VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        if (hov != null && hov != sel)
        {
            LevelRenderer.renderLineBox(pose, lines, hov.getBoundingBox().inflate(0.05), 1f, 1f, 1f, 0.9f);
        }
        if (sel != null)
        {
            LevelRenderer.renderLineBox(pose, lines, sel.getBoundingBox().inflate(0.05), 1f, 0.6f, 0.1f, 1f);
            final Vec3 at = PnjEditorMode.pending(sel);
            final AABB box = sel.getType().getDimensions().makeBoundingBox(at);
            LevelRenderer.renderLineBox(pose, lines, box, 0.4f, 0.9f, 1f, 0.8f);
            handles(pose.last(), lines, at, PnjEditorMode.pendingYaw());
        }
        buffers.endBatch(RenderType.lines());
        // Above the name the NPC already shows: its short key, and whether it was edited
        if (hov != null)
        {
            label(mc, pose, event.getCamera().rotation(), hov);
        }
        if (sel != null && sel != hov)
        {
            label(mc, pose, event.getCamera().rotation(), sel);
        }
        TEXTE.endBatch();
        pose.popPose();
    }

    private static void label(final Minecraft mc, final PoseStack pose, final Quaternionf camera, final ShopkeeperEntity keeper)
    {
        final String text = PnjEditorMode.cleCourte(keeper) + (keeper.edited() ? " · modifié" : "");
        pose.pushPose();
        pose.translate(keeper.getX(), keeper.getY() + keeper.getBbHeight() + 0.8, keeper.getZ());
        pose.mulPose(camera);
        pose.scale(0.025f, -0.025f, 0.025f);
        final float x = -mc.font.width(text) / 2f;
        final int background = (int) (mc.options.getBackgroundOpacity(0.25f) * 255f) << 24;
        mc.font.drawInBatch(text, x, 0, keeper.edited() ? 0xFFFFD27F : 0xFFFFFFFF, false, pose.last().pose(), TEXTE, Font.DisplayMode.SEE_THROUGH, background,
          LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void drawGhost(final Minecraft mc, final ShopkeeperEntity sel, final PoseStack pose, final MultiBufferSource.BufferSource buffers, final float partial)
    {
        if (ghost == null || ghost.level() != mc.level)
        {
            ghost = ShopEntities.VENDEUR.get().create(mc.level);
            if (ghost == null)
            {
                return;
            }
        }
        if (!ghost.vendor().equals(sel.vendor()))
        {
            ghost.setVendor(sel.vendor());
            ghost.setCustomName(null);
            ghost.setCustomNameVisible(false);
        }
        final Vec3 at = PnjEditorMode.pending(sel);
        final float yaw = PnjEditorMode.pendingYaw();
        ghost.setPos(at.x, at.y, at.z);
        ghost.setYRot(yaw);
        ghost.yRotO = yaw;
        ghost.yBodyRot = yaw;
        ghost.yBodyRotO = yaw;
        ghost.yHeadRot = yaw;
        ghost.yHeadRotO = yaw;
        @SuppressWarnings("unchecked")
        final EntityRenderer<ShopkeeperEntity> renderer = (EntityRenderer<ShopkeeperEntity>) mc.getEntityRenderDispatcher().getRenderer(ghost);
        final ResourceLocation texture = renderer.getTextureLocation(ghost);
        final RenderType type = RenderType.entityTranslucent(texture);
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        renderer.render(ghost, yaw, partial, pose, rt -> new Faded(buffers.getBuffer(type)), LightTexture.FULL_BRIGHT);
        pose.popPose();
        buffers.endBatch(type);
    }

    private static void handles(final PoseStack.Pose last, final VertexConsumer out, final Vec3 at, final float yaw)
    {
        final float x = (float) at.x;
        final float y = (float) at.y + 0.02f;
        final float z = (float) at.z;
        line(last, out, x, y, z, x + 1.2f, y, z, 1f, 0.25f, 0.25f);
        line(last, out, x + 1.2f, y, z, x + 1.0f, y, z + 0.12f, 1f, 0.25f, 0.25f);
        line(last, out, x + 1.2f, y, z, x + 1.0f, y, z - 0.12f, 1f, 0.25f, 0.25f);
        line(last, out, x, y, z, x, y + 1.2f, z, 0.3f, 1f, 0.3f);
        line(last, out, x, y + 1.2f, z, x + 0.12f, y + 1.0f, z, 0.3f, 1f, 0.3f);
        line(last, out, x, y + 1.2f, z, x - 0.12f, y + 1.0f, z, 0.3f, 1f, 0.3f);
        line(last, out, x, y, z, x, y, z + 1.2f, 0.35f, 0.55f, 1f);
        line(last, out, x, y, z + 1.2f, x + 0.12f, y, z + 1.0f, 0.35f, 0.55f, 1f);
        line(last, out, x, y, z + 1.2f, x - 0.12f, y, z + 1.0f, 0.35f, 0.55f, 1f);
        final int segments = 32;
        final float r = 0.85f;
        for (int i = 0; i < segments; i++)
        {
            final double a0 = Math.PI * 2 * i / segments;
            final double a1 = Math.PI * 2 * (i + 1) / segments;
            line(last, out, x + r * (float) Math.cos(a0), y, z + r * (float) Math.sin(a0), x + r * (float) Math.cos(a1), y, z + r * (float) Math.sin(a1), 1f, 0.85f, 0.2f);
        }
        // Minecraft's yaw: 0 looks south (+z), 90 west (-x)
        final double rad = Math.toRadians(yaw);
        final float fx = (float) -Math.sin(rad);
        final float fz = (float) Math.cos(rad);
        line(last, out, x + fx * 0.6f, y, z + fz * 0.6f, x + fx * 1.15f, y, z + fz * 1.15f, 1f, 0.85f, 0.2f);
    }

    private static void line(final PoseStack.Pose last, final VertexConsumer out, final float x0, final float y0, final float z0, final float x1, final float y1, final float z1,
                             final float r, final float g, final float b)
    {
        final Matrix4f m = last.pose();
        float nx = x1 - x0;
        float ny = y1 - y0;
        float nz = z1 - z0;
        final float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 0)
        {
            nx /= len;
            ny /= len;
            nz /= len;
        }
        out.addVertex(m, x0, y0, z0).setColor(r, g, b, 1f).setNormal(last, nx, ny, nz);
        out.addVertex(m, x1, y1, z1).setColor(r, g, b, 1f).setNormal(last, nx, ny, nz);
    }
}
