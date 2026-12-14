package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import fr.kodistan.interregne.arena.block.PedestalBeam;
import fr.kodistan.interregne.client.arena.parts.ItemClientParts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * A pedestal (mod/docs/mode-pvp.md, 5.1): its item floating and turning, a beam of its family's colour (the vanilla
 * beacon's beam; the families and their colours in ArenaPedestalDraw, gold for the golden pedestal), and while it comes
 * back a ring on its top that fills up. A bonus floats as its HUD icon. The beam ends under the first block above the
 * pedestal ({@link PedestalBeam}): a buried one does not show on the floor above. Kept apart from the block so that a
 * Blockbench model replaces this class alone.
 */
public class PedestalRenderer implements BlockEntityRenderer<ArenaPedestalBlockEntity>
{
    private static final float TOP = 6F / 16F + 0.01F;
    private static final int SEGMENTS = 40;
    private static final float RING_OUT = 0.42F;
    private static final float RING_IN = 0.30F;
    private static final float BEAM_FROM = 1.35F;
    private static final int BEAM_LENGTH = 12;
    private static final int GOLDEN_BEAM_LENGTH = 64;
    /** Ticks between two readings of the blocks above a pedestal. */
    private static final int BEAM_RECHECK = 20;

    private final ItemRenderer items;
    private final Map<ArenaPedestalBlockEntity, Ceiling> ceilings = new WeakHashMap<>();

    public PedestalRenderer(final BlockEntityRendererProvider.Context context)
    {
        this.items = context.getItemRenderer();
    }

    @Override
    public void render(final ArenaPedestalBlockEntity pedestal, final float partialTick, final PoseStack pose, final MultiBufferSource buffers,
      final int light, final int overlay)
    {
        final Level level = pedestal.getLevel();
        if (level == null)
        {
            return;
        }
        final long time = level.getGameTime();
        final float now = time + partialTick;
        if (pedestal.full())
        {
            final int color = 0xFF000000 | pedestal.color();
            // The beam starts above the floating item: from the block, it would hide a small one inside it
            final float length = Math.min(pedestal.golden() ? GOLDEN_BEAM_LENGTH : BEAM_LENGTH, ceiling(level, pedestal, time) - BEAM_FROM);
            if (length > 0)
            {
                final int whole = Mth.ceil(length);
                pose.pushPose();
                pose.translate(0, BEAM_FROM, 0);
                // The vanilla beam only has whole heights: squeezed to end right under the block
                pose.scale(1, length / whole, 1);
                BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, 1F, time, 0, whole, color, 0.08F, 0.14F);
                pose.popPose();
            }
            pose.pushPose();
            pose.translate(0.5, 0.75 + 0.08 * Math.sin(now / 10.0), 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(now * 3 % 360));
            floating(pedestal.display(), pose, buffers, level);
            pose.popPose();
        }
        else if (pedestal.total() > 0)
        {
            final long since = Math.max(0, time - pedestal.receivedAt());
            final float left = Math.max(0, pedestal.remaining() - since - partialTick);
            ring(pose, buffers, 1F - left / pedestal.total(), pedestal.color());
        }
    }

    /** How far above its block the beam may go, read again every {@link #BEAM_RECHECK} ticks. */
    private int ceiling(final Level level, final ArenaPedestalBlockEntity pedestal, final long time)
    {
        Ceiling known = ceilings.get(pedestal);
        if (known == null || time < known.readAt() || time - known.readAt() >= BEAM_RECHECK)
        {
            final int max = GOLDEN_BEAM_LENGTH + Mth.ceil(BEAM_FROM);
            known = new Ceiling(time, PedestalBeam.height(level, pedestal.getBlockPos(), max));
            ceilings.put(pedestal, known);
        }
        return known.height();
    }

    private void floating(final String display, final PoseStack pose, final MultiBufferSource buffers, final Level level)
    {
        if (display.startsWith("bonus:"))
        {
            icon(display.substring("bonus:".length()), pose, buffers);
            return;
        }
        final ResourceLocation id = ResourceLocation.tryParse(display);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id))
        {
            return;
        }
        pose.scale(1.4F, 1.4F, 1.4F);
        items.renderStatic(new ItemStack(BuiltInRegistries.ITEM.get(id)), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT,
          OverlayTexture.NO_OVERLAY, pose, buffers, level, 0);
    }

    /** A bonus: the same icon as in the HUD, on both faces. */
    private static void icon(final String type, final PoseStack pose, final MultiBufferSource buffers)
    {
        final TextureAtlasSprite sprite = Minecraft.getInstance().getMobEffectTextures().get(effect(type));
        final VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(sprite.atlasLocation()));
        final PoseStack.Pose last = pose.last();
        final float s = 0.3F;
        quad(consumer, last, -s, s, sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1(), 1);
        quad(consumer, last, s, -s, sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1(), -1);
    }

    private static void quad(final VertexConsumer consumer, final PoseStack.Pose last, final float left, final float right, final float u0,
      final float u1, final float v0, final float v1, final float facing)
    {
        final float size = Math.abs(right - left) / 2;
        consumer.addVertex(last, left, -size, 0).setColor(-1).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(last, 0, 0, facing);
        consumer.addVertex(last, right, -size, 0).setColor(-1).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(last, 0, 0, facing);
        consumer.addVertex(last, right, size, 0).setColor(-1).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(last, 0, 0, facing);
        consumer.addVertex(last, left, size, 0).setColor(-1).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(last, 0, 0, facing);
    }

    private static Holder<MobEffect> effect(final String type)
    {
        return ItemClientParts.bonusEffect(type);
    }

    /** The ring on the top: filled in the pedestal's colour up to {@code progress}, dark beyond. */
    private static void ring(final PoseStack pose, final MultiBufferSource buffers, final float progress, final int color)
    {
        final VertexConsumer consumer = buffers.getBuffer(RenderType.debugQuads());
        final Matrix4f matrix = pose.last().pose();
        final int filled = Math.round(Math.max(0, Math.min(1, progress)) * SEGMENTS);
        for (int i = 0; i < SEGMENTS; i++)
        {
            final double a0 = Math.PI * 2 * i / SEGMENTS - Math.PI / 2;
            final double a1 = Math.PI * 2 * (i + 1) / SEGMENTS - Math.PI / 2;
            final int argb = i < filled ? 0xE0000000 | color : 0x60202020;
            vertex(consumer, matrix, a0, RING_OUT, argb);
            vertex(consumer, matrix, a1, RING_OUT, argb);
            vertex(consumer, matrix, a1, RING_IN, argb);
            vertex(consumer, matrix, a0, RING_IN, argb);
        }
    }

    private static void vertex(final VertexConsumer consumer, final Matrix4f matrix, final double angle, final float radius, final int argb)
    {
        consumer.addVertex(matrix, 0.5F + (float) Math.cos(angle) * radius, TOP, 0.5F + (float) Math.sin(angle) * radius).setColor(argb);
    }

    private record Ceiling(long readAt, int height)
    {
    }

    @Override
    public boolean shouldRenderOffScreen(final ArenaPedestalBlockEntity pedestal)
    {
        return true;
    }

    @Override
    public int getViewDistance()
    {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(final ArenaPedestalBlockEntity pedestal)
    {
        return new AABB(pedestal.getBlockPos()).expandTowards(0, 64, 0);
    }
}
