package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAirdropParts;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.network.ArenaCrateHoldPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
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
     * The crate (Blockbench source art/arene/coffre_largage.bbmodel, GeckoLib): under its parachute while it comes down,
     * swaying; landed, the parachute is gone and the gem on the lid pulses, glowing ({@code _glowmask}) so that it is seen
     * from afar. The entity stays a plain one: GeckoLib draws it through the stand-in {@link Crate}.
     */
    public static final class CrateRenderer extends GeoReplacedEntityRenderer<ArenaCrateEntity, CrateRenderer.Crate>
    {
        CrateRenderer(final EntityRendererProvider.Context context)
        {
            super(context, new Model(), new Crate());
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
            shadowRadius = 0.8F;
        }

        @Override
        public void preRender(final PoseStack pose, final Crate animatable, final BakedGeoModel model, final MultiBufferSource buffers,
          final VertexConsumer buffer, final boolean isReRender, final float partialTick, final int light, final int overlay, final int colour)
        {
            final boolean landed = currentEntity != null && currentEntity.landed();
            model.getBone("parachute").ifPresent(bone -> bone.setHidden(landed));
            super.preRender(pose, animatable, model, buffers, buffer, isReRender, partialTick, light, overlay, colour);
        }

        @Override
        public boolean shouldRender(final ArenaCrateEntity crate, final Frustum frustum, final double x, final double y, final double z)
        {
            // The hitbox is only the crate; the parachute opens 3 blocks above it
            return crate.shouldRender(x, y, z) && frustum.isVisible(crate.getBoundingBox().expandTowards(0, 3.5, 0).inflate(1.4));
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
                  state.setAndContinue(state.getData(DataTickets.ENTITY) instanceof ArenaCrateEntity crate && crate.landed() ? LANDED : FALL)));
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
}
