// [claude-build] Dessin du coffre des racines (modele CoffreRacinesGeometrie, animations CoffreRacinesAnimations, generes depuis
// atelier/modeles/donjon/coffre_racines.bbmodel) : tourne selon facing, couvercle qui s'ouvre ou se referme quand l'etat open change ;
// l'ambre du moraillon et celui du fond luisent dans le noir (comme le battant de la cloche).
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class CoffreRacinesRendu implements BlockEntityRenderer<CoffreRacinesEntite> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "coffre_racines"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/coffre_racines.png");

    static class Modele extends HierarchicalModel<Entity> {
        private final ModelPart racine;
        final List<ModelPart> lueurs = new ArrayList<>();
        final List<ModelPart> toutes;

        Modele(ModelPart maillage) {
            this.racine = maillage.getChild("racine");
            for (String chemin : CoffreRacinesGeometrie.LUEURS) {
                ModelPart p = racine;
                for (String nom : chemin.split("/")) {
                    p = p.getChild(nom);
                }
                lueurs.add(p);
            }
            this.toutes = racine.getAllParts().toList();
        }

        @Override
        public ModelPart root() {
            return racine;
        }

        @Override
        public void setupAnim(Entity entite, float a, float b, float c, float d, float e) {
        }

        void poser(CoffreRacinesEntite coffre, float age) {
            racine.getAllParts().forEach(ModelPart::resetPose);
            this.animate(coffre.ouvrir, CoffreRacinesAnimations.OUVRIR, age);
            this.animate(coffre.fermer, CoffreRacinesAnimations.FERMER, age);
        }
    }

    private final Modele modele;

    public CoffreRacinesRendu(BlockEntityRendererProvider.Context contexte) {
        this.modele = new Modele(contexte.bakeLayer(COUCHE));
    }

    @Override
    public void render(CoffreRacinesEntite coffre, float partiel, PoseStack pose, MultiBufferSource tampons, int lumiere, int superposition) {
        BlockState etat = coffre.getBlockState();
        if (!(etat.getBlock() instanceof CoffreRacinesBloc) || coffre.getLevel() == null) {
            return;
        }
        int tick = (int) coffre.getLevel().getGameTime();
        coffre.suivre(etat.getValue(CoffreRacinesBloc.OPEN), tick);
        modele.poser(coffre, tick + partiel);
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-etat.getValue(CoffreRacinesBloc.FACING).toYRot()));    // le moraillon (+z du modele) vers facing
        pose.translate(0F, -0.5F, 0F);
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        var tampon = tampons.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        modele.lueurs.forEach(p -> p.visible = false);
        modele.root().render(pose, tampon, lumiere, OverlayTexture.NO_OVERLAY);
        modele.lueurs.forEach(p -> p.visible = true);
        for (ModelPart p : modele.toutes) {
            p.skipDraw = !modele.lueurs.contains(p);
        }
        modele.root().render(pose, tampon, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        modele.toutes.forEach(p -> p.skipDraw = false);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(CoffreRacinesEntite coffre) {
        return new AABB(coffre.getBlockPos()).inflate(1.0);                // le couvercle ouvert depasse derriere
    }
}
