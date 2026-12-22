// [claude-build] Le rendu du Gardien des Racines (client) : le modele dessine a 4 unites par bloc est agrandi x4, sans ombre ; il s'eclaire quand un point faible est ouvert.
package fr.atelier.grappin;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public class GolemRendu extends MobRenderer<Golem, GolemModele> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/golem.png");

    private static final RenderType HALO = RenderType.eyes(TEXTURE);

    public GolemRendu(EntityRendererProvider.Context contexte) {
        super(contexte, new GolemModele(contexte.bakeLayer(GolemModele.COUCHE)), 0.0F);
        this.addLayer(new RenderLayer<>(this) {                 // le halo des points faibles, par-dessus le modele (GolemModele.renderHalo)
            @Override
            public void render(PoseStack pose, MultiBufferSource tampons, int lumiere, Golem boss, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                if (!boss.mort.isStarted()) {
                    this.getParentModel().renderHalo(pose, tampons.getBuffer(HALO), OverlayTexture.NO_OVERLAY, boss.pieceOuverte(), ageInTicks);
                }
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(Golem boss) {
        return TEXTURE;
    }

    @Override
    protected void scale(Golem boss, PoseStack pose, float partialTick) {
        pose.scale(4.0F * Golem.FACTEUR_LARGEUR, 4.0F, 4.0F * Golem.FACTEUR_LARGEUR);                       // le modele est dessine a 4 unites par bloc (1 unite = 1/16 de bloc par defaut)
    }

    @Override
    protected float getFlipDegrees(Golem boss) {
        return 0.0F;                                         // pas de renversement a la mort : un colosse de 40 blocs sortirait de la salle
    }

    @Override
    protected int getBlockLightLevel(Golem boss, BlockPos position) {
        return boss.pieceOuverte() >= 0 ? 15 : Math.max(8, super.getBlockLightLevel(boss, position));      // jamais noir : pendant l'emergence ses yeux sont dans la roche
    }
}
