// [claude-build] Modele anime de la sentinelle de racines (SentinelleGeometrie / SentinelleAnimations, depuis sentinelle_racines.bbmodel) :
// elle marche, et frappe des deux bras au rythme du coup porte (attackTime, comme le zombie).
package fr.atelier.grappin;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;

public class SentinelleModele extends ModeleMonstreDonjon<SentinelleRacines> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "sentinelle_racines"), "main");

    public SentinelleModele(ModelPart maillage) {
        super(maillage, SentinelleGeometrie.TETE, SentinelleGeometrie.LUEURS);
    }

    public static LayerDefinition creerCouche() {
        return SentinelleGeometrie.creerCouche();
    }

    @Override
    public void setupAnim(SentinelleRacines s, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        racine.getAllParts().forEach(ModelPart::resetPose);
        this.animateWalk(SentinelleAnimations.MARCHER, limbSwing, limbSwingAmount, 2.0F, 2.5F);
        if (this.attackTime > 0) {
            poserA(SentinelleAnimations.FRAPPER, this.attackTime * 0.5F);
        }
        regarder(s, netHeadYaw, headPitch);
    }
}
