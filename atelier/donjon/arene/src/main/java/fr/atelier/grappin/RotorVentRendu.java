// [claude-build] L'helice du moulinet (modele block/souffles/rotor_vent_helice, tire de atelier/scripts/souffles_blocs.py) : dessinee a part du
// baton pour tourner autour du moyeu (x = 8, y = 15, z = 6,5 pixels dans le modele nord), dans le sens ou les bouts rabattus suivent.
package fr.atelier.grappin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

public class RotorVentRendu implements BlockEntityRenderer<RotorVentEntite> {
    public static final ModelResourceLocation HELICE = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "block/souffles/rotor_vent_helice"));
    private static final float MOYEU_X = 8 / 16F;
    private static final float MOYEU_Y = 15 / 16F;
    private static final float MOYEU_Z = 6.5F / 16F;

    public RotorVentRendu(BlockEntityRendererProvider.Context contexte) {
    }

    @Override
    public void render(RotorVentEntite rotor, float partiel, PoseStack pose, MultiBufferSource tampons, int lumiere, int superposition) {
        BlockState etat = rotor.getBlockState();
        if (!(etat.getBlock() instanceof RotorVent) || rotor.getLevel() == null) {
            return;
        }
        rotor.mouvement.avancer(rotor.getLevel().getGameTime() + partiel, etat.getValue(RotorVent.TOURNE));
        BakedModel helice = Minecraft.getInstance().getModelManager().getModel(HELICE);
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        // Meme rotation que le blockstate (y = 0 au nord, 90 a l'est...) : toYRot donne 180 au nord, 270 a l'est.
        pose.mulPose(Axis.YP.rotationDegrees(-((etat.getValue(RotorVent.FACING).toYRot() + 180) % 360)));
        pose.translate(-0.5F, -0.5F, -0.5F);
        pose.translate(MOYEU_X, MOYEU_Y, MOYEU_Z);
        pose.mulPose(Axis.ZP.rotationDegrees(-rotor.mouvement.angle));
        pose.translate(-MOYEU_X, -MOYEU_Y, -MOYEU_Z);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), tampons.getBuffer(Sheets.cutoutBlockSheet()),
                etat, helice, 1.0F, 1.0F, 1.0F, lumiere, superposition, ModelData.EMPTY, RenderType.cutout());
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(RotorVentEntite rotor) {
        return new AABB(rotor.getBlockPos()).inflate(0.5);                      // les petales debordent du bloc
    }
}
