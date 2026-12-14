package fr.kodistan.interregne.client.arena.parts;

import com.minecolonies.core.event.ClientRegistryHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.ArenaMannequins;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * Client side of the training dummy: drawn as a MineColonies citizen (its model layer and texture, driven by a plain
 * humanoid model as the caravan's people are), and the two colours of its egg.
 */
public final class MannequinClientParts
{
    private static final ResourceLocation TEXTURE =
      ResourceLocation.fromNamespaceAndPath("minecolonies", "textures/entity/citizen/medieval/citizenmale2_a.png");
    /** Linen and leather, the citizen's own colours. */
    private static final int EGG_BASE = FastColor.ARGB32.opaque(0xD8C39A);
    private static final int EGG_SPOTS = FastColor.ARGB32.opaque(0x7A4E2D);

    private static final int HOSTILE_EGG_BASE = FastColor.ARGB32.opaque(0xB03A2E);

    private MannequinClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> {
              event.registerEntityRenderer(ArenaMannequins.MANNEQUIN.get(), Renderer::new);
              event.registerEntityRenderer(ArenaMannequins.HOSTILE.get(), Renderer::new);
          });
        modBus.addListener(RegisterColorHandlersEvent.Item.class,
          event -> {
              event.register((stack, layer) -> layer == 0 ? EGG_BASE : EGG_SPOTS, ArenaMannequins.EGG.get());
              event.register((stack, layer) -> layer == 0 ? HOSTILE_EGG_BASE : EGG_SPOTS, ArenaMannequins.HOSTILE_EGG.get());
          });
    }

    private static final class Renderer extends HumanoidMobRenderer<ArenaMannequin, HumanoidModel<ArenaMannequin>>
    {
        private Renderer(final EntityRendererProvider.Context context)
        {
            super(context, model(context), 0.5F);
        }

        private static HumanoidModel<ArenaMannequin> model(final EntityRendererProvider.Context context)
        {
            final ModelPart root = context.bakeLayer(ClientRegistryHandler.MALE_CITIZEN);
            // MineColonies' models carry hats and beards as children of the head, shown or hidden by its own animation code
            for (final String extra : new String[] {"SailorHat1", "FancyHat", "shortBeard"})
            {
                if (root.getChild("head").hasChild(extra))
                {
                    root.getChild("head").getChild(extra).visible = false;
                }
            }
            return new HumanoidModel<>(root);
        }

        /** Knocked down by a giant's hammer: flat on its front, as a swimming player is drawn. */
        @Override
        protected void setupRotations(final ArenaMannequin entity, final PoseStack poseStack, final float bob, final float yBodyRot,
                                      final float partialTick, final float scale)
        {
            super.setupRotations(entity, poseStack, bob, yBodyRot, partialTick, scale);
            if (entity.isLying())
            {
                poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
                poseStack.translate(0.0F, -1.0F, 0.3F);
            }
        }

        @Override
        public ResourceLocation getTextureLocation(final ArenaMannequin entity)
        {
            return TEXTURE;
        }
    }
}
