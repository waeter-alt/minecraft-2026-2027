// [claude-build] Modele anime du Precepteur (PrecepteurGeometrie / PrecepteurAnimations, depuis art/donjon_tuto/precepteur.bbmodel) :
// sa voile bat au repos, ses poings s'abattent (racines, remous), son bras se tend (rafale, changement de poste), il se redresse a son reveil.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;

public class PrecepteurModele extends ModeleMonstreDonjon<Precepteur> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "precepteur"), "main");

    public PrecepteurModele(ModelPart maillage) {
        super(maillage, PrecepteurGeometrie.TETE, PrecepteurGeometrie.LUEURS);
    }

    public static LayerDefinition creerCouche() {
        return PrecepteurGeometrie.creerCouche();
    }

    @Override
    public void setupAnim(Precepteur p, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        racine.getAllParts().forEach(ModelPart::resetPose);
        this.animate(p.repos, PrecepteurAnimations.REPOS, ageInTicks);
        this.animate(p.frappe, PrecepteurAnimations.FRAPPER, ageInTicks);
        this.animate(p.lance, PrecepteurAnimations.LANCER, ageInTicks);
        this.animate(p.reveil, PrecepteurAnimations.REVEIL, ageInTicks);
        regarder(p, netHeadYaw, headPitch);
    }
}
