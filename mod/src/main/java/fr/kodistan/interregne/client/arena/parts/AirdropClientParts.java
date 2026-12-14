package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAirdropParts;
import fr.kodistan.interregne.arena.ArenaAirdrops;
import fr.kodistan.interregne.arena.ArenaPlumeOptions;
import fr.kodistan.interregne.arena.block.PedestalBeam;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.client.arena.GimmickFx;
import fr.kodistan.interregne.network.ArenaCrateOpenedPayload;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Client side of the airdrops (T12): the crate's renderer (with the cracked floor of a chest that rises, retours 3), the
 * plume over the zone of a crate to come, and the reveal when the player opens one.
 */
public final class AirdropClientParts
{
    /** A zone under a crate to come, and the ticks its plume has left. */
    private static final class Mark
    {
        final ClientLevel level;
        final Vec3 at;
        final int color;
        int left;

        Mark(final ClientLevel level, final Vec3 at, final int color, final int left)
        {
            this.level = level;
            this.at = at;
            this.color = color;
            this.left = left;
        }
    }

    private static final List<Mark> MARKS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private AirdropClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerEntityRenderer(ArenaAirdropParts.CRATE.get(), CrateRenderer::new));
        modBus.addListener(EntityRenderersEvent.RegisterLayerDefinitions.class,
          event -> event.registerLayerDefinition(Fissure.LAYER, Fissure::layer));
        GimmickFx.register(ArenaAirdrops.FX_CHANNEL, AirdropClientParts::announced);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, AirdropClientParts::tick);
    }

    /**
     * The server opened a crate for this player, the item is already theirs: the one-second reveal, unless another
     * screen is open (an inventory, a menu): it is then skipped, never put over it.
     */
    public static void onOpened(final ArenaCrateOpenedPayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null)
        {
            return;
        }
        mc.setScreen(new AirdropRevealScreen(payload.reward(), payload.decoys(), Double.NaN));
    }

    private static void announced(final ArenaFxPayload payload)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level != null && ArenaAirdrops.FX_ANNOUNCE.equals(payload.kind()) && !payload.points().isEmpty())
        {
            MARKS.add(new Mark(level, payload.points().getFirst(), payload.color(), payload.ticks()));
        }
    }

    private static void tick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (MARKS.isEmpty() || mc.isPaused())
        {
            return;
        }
        for (final Iterator<Mark> marks = MARKS.iterator(); marks.hasNext(); )
        {
            final Mark mark = marks.next();
            if (mark.level != mc.level || --mark.left < 0)
            {
                marks.remove();
                continue;
            }
            for (int i = 0; i < 2; i++)
            {
                mark.level.addAlwaysVisibleParticle(new ArenaPlumeOptions(62 + RANDOM.nextInt(19), 1.2F + RANDOM.nextFloat() * 0.7F, mark.color),
                  true, mark.at.x + (RANDOM.nextDouble() - 0.5) * 0.5, mark.at.y + 0.3 + RANDOM.nextDouble() * 0.35,
                  mark.at.z + (RANDOM.nextDouble() - 0.5) * 0.5, 0, 0.3 + RANDOM.nextDouble() * 0.07, 0);
            }
        }
    }

    /**
     * The crate (Blockbench source art/arene/coffre_largage.bbmodel, GeckoLib): under its parachute while it comes down,
     * swaying; landed, the parachute is gone and the gem on the lid pulses, glowing ({@code _glowmask}) so that it is seen
     * from afar. The entity stays a plain one: GeckoLib draws it through the stand-in {@link Crate}. A chest of the ground
     * has no parachute: the floor cracks ({@link Fissure}) under a column of light cut at the ceiling, then it comes up
     * out of the floor, which hides what is still below.
     */
    public static final class CrateRenderer extends GeoReplacedEntityRenderer<ArenaCrateEntity, CrateRenderer.Crate>
    {
        /** How deep a chest starts: its whole height. */
        private static final float DEPTH = 1.4F;
        private static final int BEAM_HEIGHT = 40;
        private static final int BEAM_COLOR = 0xFFFF8AE4;

        private final ModelPart fissure;

        CrateRenderer(final EntityRendererProvider.Context context)
        {
            super(context, new Model(), new Crate());
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
            shadowRadius = 0.8F;
            fissure = context.bakeLayer(Fissure.LAYER);
        }

        @Override
        public void render(final ArenaCrateEntity crate, final float yaw, final float partialTick, final PoseStack pose,
          final MultiBufferSource buffers, final int light)
        {
            shadowRadius = crate.buried() ? 0F : 0.8F;
            if (!crate.fromGround())
            {
                super.render(crate, yaw, partialTick, pose, buffers, light);
                return;
            }
            cracks(crate, pose, light);
            if (crate.buried() || crate.rising())
            {
                pose.pushPose();
                pose.translate(-0.5, 0, -0.5);
                BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, 1F, crate.level().getGameTime(), 0,
                  PedestalBeam.height(crate.level(), crate.blockPosition(), BEAM_HEIGHT), BEAM_COLOR, 0.14F, 0.28F);
                pose.popPose();
            }
            if (crate.buried())
            {
                return;
            }
            pose.pushPose();
            if (crate.rising())
            {
                final float left = 1F - crate.risen(partialTick);
                pose.translate(0, -DEPTH * left * left, 0);
            }
            super.render(crate, yaw, partialTick, pose, buffers, light);
            pose.popPose();
        }

        /** Drawn outside the glow's outline: a cracked floor seen through the walls would only be noise. */
        private void cracks(final ArenaCrateEntity crate, final PoseStack pose, final int light)
        {
            final MultiBufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            pose.pushPose();
            pose.translate(0, 0.012, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-crate.getYRot()));
            pose.scale(-1F, -1F, 1F);
            pose.translate(0, -1.5F, 0);
            fissure.render(pose, buffers.getBuffer(RenderType.entityCutout(Fissure.TEXTURE)), light, OverlayTexture.NO_OVERLAY);
            fissure.render(pose, buffers.getBuffer(RenderType.eyes(Fissure.GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        @Override
        public void preRender(final PoseStack pose, final Crate animatable, final BakedGeoModel model, final MultiBufferSource buffers,
          final VertexConsumer buffer, final boolean isReRender, final float partialTick, final int light, final int overlay, final int colour)
        {
            final boolean chuteGone = currentEntity != null && (currentEntity.landed() || currentEntity.fromGround());
            model.getBone("parachute").ifPresent(bone -> bone.setHidden(chuteGone));
            super.preRender(pose, animatable, model, buffers, buffer, isReRender, partialTick, light, overlay, colour);
        }

        @Override
        public boolean shouldRender(final ArenaCrateEntity crate, final Frustum frustum, final double x, final double y, final double z)
        {
            // The hitbox is only the crate; the parachute opens 3 blocks above it, a buried chest's light goes far higher
            return crate.shouldRender(x, y, z)
              && frustum.isVisible(crate.getBoundingBox().expandTowards(0, crate.fromGround() ? BEAM_HEIGHT : 3.5, 0).inflate(1.4));
        }

        public static final class Crate implements GeoReplacedEntity
        {
            private static final RawAnimation FALL = RawAnimation.begin().thenLoop("animation.arena_crate.chute");
            private static final RawAnimation LANDED = RawAnimation.begin().thenLoop("animation.arena_crate.pose");
            private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

            @Override
            public EntityType<?> getReplacingEntityType()
            {
                return ArenaAirdropParts.CRATE.get();
            }

            @Override
            public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
            {
                controllers.add(new AnimationController<>(this, "etat", 3, state ->
                  state.setAndContinue(state.getData(DataTickets.ENTITY) instanceof ArenaCrateEntity crate && (crate.landed() || crate.fromGround())
                    ? LANDED : FALL)));
            }

            @Override
            public AnimatableInstanceCache getAnimatableInstanceCache()
            {
                return cache;
            }

            @Override
            public double getTick(final Object object)
            {
                return object instanceof ArenaCrateEntity crate ? crate.tickCount : 0;
            }
        }

        private static final class Model extends GeoModel<Crate>
        {
            private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "geo/entity/arena_crate.geo.json");
            private static final ResourceLocation TEXTURE =
              ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/arene/coffre_largage.png");
            private static final ResourceLocation ANIMATION =
              ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "animations/entity/arena_crate.animation.json");

            @Override
            public ResourceLocation getModelResource(final Crate animatable)
            {
                return GEO;
            }

            @Override
            public ResourceLocation getTextureResource(final Crate animatable)
            {
                return TEXTURE;
            }

            @Override
            public ResourceLocation getAnimationResource(final Crate animatable)
            {
                return ANIMATION;
            }
        }
    }

    /**
     * The floor broken open where a chest comes out (Blockbench source art/arene/fissure.bbmodel, Modded Entity): a flat
     * sheet of cracks 3 blocks wide, glowing at the heart, ringed by slabs of rubble pushed up.
     */
    private static final class Fissure
    {
        static final ModelLayerLocation LAYER =
          new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_fissure"), "main");
        static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/arene/fissure.png");
        static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/arene/fissure_glow.png");

        /** The export's rubble: turn (rad), pivot (px), tilt (rad), texture u, size x y z (px). */
        private static final float[][] RUBBLE = {
          {-0.0698F, -17, -0.4887F, 0, 7, 3, 6}, {-0.6981F, -20, -0.4538F, 32, 6, 4, 5}, {-1.4137F, -20, -0.6283F, 64, 8, 2, 5},
          {-2.0769F, -18, -0.4887F, 0, 7, 3, 6}, {-2.8623F, -18, -0.5236F, 32, 6, 4, 5}, {-3.5081F, -20, -0.576F, 64, 8, 2, 5},
          {-4.2761F, -20, -0.5585F, 0, 7, 3, 6}, {-4.9742F, -18, -0.4538F, 32, 6, 4, 5}, {-5.4803F, -22, -0.3665F, 64, 8, 2, 5}};

        static LayerDefinition layer()
        {
            final MeshDefinition mesh = new MeshDefinition();
            final PartDefinition root = mesh.getRoot().addOrReplaceChild("fissure", CubeListBuilder.create(), PartPose.offset(0, 24, 0));
            root.addOrReplaceChild("sol", CubeListBuilder.create().texOffs(0, 0).addBox(-24, -0.15F, -24, 48, 0, 48), PartPose.ZERO);
            for (int i = 0; i < RUBBLE.length; i++)
            {
                final float[] chunk = RUBBLE[i];
                root.addOrReplaceChild("eclat" + i, CubeListBuilder.create(), PartPose.rotation(0, chunk[0], 0))
                  .addOrReplaceChild("bord", CubeListBuilder.create().texOffs((int) chunk[3], 48)
                    .addBox(0, -chunk[5], -3, chunk[4], chunk[5], chunk[6]), PartPose.offsetAndRotation(chunk[1], 0, 0, 0, 0, chunk[2]));
            }
            return LayerDefinition.create(mesh, 192, 64);
        }
    }
}
