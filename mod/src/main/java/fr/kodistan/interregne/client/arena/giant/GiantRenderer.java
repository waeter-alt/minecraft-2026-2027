package fr.kodistan.interregne.client.arena.giant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.giant.GiantAnimatable;
import fr.kodistan.interregne.network.ArenaGiantPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;

/**
 * Draws a player under the Rage as the giant (docs/oneshot/arenes-geant-conception.md, 4.1): the vanilla player is
 * cancelled at {@code RenderPlayerEvent.Pre} and this GeckoLib renderer draws the model instead, at the player's own
 * scale, without armour or held items. Outside the Rage nothing here runs past the first check.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GiantRenderer extends GeoReplacedEntityRenderer<AbstractClientPlayer, GiantAnimatable>
{
    /** Rebuilt with the other renderers at each resource reload. */
    @Nullable
    private static GiantRenderer instance;

    public GiantRenderer(final EntityRendererProvider.Context context)
    {
        super(context, new GiantModel(), GiantAnimatable.INSTANCE);
        addRenderLayer(new GiantGlowLayer(this));
    }

    @SubscribeEvent
    public static void onAddLayers(final EntityRenderersEvent.AddLayers event)
    {
        instance = new GiantRenderer(event.getContext());
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        GiantAnimatable.setState(GiantRenderer::state);
        GiantClientParts.addListener(GiantRenderer::onGiant);
    }

    private static GiantAnimatable.State state(final Entity entity)
    {
        final GiantClientParts.GiantView view = GiantClientParts.view(entity.getId());
        if (view == null)
        {
            return GiantAnimatable.State.NONE;
        }
        final long now = GiantClientParts.now();
        return new GiantAnimatable.State(view.charging(), view.slamAt >= 0 && now - view.slamAt < GiantAnimatable.SLAM_ANIM_TICKS,
          view.breathing());
    }

    /** A sweep plays its arm's animation, as the server drew it. Charge, strike and breath are states (GiantAnimatable). */
    private static void onGiant(final ArenaGiantPayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Entity entity = mc.level == null ? null : mc.level.getEntity(payload.entityId());
        if (entity != null && payload.kind() == ArenaGiantPayload.SWEEP)
        {
            GiantAnimatable.INSTANCE.triggerAnim(entity, GiantAnimatable.ACTION, GiantAnimatable.sweep(payload.side(), payload.variant()));
        }
    }

    @Override
    public ResourceLocation getTextureLocation(final AbstractClientPlayer player)
    {
        return player.getSkin().texture();
    }

    /** Lying (the forced swimming pose of a red hammer) or swimming: turned flat like the vanilla player. */
    @Override
    protected void applyRotations(final GiantAnimatable animatable, final PoseStack pose, final float ageInTicks, final float rotationYaw,
      final float partialTick, final float nativeScale)
    {
        super.applyRotations(animatable, pose, ageInTicks, rotationYaw, partialTick, nativeScale);
        final AbstractClientPlayer player = currentEntity;
        if (player == null || player.isFallFlying())
        {
            return;
        }
        final float swim = player.getSwimAmount(partialTick);
        if (swim > 0)
        {
            final float angle = player.isInWater() ? -90F - player.getXRot() : -90F;
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(swim, 0F, angle)));
            if (player.isVisuallySwimming())
            {
                pose.translate(0F, -1F, 0.3F);
            }
        }
    }

    /** The game bus side: the player swapped for the giant, and no hand in first person. */
    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Game
    {
        private Game()
        {
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void onRenderPlayer(final RenderPlayerEvent.Pre event)
        {
            final GiantRenderer renderer = instance;
            if (renderer == null || !(event.getEntity() instanceof AbstractClientPlayer player) || !GiantAnimatable.isGiant(player))
            {
                return;
            }
            final float partial = event.getPartialTick();
            final PoseStack pose = event.getPoseStack();
            final MultiBufferSource buffers = event.getMultiBufferSource();
            renderer.render(player, Mth.lerp(partial, player.yRotO, player.getYRot()), partial, pose, buffers, event.getPackedLight());
            event.setCanceled(true);
            // The vanilla renderer only posts it when not cancelled; the leader's crown hangs on it
            NeoForge.EVENT_BUS.post(new RenderPlayerEvent.Post(player, event.getRenderer(), partial, pose, buffers, event.getPackedLight()));
        }

        @SubscribeEvent
        public static void onRenderHand(final RenderHandEvent event)
        {
            if (GiantAnimatable.isGiant(Minecraft.getInstance().player))
            {
                event.setCanceled(true);
            }
        }
    }
}
