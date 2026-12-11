// [claude-build] Modele anime de l'anguille des conduites (AnguilleGeometrie / AnguilleAnimations, depuis atelier/modeles/station/anguille.bbmodel) :
// elle ondule en nageant, guette a l'arret (la machoire bat), et la morsure s'y ajoute ; le corps pique ou remonte avec elle.
package fr.atelier.grappin;

import org.joml.Vector3f;

import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;

public class AnguilleModele extends ModeleMonstreDonjon<Anguille> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "anguille"), "main");
    private final Vector3f tampon = new Vector3f();

    public AnguilleModele(ModelPart maillage) {
        super(maillage, AnguilleGeometrie.TETE, AnguilleGeometrie.LUEURS);
    }

    public static LayerDefinition creerCouche() {
        return AnguilleGeometrie.creerCouche();
    }

    @Override
    public void setupAnim(Anguille a, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        racine.getAllParts().forEach(ModelPart::resetPose);
        float nage = Math.min(limbSwingAmount * 3.0F, 1.0F);
        KeyframeAnimations.animate(this, AnguilleAnimations.NAGER, (long) (ageInTicks * 50 * (1 + nage)) % 1000, Math.max(nage, 0.35F), tampon);
        if (nage < 1.0F) {
            KeyframeAnimations.animate(this, AnguilleAnimations.GUETTER, (long) (ageInTicks * 50) % 2000, 1.0F - nage, tampon);
        }
        if (this.attackTime > 0) {
            poserA(AnguilleAnimations.MORDRE, this.attackTime * 0.4F);
        }
        racine.xRot = headPitch * ((float) Math.PI / 180F);
    }
}
