// [claude-build] Rendus de la sentinelle de racines et de l'archer d'ecorce : leur modele Blockbench et leur texture, sans objet tenu dessine
// (l'arc de racine fait partie du modele de l'archer).
package fr.atelier.grappin;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class MonstresDonjonRendu {
    private MonstresDonjonRendu() {
    }

    public static class Sentinelle extends MobRenderer<SentinelleRacines, SentinelleModele> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/sentinelle_racines.png");

        public Sentinelle(EntityRendererProvider.Context contexte) {
            super(contexte, new SentinelleModele(contexte.bakeLayer(SentinelleModele.COUCHE)), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(SentinelleRacines s) {
            return TEXTURE;
        }
    }

    public static class Archer extends MobRenderer<ArcherEcorce, ArcherModele> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/archer_ecorce.png");

        public Archer(EntityRendererProvider.Context contexte) {
            super(contexte, new ArcherModele(contexte.bakeLayer(ArcherModele.COUCHE)), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(ArcherEcorce a) {
            return TEXTURE;
        }
    }
}
