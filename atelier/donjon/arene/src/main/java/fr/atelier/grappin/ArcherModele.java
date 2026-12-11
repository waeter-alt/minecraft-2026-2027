// [claude-build] Modele anime de l'archer d'ecorce (ArcherGeometrie / ArcherAnimations, depuis archer_ecorce.bbmodel) : il marche, et tend
// son arc tant qu'il a une cible (comme le squelette, qui leve son arc quand il est agressif).
package fr.atelier.grappin;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;

public class ArcherModele extends ModeleMonstreDonjon<ArcherEcorce> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "archer_ecorce"), "main");

    public ArcherModele(ModelPart maillage) {
        super(maillage, ArcherGeometrie.TETE, ArcherGeometrie.LUEURS);
    }

    public static LayerDefinition creerCouche() {
        return ArcherGeometrie.creerCouche();
    }

    @Override
    public void setupAnim(ArcherEcorce a, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        racine.getAllParts().forEach(ModelPart::resetPose);
        this.animateWalk(ArcherAnimations.MARCHER, limbSwing, limbSwingAmount, 2.0F, 2.5F);
        if (a.isAggressive()) {
            poserA(ArcherAnimations.TIRER, a.isUsingItem() ? Math.min(1.0F, a.getTicksUsingItem() / 20.0F) : 0.25F);
        }
        regarder(a, netHeadYaw, headPitch);
    }
}
