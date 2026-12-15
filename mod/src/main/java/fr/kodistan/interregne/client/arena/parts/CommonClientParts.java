package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.ArenaCommonParts;
import fr.kodistan.interregne.arena.ArenaStreakRewards;
import fr.kodistan.interregne.arena.entity.ArenaLifeShard;
import fr.kodistan.interregne.client.arena.BountyHud;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.EventBannerHud;
import fr.kodistan.interregne.client.arena.GimmickFx;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HitMarkerHud;
import fr.kodistan.interregne.client.arena.HudPart;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * Client side of the common items (mod/docs/arenes-gameplay.md, 5): the dead's heart's renderer, the leader's crown and
 * golden beam, the HUD parts (event banner, bounty, hit marker, series reward), and the {@code commun} effects
 * (series reward banner, « +PV » of a dead's heart). Called once from {@link ArenaClientParts}.
 */
public final class CommonClientParts
{
    private static final float BEAM_HEIGHT = 60F;
    private static final float BEAM_WIDTH = 0.32F;

    private CommonClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerEntityRenderer(ArenaCommonParts.LIFE_SHARD.get(), ShardRenderer::new));
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, CommonClientParts::crown);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, CommonClientParts::beam);

        GimmickHudLayer.add(new EventBannerHud());
        GimmickHudLayer.add(new BountyHud.Banner());
        GimmickHudLayer.add(new BountyHud.Arrow());
        GimmickHudLayer.add(new HitMarkerHud());
        GimmickHudLayer.add(new StreakRewardHud());
        GimmickHudLayer.addHitListener(HitMarkerHud::onHit);
        GimmickFx.register(ArenaStreakRewards.FX, CommonClientParts::onFx);
    }

    private static void onFx(final ArenaFxPayload payload)
    {
        if (payload.kind().startsWith("serie_"))
        {
            StreakRewardHud.show(payload.kind().substring("serie_".length()), Math.round(payload.strength()), payload.ticks());
        }
        else if (payload.kind().equals("eclat"))
        {
            HitMarkerHud.pop(Math.round(payload.strength()));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The leader's crown and beam

    private static void crown(final RenderPlayerEvent.Post event)
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        final Player player = event.getEntity();
        if (state == null || !state.bounty().present() || !state.bounty().player().equals(player.getUUID()) || player.isInvisible())
        {
            return;
        }
        final PoseStack pose = event.getPoseStack();
        final float time = player.tickCount + event.getPartialTick();
        pose.pushPose();
        pose.translate(0, player.getBbHeight() + 0.55 + Mth.sin(time / 8F) * 0.06, 0);
        pose.mulPose(Axis.YP.rotationDegrees(time * 3F));
        pose.scale(0.7F, 0.7F, 0.7F);
        Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(ArenaCommonParts.CROWN_ITEM.get()), ItemDisplayContext.FIXED,
          LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, event.getMultiBufferSource(), player.level(), 0);
        pose.popPose();
    }

    /** A gold column above the leader, additive like lightning (a shader pack treats it as such), seen from afar. */
    private static void beam(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !ClientArena.inArena())
        {
            return;
        }
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        final Minecraft mc = Minecraft.getInstance();
        if (state == null || !state.bounty().present() || mc.player == null || mc.player.getUUID().equals(state.bounty().player()))
        {
            return;
        }
        final Player leader = mc.level == null ? null : mc.level.getPlayerByUUID(state.bounty().player());
        if (leader != null && leader.isInvisible())
        {
            return;
        }
        final float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        final Vec3 at = leader != null ? leader.getPosition(partial) : state.bounty().pos();
        final Vec3 cam = event.getCamera().getPosition();
        final float x = (float) (at.x - cam.x);
        final float y = (float) (at.y + 2.3 - cam.y);
        final float z = (float) (at.z - cam.z);
        final float pulse = 0.7F + 0.3F * Mth.sin((System.currentTimeMillis() % 100_000L) / 180F);
        final Matrix4f m = event.getPoseStack().last().pose();
        final MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        final VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        for (int side = 0; side < 4; side++)
        {
            final float a0 = side * Mth.HALF_PI + Mth.PI / 4F;
            final float a1 = a0 + Mth.HALF_PI;
            final float x0 = x + Mth.cos(a0) * BEAM_WIDTH;
            final float z0 = z + Mth.sin(a0) * BEAM_WIDTH;
            final float x1 = x + Mth.cos(a1) * BEAM_WIDTH;
            final float z1 = z + Mth.sin(a1) * BEAM_WIDTH;
            final float bottom = 0.55F * pulse;
            // Both faces: seen from inside the column too
            quad(out, m, x0, z0, x1, z1, y, y + BEAM_HEIGHT, bottom);
            quad(out, m, x1, z1, x0, z0, y, y + BEAM_HEIGHT, bottom);
        }
        buffers.endBatch(RenderType.lightning());
    }

    private static void quad(final VertexConsumer out, final Matrix4f m, final float x0, final float z0, final float x1, final float z1,
      final float y0, final float y1, final float alpha)
    {
        out.addVertex(m, x0, y0, z0).setColor(1F, 0.78F, 0.25F, alpha);
        out.addVertex(m, x1, y0, z1).setColor(1F, 0.78F, 0.25F, alpha);
        out.addVertex(m, x1, y1, z1).setColor(1F, 0.85F, 0.4F, 0F);
        out.addVertex(m, x0, y1, z0).setColor(1F, 0.85F, 0.4F, 0F);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The heart of the dead

    /** A victim's heart: the red heart model, floating, swaying and full bright, so it reads in the dark arenas. */
    static final class ShardRenderer extends EntityRenderer<ArenaLifeShard>
    {
        ShardRenderer(final EntityRendererProvider.Context context)
        {
            super(context);
            shadowRadius = 0.15F;
        }

        @Override
        public void render(final ArenaLifeShard shard, final float yaw, final float partial, final PoseStack pose, final MultiBufferSource buffers,
          final int light)
        {
            final float time = shard.tickCount + partial;
            pose.pushPose();
            pose.translate(0, 0.15 + Mth.sin(time / 6F) * 0.08, 0);
            // Facing the camera and only swaying: seen edge on, a turning heart read as one more crystal
            pose.mulPose(Axis.YP.rotationDegrees(180F - entityRenderDispatcher.camera.getYRot() + Mth.sin(time / 8F) * 30F));
            final float pulse = 0.85F + 0.15F * Mth.sin(time / 3F);
            pose.scale(1.1F * pulse, 1.1F * pulse, 1.1F * pulse);
            Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(ArenaCommonParts.HEART_ITEM.get()), ItemDisplayContext.GROUND,
              LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, shard.level(), shard.getId());
            pose.popPose();
            super.render(shard, yaw, partial, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(final ArenaLifeShard shard)
        {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The series reward banner

    /**
     * « Série de 5 : compétences rechargées », a small gold plate for the player alone, under the big announcement of the kill
     * that earned it (the top centre is full of the event and the objectives when the fight is on).
     */
    public static final class StreakRewardHud implements HudPart
    {
        private static String reward = "";
        private static int streak;
        private static long shownAt;
        private static long shownMs;
        private static boolean frozen;

        static void show(final String what, final int series, final int ticks)
        {
            reward = what;
            streak = series;
            shownAt = System.currentTimeMillis();
            shownMs = ticks * 50L;
            frozen = false;
        }

        /** UiShot: held still. */
        public static void demo(final String what, final int series)
        {
            show(what, series, 60);
            frozen = true;
        }

        @Override
        public Anchor anchor()
        {
            return Anchor.UNDER_CENTRE;
        }

        @Override
        public int order()
        {
            return 30;
        }

        @Override
        public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
        {
            final long age = frozen ? 300 : System.currentTimeMillis() - shownAt;
            if (reward.isEmpty() || age > shownMs)
            {
                return 0;
            }
            final Minecraft mc = Minecraft.getInstance();
            final Font font = mc.font;
            final String text = Component.translatableWithFallback("interregne.arena.streak.reward." + reward, "Série de %s", streak).getString();
            final float scale = scaleOf(mc);
            final int tw = font.width(text);
            final int width = tw + 12;
            final float fit = Math.min(scale, graphics.guiWidth() * 0.44F / width);
            // Pops in, then fades out over its last half second
            final float in = Math.min(1F, age / 150F);
            final float out = Math.min(1F, (shownMs - age) / 500F);
            final int alpha = Mth.clamp((int) (255 * Math.min(in, out)), 0, 255);
            if (alpha < 8)
            {
                return 0;
            }
            if (GimmickHudLayer.measuring())
            {
                return Math.round(15 * fit);
            }
            graphics.pose().pushPose();
            graphics.pose().translate(graphics.guiWidth() / 2F, y, 0);
            final float pop = fit * (1F + 0.25F * (1F - in));
            graphics.pose().scale(pop, pop, 1);
            final int x0 = -width / 2;
            graphics.fill(x0 - 1, -1, x0 + width + 1, 13, (alpha << 24));
            graphics.fill(x0, 0, x0 + width, 12, ((alpha * 200 / 255) << 24) | 0x3A2606);
            graphics.fill(x0, 11, x0 + width, 12, (alpha << 24) | 0xFFC940);
            graphics.drawString(font, text, -tw / 2, 2, (alpha << 24) | 0xFFE9A6, true);
            graphics.pose().popPose();
            GimmickHudLayer.span(graphics.guiWidth() / 2F - (width / 2F + 1) * pop, graphics.guiWidth() / 2F + (width / 2F + 1) * pop);
            return Math.round(15 * fit);
        }

        private static float scaleOf(final Minecraft mc)
        {
            final double guiScale = mc.getWindow().getGuiScale();
            return guiScale > 2 ? (float) (1.95 / guiScale) : 1F;
        }
    }
}
