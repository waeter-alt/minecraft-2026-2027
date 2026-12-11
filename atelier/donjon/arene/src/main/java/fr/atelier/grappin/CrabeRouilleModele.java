// [claude-build] Modele anime du crabe de rouille (CrabeRouilleGeometrie / CrabeRouilleAnimations, depuis atelier/modeles/station/crabe_rouille.bbmodel) :
// il marche de cote (le corps tourne d'un quart de tour quand il avance), ses pinces battent au repos, la pince s'ajoute quand il frappe.
package fr.atelier.grappin;

import org.joml.Vector3f;

import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;

public class CrabeRouilleModele extends ModeleMonstreDonjon<CrabeRouille> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "crabe_rouille"), "main");
    private final Vector3f tampon = new Vector3f();

    public CrabeRouilleModele(ModelPart maillage) {
        super(maillage, "corps", CrabeRouilleGeometrie.LUEURS);
    }

    public static LayerDefinition creerCouche() {
        return CrabeRouilleGeometrie.creerCouche();
    }

    @Override
    public void setupAnim(CrabeRouille c, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        racine.getAllParts().forEach(ModelPart::resetPose);
        float marche = Math.min(limbSwingAmount * 2.5F, 1.0F);
        this.animateWalk(CrabeRouilleAnimations.MARCHER, limbSwing, limbSwingAmount, 2.0F, 2.5F);
        if (marche < 1.0F) {
            KeyframeAnimations.animate(this, CrabeRouilleAnimations.REPOS, (long) (ageInTicks * 50) % 2000, 1.0F - marche, tampon);
        }
        if (this.attackTime > 0) {
            poserA(CrabeRouilleAnimations.PINCER, this.attackTime * 0.5F);
        }
        racine.yRot += marche * ((float) Math.PI / 2F) * (this.attackTime > 0 ? 0F : 1F);
    }
}
