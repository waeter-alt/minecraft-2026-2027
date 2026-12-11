// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/station/crabe_rouille.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class CrabeRouilleGeometrie {
    private CrabeRouilleGeometrie() {
    }

    public static final String[] LUEURS = {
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
        PartDefinition p1 = p0.addOrReplaceChild("corps", CubeListBuilder.create().texOffs(0, 0).addBox(-7.0F, -4.0F, -5.0F, 14.0F, 6.0F, 11.0F).texOffs(0, 17).addBox(-5.0F, -6.0F, -3.0F, 10.0F, 2.0F, 7.0F).texOffs(34, 17).addBox(1.5F, -7.0F, -5.5F, 1.0F, 3.0F, 1.0F).texOffs(38, 17).addBox(-2.5F, -7.0F, -5.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p2 = p1.addOrReplaceChild("pince_g", CubeListBuilder.create().texOffs(42, 17).addBox(-5.0F, -2.0F, -4.0F, 6.0F, 3.0F, 5.0F).texOffs(24, 26).addBox(-4.0F, 0.0F, -8.0F, 4.0F, 2.0F, 5.0F),
                PartPose.offsetAndRotation(-7.0F, 0.0F, -5.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p3 = p2.addOrReplaceChild("pince_g_doigt", CubeListBuilder.create().texOffs(0, 26).addBox(-3.0F, -2.0F, -6.0F, 6.0F, 2.0F, 6.0F),
                PartPose.offsetAndRotation(-2.0F, -2.0F, -3.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p4 = p1.addOrReplaceChild("pince_d", CubeListBuilder.create().texOffs(42, 26).addBox(-1.0F, -2.0F, -4.0F, 6.0F, 3.0F, 5.0F).texOffs(24, 34).addBox(0.0F, 0.0F, -8.0F, 4.0F, 2.0F, 5.0F),
                PartPose.offsetAndRotation(7.0F, 0.0F, -5.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p5 = p4.addOrReplaceChild("pince_d_doigt", CubeListBuilder.create().texOffs(0, 34).addBox(-3.0F, -2.0F, -6.0F, 6.0F, 2.0F, 6.0F),
                PartPose.offsetAndRotation(2.0F, -2.0F, -3.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p6 = p0.addOrReplaceChild("patte_g0", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-7.0F, -3.0F, -1.25F, 0.0F, 0.0F, 0.0F));
        p6.addOrReplaceChild("patte_g0_0", CubeListBuilder.create().texOffs(42, 34).addBox(-7.0F, 0.0F, 0.0F, 7.0F, 2.0F, 1.5F),
                PartPose.offsetAndRotation(0.0F, -1.0F, -0.75F, 0.0F, 0.0F, 0.785398F));
        PartDefinition p7 = p0.addOrReplaceChild("patte_g1", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-7.0F, -3.0F, 2.25F, 0.0F, 0.0F, 0.0F));
        p7.addOrReplaceChild("patte_g1_1", CubeListBuilder.create().texOffs(18, 42).addBox(-7.0F, 0.0F, 0.0F, 7.0F, 2.0F, 1.5F),
                PartPose.offsetAndRotation(0.0F, -1.0F, -0.75F, 0.0F, 0.0F, 0.785398F));
        PartDefinition p8 = p0.addOrReplaceChild("patte_g2", CubeListBuilder.create(),
                PartPose.offsetAndRotation(-7.0F, -3.0F, 5.25F, 0.0F, 0.0F, 0.0F));
        p8.addOrReplaceChild("patte_g2_2", CubeListBuilder.create().texOffs(0, 46).addBox(-7.0F, 0.0F, 0.0F, 7.0F, 2.0F, 1.5F),
                PartPose.offsetAndRotation(0.0F, -1.0F, -0.75F, 0.0F, 0.0F, 0.785398F));
        PartDefinition p9 = p0.addOrReplaceChild("patte_d0", CubeListBuilder.create(),
                PartPose.offsetAndRotation(7.0F, -3.0F, -1.25F, 0.0F, 0.0F, 0.0F));
        p9.addOrReplaceChild("patte_d0_3", CubeListBuilder.create().texOffs(0, 42).addBox(0.0F, 0.0F, 0.0F, 7.0F, 2.0F, 1.5F),
                PartPose.offsetAndRotation(0.0F, -1.0F, -0.75F, 0.0F, 0.0F, -0.785398F));
        PartDefinition p10 = p0.addOrReplaceChild("patte_d1", CubeListBuilder.create(),
                PartPose.offsetAndRotation(7.0F, -3.0F, 2.25F, 0.0F, 0.0F, 0.0F));
        p10.addOrReplaceChild("patte_d1_4", CubeListBuilder.create().texOffs(36, 42).addBox(0.0F, 0.0F, 0.0F, 7.0F, 2.0F, 1.5F),
                PartPose.offsetAndRotation(0.0F, -1.0F, -0.75F, 0.0F, 0.0F, -0.785398F));
        PartDefinition p11 = p0.addOrReplaceChild("patte_d2", CubeListBuilder.create(),
                PartPose.offsetAndRotation(7.0F, -3.0F, 5.25F, 0.0F, 0.0F, 0.0F));
        p11.addOrReplaceChild("patte_d2_5", CubeListBuilder.create().texOffs(18, 46).addBox(0.0F, 0.0F, 0.0F, 7.0F, 2.0F, 1.5F),
                PartPose.offsetAndRotation(0.0F, -1.0F, -0.75F, 0.0F, 0.0F, -0.785398F));
        return LayerDefinition.create(maillage, 64, 64);
    }
}
