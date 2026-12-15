package fr.kodistan.interregne.client.cite;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.jeux.AmpouleBlock;
import fr.kodistan.interregne.cite.jeux.AmpouleBlockEntity;
import fr.kodistan.interregne.cite.jeux.Ampoules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Draws the globe of a casino bulb over its socket: the lit model at full brightness, or the dark one in the world's
 * light, switching with the game time ({@link Ampoules}). Both globes are standalone models made in Blockbench,
 * {@code block/ampoule_casino_globe_allume} and {@code _eteint}, facing north like the kit. Default view distance (64):
 * past it the sign stays, only the lit globes go.
 */
public final class AmpouleRenderer implements BlockEntityRenderer<AmpouleBlockEntity>
{
    public static final ModelResourceLocation ALLUME = ModelResourceLocation.standalone(
      ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "block/ampoule_casino_globe_allume"));
    public static final ModelResourceLocation ETEINT = ModelResourceLocation.standalone(
      ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "block/ampoule_casino_globe_eteint"));

    public AmpouleRenderer(final BlockEntityRendererProvider.Context context)
    {
    }

    @Override
    public void render(final AmpouleBlockEntity bulb, final float partialTick, final PoseStack pose, final MultiBufferSource buffers, final int light,
      final int overlay)
    {
        if (bulb.getLevel() == null)
        {
            return;
        }
        final BlockState state = bulb.getBlockState();
        final boolean lit = Ampoules.allumee(bulb.getLevel().getGameTime(), state.getValue(AmpouleBlock.PHASE));
        final ModelManager models = Minecraft.getInstance().getModelManager();
        final BakedModel model = models.getModel(lit ? ALLUME : ETEINT);
        if (model == models.getMissingModel())
        {
            return;
        }
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-90 * Geant.quarterTurns(state.getValue(AmpouleBlock.FACING))));
        pose.translate(-0.5, -0.5, -0.5);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), state, model, 1F, 1F,
          1F, lit ? LightTexture.FULL_BRIGHT : light, overlay, ModelData.EMPTY, RenderType.cutout());
        pose.popPose();
    }
}
