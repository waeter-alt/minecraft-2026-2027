// [claude-build] Dessin du coffre de la Station (modele CoffreStationGeometrie, animations CoffreStationAnimations, generes depuis
// atelier/modeles/station/coffre_station.bbmodel) : tourne selon facing, couvercle qui se leve ou retombe quand l'etat open du bloc change.
package fr.atelier.grappin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class CoffreStationRendu implements BlockEntityRenderer<CoffreStationEntite> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "coffre_station"), "main");

    /** Le modele anime, sans entite : on l'anime a la main depuis le rendu. */
    static class Modele extends HierarchicalModel<Entity> {
        private final ModelPart racine;

        Modele(ModelPart maillage) {
            this.racine = maillage.getChild("racine");
        }

        @Override
        public ModelPart root() {
            return racine;
        }

        @Override
        public void setupAnim(Entity entite, float a, float b, float c, float d, float e) {
        }

        void poser(CoffreStationEntite coffre, float age) {
            racine.getAllParts().forEach(ModelPart::resetPose);
            this.animate(coffre.ouvrir, CoffreStationAnimations.OUVRIR, age);
            this.animate(coffre.fermer, CoffreStationAnimations.FERMER, age);
        }
    }

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/coffre_station.png");

    private final Modele modele;

    public CoffreStationRendu(BlockEntityRendererProvider.Context contexte) {
        this.modele = new Modele(contexte.bakeLayer(COUCHE));
    }

    @Override
    public void render(CoffreStationEntite coffre, float partiel, PoseStack pose, MultiBufferSource tampons, int lumiere, int superposition) {
        BlockState etat = coffre.getBlockState();
        if (!(etat.getBlock() instanceof CoffreStationBloc) || coffre.getLevel() == null) {
            return;
        }
        int tick = (int) coffre.getLevel().getGameTime();
        coffre.suivre(etat.getValue(CoffreStationBloc.OPEN), tick);
        modele.poser(coffre, tick + partiel);
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-etat.getValue(CoffreStationBloc.FACING).toYRot()));    // l'avant (+z du modele) vers facing
        pose.translate(0F, -0.5F, 0F);
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        var tampon = tampons.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        modele.root().render(pose, tampon, lumiere, superposition);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(CoffreStationEntite coffre) {
        return new AABB(coffre.getBlockPos()).inflate(1);                         // le couvercle ouvert depasse en arriere
    }
}
