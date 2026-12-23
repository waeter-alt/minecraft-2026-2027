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

    /** Le baigneur noye du Hall de la Station. */
    public static class Baigneur extends MobRenderer<BaigneurNoye, BaigneurNoyeModele> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/baigneur_noye.png");

        public Baigneur(EntityRendererProvider.Context contexte) {
            super(contexte, new BaigneurNoyeModele(contexte.bakeLayer(BaigneurNoyeModele.COUCHE)), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(BaigneurNoye b) {
            return TEXTURE;
        }
    }

    /** L'anguille des conduites du secteur A de la Station. */
    public static class AnguilleRendu extends MobRenderer<Anguille, AnguilleModele> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/anguille.png");

        public AnguilleRendu(EntityRendererProvider.Context contexte) {
            super(contexte, new AnguilleModele(contexte.bakeLayer(AnguilleModele.COUCHE)), 0.3F);
        }

        @Override
        public ResourceLocation getTextureLocation(Anguille a) {
            return TEXTURE;
        }
    }

    /** Le crabe de rouille de la halle haute de la Station. */
    public static class Crabe extends MobRenderer<CrabeRouille, CrabeRouilleModele> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/crabe_rouille.png");

        public Crabe(EntityRendererProvider.Context contexte) {
            super(contexte, new CrabeRouilleModele(contexte.bakeLayer(CrabeRouilleModele.COUCHE)), 0.6F);
        }

        @Override
        public ResourceLocation getTextureLocation(CrabeRouille c) {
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
    /** Le Mannequin d'armes, mini-boss du donjon TUTO. */
    public static class MannequinRendu extends MobRenderer<Mannequin, MannequinModele> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/mannequin_armes.png");

        public MannequinRendu(EntityRendererProvider.Context contexte) {
            super(contexte, new MannequinModele(contexte.bakeLayer(MannequinModele.COUCHE)), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(Mannequin m) {
            return TEXTURE;
        }
    }

    /** Le Precepteur, boss du donjon TUTO (3,6 blocs de haut). */
    public static class PrecepteurRendu extends MobRenderer<Precepteur, PrecepteurModele> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "textures/entity/precepteur.png");

        public PrecepteurRendu(EntityRendererProvider.Context contexte) {
            super(contexte, new PrecepteurModele(contexte.bakeLayer(PrecepteurModele.COUCHE)), 1.0F);
        }

        @Override
        public ResourceLocation getTextureLocation(Precepteur p) {
            return TEXTURE;
        }
    }
}
