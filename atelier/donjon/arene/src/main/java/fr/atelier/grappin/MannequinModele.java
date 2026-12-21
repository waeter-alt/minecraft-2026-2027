// [claude-build] Modele anime du Mannequin d'armes (MannequinGeometrie / MannequinAnimations, depuis art/donjon_tuto/mannequin_armes.bbmodel) :
// il sautille sur son pieu quand il avance, se balance au repos, abat son epee de bois quand il frappe, se ramasse quand il bondit vers un refuge.
package fr.atelier.grappin;

import org.joml.Vector3f;

import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;

public class MannequinModele extends ModeleMonstreDonjon<Mannequin> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "mannequin_armes"), "main");
    private final Vector3f tampon = new Vector3f();

    public MannequinModele(ModelPart maillage) {
        super(maillage, MannequinGeometrie.TETE, MannequinGeometrie.LUEURS);
    }

    public static LayerDefinition creerCouche() {
        return MannequinGeometrie.creerCouche();
    }

    @Override
    public void setupAnim(Mannequin m, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        racine.getAllParts().forEach(ModelPart::resetPose);
        float marche = Math.min(limbSwingAmount * 2.5F, 1.0F);
        this.animateWalk(MannequinAnimations.MARCHER, limbSwing, limbSwingAmount, 2.0F, 2.5F);
        if (marche < 1.0F) {
            KeyframeAnimations.animate(this, MannequinAnimations.REPOS, (long) (ageInTicks * 50) % 2000, 1.0F - marche, tampon);
        }
        this.animate(m.bond, MannequinAnimations.BONDIR, ageInTicks);
        if (this.attackTime > 0) {
            poserA(MannequinAnimations.FRAPPER, this.attackTime * 0.6F);
        }
        regarder(m, netHeadYaw, headPitch);
    }
}
