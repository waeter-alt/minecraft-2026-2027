// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/souffles/coffre_souffles.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class CoffreSoufflesGeometrie {
    private CoffreSoufflesGeometrie() {
    }

    public static final String[] LUEURS = {
        "couvercle/lueur_gemme_6",
    };
    public static final String[] ROUGES = {
    };
    public static final String[] MASQUES = {
    };
    public static final String[][] PETALES = {
    };
    public static final String TETE = "";

    public static LayerDefinition creerCouche() {
        MeshDefinition maillage = new MeshDefinition();
        PartDefinition p0 = maillage.getRoot().addOrReplaceChild("racine", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p1 = p0.addOrReplaceChild("caisse", CubeListBuilder.create().texOffs(48, 0).addBox(-7.5F, -1.5F, -7.5F, 15.0F, 1.5F, 15.0F).texOffs(88, 51).addBox(-5.5F, -10.0F, 6.0F, 11.0F, 8.5F, 1.0F).texOffs(0, 62).addBox(-5.5F, -10.0F, -7.0F, 11.0F, 8.5F, 1.0F).texOffs(0, 0).addBox(6.0F, -10.0F, -5.5F, 1.0F, 8.5F, 11.0F).texOffs(24, 0).addBox(-7.0F, -10.0F, -5.5F, 1.0F, 8.5F, 11.0F).texOffs(52, 37).addBox(-6.0F, -2.5F, -6.0F, 12.0F, 1.0F, 12.0F).texOffs(100, 37).addBox(5.5F, -10.0F, 5.5F, 2.0F, 8.5F, 2.0F).texOffs(108, 37).addBox(-7.5F, -10.0F, 5.5F, 2.0F, 8.5F, 2.0F).texOffs(116, 37).addBox(5.5F, -10.0F, -7.5F, 2.0F, 8.5F, 2.0F).texOffs(0, 51).addBox(-7.5F, -10.0F, -7.5F, 2.0F, 8.5F, 2.0F).texOffs(80, 62).addBox(-2.0F, -8.5F, 7.0F, 4.0F, 4.0F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p1.addOrReplaceChild("plume_g0_0", CubeListBuilder.create().texOffs(8, 51).addBox(-0.375F, -0.625F, -4.5F, 0.75F, 1.25F, 9.0F),
                PartPose.offsetAndRotation(7.375F, -7.875F, -0.5F, -0.392699F, 0.0F, 0.0F));
        p1.addOrReplaceChild("plume_g1_1", CubeListBuilder.create().texOffs(24, 62).addBox(-0.375F, -0.625F, -3.5F, 0.75F, 1.25F, 7.0F),
                PartPose.offsetAndRotation(7.375F, -6.375F, -0.5F, -0.392699F, 0.0F, 0.0F));
        p1.addOrReplaceChild("plume_g2_2", CubeListBuilder.create().texOffs(56, 62).addBox(-0.375F, -0.625F, -2.5F, 0.75F, 1.25F, 5.0F),
                PartPose.offsetAndRotation(7.375F, -4.875F, -0.5F, -0.392699F, 0.0F, 0.0F));
        p1.addOrReplaceChild("plume_d0_3", CubeListBuilder.create().texOffs(28, 51).addBox(-0.375F, -0.625F, -4.5F, 0.75F, 1.25F, 9.0F),
                PartPose.offsetAndRotation(-7.375F, -7.875F, -0.5F, -0.392699F, 0.0F, 0.0F));
        p1.addOrReplaceChild("plume_d1_4", CubeListBuilder.create().texOffs(40, 62).addBox(-0.375F, -0.625F, -3.5F, 0.75F, 1.25F, 7.0F),
                PartPose.offsetAndRotation(-7.375F, -6.375F, -0.5F, -0.392699F, 0.0F, 0.0F));
        p1.addOrReplaceChild("plume_d2_5", CubeListBuilder.create().texOffs(68, 62).addBox(-0.375F, -0.625F, -2.5F, 0.75F, 1.25F, 5.0F),
                PartPose.offsetAndRotation(-7.375F, -4.875F, -0.5F, -0.392699F, 0.0F, 0.0F));
        PartDefinition p2 = p0.addOrReplaceChild("couvercle", CubeListBuilder.create().texOffs(0, 20).addBox(-7.5F, -1.5F, 0.0F, 15.0F, 1.5F, 15.0F).texOffs(0, 37).addBox(-6.5F, -2.5F, 1.0F, 13.0F, 1.0F, 13.0F).texOffs(48, 51).addBox(-5.0F, -3.5F, 2.5F, 10.0F, 1.0F, 10.0F).texOffs(60, 20).addBox(3.5F, -2.75F, 0.0F, 1.0F, 1.25F, 15.0F).texOffs(92, 20).addBox(-4.5F, -2.75F, 0.0F, 1.0F, 1.25F, 15.0F),
                PartPose.offsetAndRotation(0.0F, -10.0F, -7.5F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_gemme_6", CubeListBuilder.create().texOffs(98, 62).addBox(-1.0F, -4.5F, 6.5F, 2.0F, 1.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p3 = p2.addOrReplaceChild("fermoir", CubeListBuilder.create().texOffs(90, 62).addBox(-1.5F, 0.0F, 0.0F, 3.0F, 3.0F, 0.75F).texOffs(106, 62).addBox(-0.5F, 1.25F, 0.75F, 1.0F, 1.0F, 0.5F),
                PartPose.offsetAndRotation(0.0F, -1.5F, 15.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 128, 128);
    }
}
