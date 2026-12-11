// [claude-build] Modele anime du baigneur noye (BaigneurNoyeGeometrie / BaigneurNoyeAnimations, depuis atelier/modeles/station/baigneur_noye.bbmodel) :
// les bras toujours tendus devant lui ; a l'arret ils tanguent (repos), en marchant ils suivent le pas, et la frappe s'y ajoute.
package fr.atelier.grappin;

import org.joml.Vector3f;

import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;

public class BaigneurNoyeModele extends ModeleMonstreDonjon<BaigneurNoye> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "baigneur_noye"), "main");
    private final Vector3f tampon = new Vector3f();

    public BaigneurNoyeModele(ModelPart maillage) {
        super(maillage, BaigneurNoyeGeometrie.TETE, BaigneurNoyeGeometrie.LUEURS);
    }

    public static LayerDefinition creerCouche() {
        return BaigneurNoyeGeometrie.creerCouche();
    }

    @Override
    public void setupAnim(BaigneurNoye b, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        racine.getAllParts().forEach(ModelPart::resetPose);
        float marche = Math.min(limbSwingAmount * 2.5F, 1.0F);
        this.animateWalk(BaigneurNoyeAnimations.MARCHER, limbSwing, limbSwingAmount, 2.0F, 2.5F);
        if (marche < 1.0F) {
            KeyframeAnimations.animate(this, BaigneurNoyeAnimations.REPOS, (long) (ageInTicks * 50) % 2000, 1.0F - marche, tampon);
        }
        if (this.attackTime > 0) {
            poserA(BaigneurNoyeAnimations.FRAPPER, this.attackTime * 0.5F);
        }
        regarder(b, netHeadYaw, headPitch);
    }
}
