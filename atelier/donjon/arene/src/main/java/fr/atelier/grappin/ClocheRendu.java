// [claude-build] Dessin de la cloche de racine (modele ClocheGeometrie, animation ClocheAnimations, generes depuis cloche_racine.bbmodel) :
// posee selon la face et l'orientation du bloc comme le levier de racine ; elle se balance quand on la sonne, battant d'ambre allume.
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
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;

public class ClocheRendu implements BlockEntityRenderer<ClocheEntite> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "cloche_racine"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/cloche_racine.png");

    static class Modele extends HierarchicalModel<Entity> {
        private final ModelPart racine;
        final List<ModelPart> lueurs = new ArrayList<>();
        final List<ModelPart> toutes;

        Modele(ModelPart maillage) {
            this.racine = maillage.getChild("racine");
            for (String chemin : ClocheGeometrie.LUEURS) {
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

        void poser(ClocheEntite cloche, float age) {
            racine.getAllParts().forEach(ModelPart::resetPose);
            this.animate(cloche.sonner, ClocheAnimations.SONNER, age);
        }
    }

    private final Modele modele;

    public ClocheRendu(BlockEntityRendererProvider.Context contexte) {
        this.modele = new Modele(contexte.bakeLayer(COUCHE));
    }

    @Override
    public void render(ClocheEntite cloche, float partiel, PoseStack pose, MultiBufferSource tampons, int lumiere, int superposition) {
        BlockState etat = cloche.getBlockState();
        if (!(etat.getBlock() instanceof ClocheRacine) || cloche.getLevel() == null) {
            return;
        }
        boolean sonnee = etat.getValue(ButtonBlock.POWERED);
        int tick = (int) cloche.getLevel().getGameTime();
        cloche.suivre(sonnee, tick);
        modele.poser(cloche, tick + partiel);
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        Direction facing = etat.getValue(ButtonBlock.FACING);
        AttachFace face = etat.getValue(ButtonBlock.FACE);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        if (face == AttachFace.WALL) {
            pose.mulPose(Axis.XP.rotationDegrees(90));                // couchee contre le mur, le socle vers le mur
        } else if (face == AttachFace.CEILING) {
            pose.mulPose(Axis.XP.rotationDegrees(180));
        }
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
        modele.root().render(pose, tampon, sonnee ? LightTexture.FULL_BRIGHT : lumiere, OverlayTexture.NO_OVERLAY);   // le battant s'allume
        modele.toutes.forEach(p -> p.skipDraw = false);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(ClocheEntite cloche) {
        return new AABB(cloche.getBlockPos()).inflate(1.0);
    }
}
