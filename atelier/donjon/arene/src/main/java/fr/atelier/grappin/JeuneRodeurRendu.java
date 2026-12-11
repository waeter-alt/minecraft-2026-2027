// [claude-build] Rendu du jeune rodeur : le modele Blockbench du Rodeur en deux fois plus petit, avec sa texture plus claire aux yeux verts
// (atelier/modeles/donjon/jeune_rodeur.bbmodel, ecrite par atelier/scripts/jeune_rodeur_3d.py).
package fr.atelier.grappin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class JeuneRodeurRendu extends MobRenderer<Rodeur, RodeurModele> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/jeune_rodeur.png");

    public JeuneRodeurRendu(EntityRendererProvider.Context contexte) {
        super(contexte, new RodeurModele(contexte.bakeLayer(RodeurModele.COUCHE)), 1.0F * JeuneRodeur.ECHELLE);
    }

    @Override
    protected void scale(Rodeur bete, PoseStack pile, float partialTick) {
        pile.scale(JeuneRodeur.ECHELLE, JeuneRodeur.ECHELLE, JeuneRodeur.ECHELLE);
    }

    @Override
    public ResourceLocation getTextureLocation(Rodeur bete) {
        return TEXTURE;
    }
}
