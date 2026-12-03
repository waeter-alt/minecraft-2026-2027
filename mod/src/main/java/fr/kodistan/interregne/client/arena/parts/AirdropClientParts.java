package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAirdropParts;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.network.ArenaCrateHoldPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client side of the airdrops (T12): the crate's renderer, and the hold packets sent every 5 ticks while the use key
 * is down on a crate (the server stops the opening without one for 10 ticks).
 */
public final class AirdropClientParts
{
    private static final int HOLD_EVERY = 5;
    private static int heldTicks;

    private AirdropClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerEntityRenderer(ArenaAirdropParts.CRATE.get(), CrateRenderer::new));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick()
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !ClientArena.inArena() || !mc.options.keyUse.isDown()
          || !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof ArenaCrateEntity crate))
        {
            heldTicks = 0;
            return;
        }
        if (heldTicks++ % HOLD_EVERY == 0)
        {
            PacketDistributor.sendToServer(new ArenaCrateHoldPayload(crate.getId()));
        }
    }

    /**
     * Provisional look (mod/docs/mode-pvp.md, 5.7): the vanilla chest geometry, one and a half times its size, closed,
     * painted with our own texture (mod/tools/gen_coffre_largage_texture.py). The Blockbench model replaces this renderer,
     * not the entity.
     */
    static final class CrateRenderer extends EntityRenderer<ArenaCrateEntity>
    {
        private static final float SCALE = 1.5F;
        private static final ResourceLocation TEXTURE =
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/arene/coffre_largage.png");
        private final ModelPart bottom;
        private final ModelPart lid;
        private final ModelPart lock;

        CrateRenderer(final EntityRendererProvider.Context context)
        {
            super(context);
            final ModelPart root = context.bakeLayer(ModelLayers.CHEST);
            bottom = root.getChild("bottom");
            lid = root.getChild("lid");
            lock = root.getChild("lock");
            shadowRadius = 0.8F;
        }

        @Override
        public void render(final ArenaCrateEntity crate, final float yaw, final float partialTick, final PoseStack pose,
                           final MultiBufferSource buffers, final int light)
        {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-crate.getYRot()));
            pose.scale(SCALE, SCALE, SCALE);
            pose.translate(-0.5, 0, -0.5);
            final VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(TEXTURE));
            lid.xRot = 0;
            lock.xRot = 0;
            bottom.render(pose, consumer, light, OverlayTexture.NO_OVERLAY);
            lid.render(pose, consumer, light, OverlayTexture.NO_OVERLAY);
            lock.render(pose, consumer, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(crate, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(final ArenaCrateEntity crate)
        {
            return TEXTURE;
        }
    }
}
