// [claude-build] Le modele du Roc des Souffles (client) : un modele en os, genere depuis atelier/modeles/roc/roc.bbmodel (RocGeometrie,
// RocAnimations : atelier/scripts/bbmodel_vers_java.py). Pour retoucher sa forme ou ses animations : Blockbench, puis relancer
// bbmodel_vers_java.py. Ici, seulement ce que Blockbench ne sait pas faire : choisir l'animation selon son etat, et ses yeux toujours
// lumineux.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;

public class RocModele extends HierarchicalModel<Roc> {
    public static final ModelLayerLocation COUCHE = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Grappin.MODID, "roc"), "main");

    // La racine du maillage, pas l'os « corps » : animate() cherche chaque os parmi les enfants de root(), et les animations bougent
    // aussi « corps ».
    private final ModelPart maillage;
    private final ModelPart corps;
    private final List<ModelPart> lueurs = new ArrayList<>();
    private final List<ModelPart> toutes;

    public RocModele(ModelPart maillage) {
        this.maillage = maillage;
        this.corps = maillage.getChild("corps");
        for (String chemin : RocGeometrie.LUEURS) {
            lueurs.add(os(chemin));
        }
        this.toutes = maillage.getAllParts().toList();
    }

    public static LayerDefinition creerCouche() {
        return RocGeometrie.creerCouche();
    }

    /** Une partie par son chemin depuis l'os « corps », par exemple « cou/tete ». */
    final ModelPart os(String chemin) {
        ModelPart p = corps;
        for (String nom : chemin.split("/")) {
            p = p.getChild(nom);
        }
        return p;
    }

    @Override
    public ModelPart root() {
        return maillage;
    }

    @Override
    public void setupAnim(Roc roc, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        maillage.getAllParts().forEach(ModelPart::resetPose);
        this.animate(roc.vol, RocAnimations.VOL, ageInTicks);
        this.animate(roc.plane, RocAnimations.PLANE, ageInTicks);
        this.animate(roc.pique, RocAnimations.PIQUE, ageInTicks);
        this.animate(roc.rafale, RocAnimations.RAFALE, ageInTicks);
        this.animate(roc.perche, RocAnimations.PERCHE, ageInTicks);
        this.animate(roc.battement, RocAnimations.BATTEMENT, ageInTicks);
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer tampon, int lumiere, int superposition, int couleur) {
        lueurs.forEach(p -> p.visible = false);
        maillage.render(pose, tampon, lumiere, superposition, couleur);                    // le plumage, eclaire normalement
        lueurs.forEach(p -> p.visible = true);
        for (ModelPart p : toutes) {                                                       // puis seulement les yeux, toujours lumineux : les os
            p.skipDraw = !lueurs.contains(p);                                              // restent dessines (sans leurs cubes) pour placer leurs enfants
        }
        maillage.render(pose, tampon, LightTexture.FULL_BRIGHT, superposition, couleur);
        toutes.forEach(p -> p.skipDraw = false);
    }
}
