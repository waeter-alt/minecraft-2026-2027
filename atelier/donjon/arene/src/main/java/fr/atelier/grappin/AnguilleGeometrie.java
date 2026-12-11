// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/station/anguille.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class AnguilleGeometrie {
    private AnguilleGeometrie() {
    }

    public static final String[] LUEURS = {
        "corps/tete/lueur_oeil_g_0",
        "corps/tete/lueur_oeil_d_1",
    };
    public static final String[] ROUGES = {
    };
    public static final String[] MASQUES = {
    };
    public static final String[][] PETALES = {
    };
    public static final String TETE = "corps/tete";

    public static LayerDefinition creerCouche() {
        MeshDefinition maillage = new MeshDefinition();
        PartDefinition p0 = maillage.getRoot().addOrReplaceChild("racine", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p1 = p0.addOrReplaceChild("corps", CubeListBuilder.create().texOffs(44, 0).addBox(-2.25F, -2.25F, 0.0F, 4.5F, 4.5F, 6.0F).texOffs(66, 0).addBox(-1.95F, 2.25F, 0.0F, 3.9F, 0.4F, 6.0F).texOffs(16, 22).addBox(-0.3F, -3.45F, 3.0F, 0.6F, 1.4F, 3.0F),
                PartPose.offsetAndRotation(0.0F, -4.0F, -11.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p2 = p1.addOrReplaceChild("tete", CubeListBuilder.create().texOffs(0, 0).addBox(-2.5F, -2.5F, -7.0F, 5.0F, 5.0F, 7.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_oeil_g_0", CubeListBuilder.create().texOffs(120, 124).addBox(-2.6F, -1.5F, -5.2F, 1.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_oeil_d_1", CubeListBuilder.create().texOffs(120, 124).addBox(1.6F, -1.5F, -5.2F, 1.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p3 = p2.addOrReplaceChild("machoire", CubeListBuilder.create().texOffs(24, 0).addBox(-2.0F, 0.0F, -5.5F, 4.0F, 1.0F, 5.5F),
                PartPose.offsetAndRotation(0.0F, 2.5F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p4 = p1.addOrReplaceChild("seg1", CubeListBuilder.create().texOffs(86, 0).addBox(-2.0F, -2.0F, 0.0F, 4.0F, 4.0F, 6.0F).texOffs(106, 0).addBox(-1.7F, 2.0F, 0.0F, 3.4F, 0.4F, 6.0F).texOffs(16, 22).addBox(-0.3F, -3.05F, 0.0F, 0.6F, 1.25F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p5 = p4.addOrReplaceChild("seg2", CubeListBuilder.create().texOffs(0, 12).addBox(-1.8F, -1.8F, 0.0F, 3.6F, 3.6F, 6.0F).texOffs(20, 12).addBox(-1.5F, 1.8F, 0.0F, 3.0F, 0.4F, 6.0F).texOffs(16, 22).addBox(-0.3F, -2.7F, 0.0F, 0.6F, 1.1F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p6 = p5.addOrReplaceChild("seg3", CubeListBuilder.create().texOffs(38, 12).addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 6.0F).texOffs(56, 12).addBox(-1.2F, 1.5F, 0.0F, 2.4F, 0.4F, 6.0F).texOffs(16, 22).addBox(-0.3F, -2.25F, 0.0F, 0.6F, 0.95F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p7 = p6.addOrReplaceChild("seg4", CubeListBuilder.create().texOffs(74, 12).addBox(-1.2F, -1.2F, 0.0F, 2.4F, 2.4F, 6.0F).texOffs(92, 12).addBox(-0.9F, 1.2F, 0.0F, 1.8F, 0.4F, 6.0F).texOffs(16, 22).addBox(-0.3F, -1.8F, 0.0F, 0.6F, 0.8F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p8 = p7.addOrReplaceChild("seg5", CubeListBuilder.create().texOffs(108, 12).addBox(-0.9F, -0.9F, 0.0F, 1.8F, 1.8F, 6.0F).texOffs(0, 22).addBox(-0.6F, 0.9F, 0.0F, 1.2F, 0.4F, 6.0F).texOffs(16, 22).addBox(-0.3F, -1.35F, 0.0F, 0.6F, 0.65F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 128, 128);
    }
}
