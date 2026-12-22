// [claude-build] Dessin du coffre de la Tour des Souffles (modele CoffreSoufflesGeometrie, animations CoffreSoufflesAnimations, generes depuis
// atelier/modeles/souffles/coffre_souffles.bbmodel) : tourne selon facing, couvercle qui se leve ou retombe quand l'etat open du bloc change,
// et la gemme du faite (les parties lueur_ du modele) dessinee sans ombre, comme une lumiere de vent.
package fr.atelier.grappin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class CoffreSoufflesRendu implements BlockEntityRenderer<CoffreSoufflesEntite> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "coffre_souffles"),
            "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/coffre_souffles.png");

    /** Le modele anime, sans entite : on l'anime a la main depuis le rendu. */
    static class Modele extends HierarchicalModel<Entity> {
        private final ModelPart racine;
        /** Pour chaque lueur : ses ancetres sous la racine (dans l'ordre), puis elle-meme. */
        final List<List<ModelPart>> lueurs = new ArrayList<>();

        Modele(ModelPart maillage) {
            this.racine = maillage.getChild("racine");
            for (String chemin : CoffreSoufflesGeometrie.LUEURS) {
                List<ModelPart> suite = new ArrayList<>();
                ModelPart p = racine;
                for (String nom : chemin.split("/")) {
                    p = p.getChild(nom);
                    suite.add(p);
                }
                lueurs.add(suite);
            }
        }

        @Override
        public ModelPart root() {
            return racine;
        }

        @Override
        public void setupAnim(Entity entite, float a, float b, float c, float d, float e) {
        }

        void poser(CoffreSoufflesEntite coffre, float age) {
            racine.getAllParts().forEach(ModelPart::resetPose);
            this.animate(coffre.ouvrir, CoffreSoufflesAnimations.OUVRIR, age);
            this.animate(coffre.fermer, CoffreSoufflesAnimations.FERMER, age);
        }
    }

    private final Modele modele;

    public CoffreSoufflesRendu(BlockEntityRendererProvider.Context contexte) {
        this.modele = new Modele(contexte.bakeLayer(COUCHE));
    }

    @Override
    public void render(CoffreSoufflesEntite coffre, float partiel, PoseStack pose, MultiBufferSource tampons, int lumiere, int superposition) {
        BlockState etat = coffre.getBlockState();
        if (!(etat.getBlock() instanceof CoffreSouffles) || coffre.getLevel() == null) {
            return;
        }
        int tick = (int) coffre.getLevel().getGameTime();
        coffre.suivre(etat.getValue(CoffreSouffles.OPEN), tick);
        modele.poser(coffre, tick + partiel);
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-etat.getValue(CoffreSouffles.FACING).toYRot()));    // la facade (+z du modele) vers facing
        pose.translate(0F, -0.5F, 0F);
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer tampon = tampons.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        for (List<ModelPart> suite : modele.lueurs) {
            suite.get(suite.size() - 1).visible = false;
        }
        modele.root().render(pose, tampon, lumiere, superposition);
        for (List<ModelPart> suite : modele.lueurs) {                        // la gemme, a pleine lumiere, a sa place animee
            ModelPart lueur = suite.get(suite.size() - 1);
            lueur.visible = true;
            pose.pushPose();
            modele.root().translateAndRotate(pose);
            for (ModelPart ancetre : suite.subList(0, suite.size() - 1)) {
                ancetre.translateAndRotate(pose);
            }
            lueur.render(pose, tampon, LightTexture.FULL_BRIGHT, superposition);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(CoffreSoufflesEntite coffre) {
        return new AABB(coffre.getBlockPos()).inflate(0.5);                  // le couvercle leve depasse au-dessus du bloc
    }
}
