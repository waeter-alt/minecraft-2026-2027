// [claude-build] Le rendu du Roc des Souffles (client) : le modele dessine a 8 unites par bloc est agrandi x2, sans ombre (il vole haut
// au-dessus de la Couronne ; son ombre d'annonce du pique est faite de particules, cote serveur).
package fr.atelier.grappin;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class RocRendu extends MobRenderer<Roc, RocModele> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/roc.png");

    public RocRendu(EntityRendererProvider.Context contexte) {
        super(contexte, new RocModele(contexte.bakeLayer(RocModele.COUCHE)), 0.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(Roc roc) {
        return TEXTURE;
    }

    @Override
    protected void scale(Roc roc, PoseStack pose, float partialTick) {
        pose.scale(2.0F, 2.0F, 2.0F);                        // 1 unite du modele = 1/8 de bloc (1/16 par defaut)
    }
}
