// Genere par atelier/scripts/bbmodel_vers_java.py depuis art/donjon_tuto/precepteur.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class PrecepteurGeometrie {
    private PrecepteurGeometrie() {
    }

    public static final String[] LUEURS = {
        "corps/lueur_coeur_0",
        "corps/tete/lueur_oeil_v_1",
        "corps/tete/lueur_oeil_c_2",
        "corps/tete/lueur_oeil_a_3",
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
        PartDefinition p1 = p0.addOrReplaceChild("jambe_g", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, 0.0F, -3.0F, 6.0F, 12.0F, 6.0F).texOffs(24, 0).addBox(-3.0F, 12.0F, -3.0F, 6.0F, 9.0F, 6.0F).texOffs(48, 0).addBox(-3.0F, 21.0F, -6.0F, 7.0F, 3.0F, 9.0F).texOffs(80, 0).addBox(-4.0F, 14.0F, -4.0F, 8.0F, 2.0F, 8.0F).texOffs(112, 0).addBox(-4.0F, 6.0F, -4.0F, 8.0F, 2.0F, 8.0F).texOffs(144, 0).addBox(-2.0F, 10.0F, -4.0F, 4.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(-5.0F, -24.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p2 = p0.addOrReplaceChild("jambe_d", CubeListBuilder.create().texOffs(154, 0).addBox(-3.0F, 0.0F, -3.0F, 6.0F, 12.0F, 6.0F).texOffs(178, 0).addBox(-3.0F, 12.0F, -3.0F, 6.0F, 9.0F, 6.0F).texOffs(202, 0).addBox(-4.0F, 21.0F, -6.0F, 7.0F, 3.0F, 9.0F).texOffs(0, 18).addBox(-4.0F, 14.0F, -4.0F, 8.0F, 2.0F, 8.0F).texOffs(32, 18).addBox(-4.0F, 6.0F, -4.0F, 8.0F, 2.0F, 8.0F).texOffs(64, 18).addBox(-2.0F, 10.0F, -4.0F, 4.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(5.0F, -24.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p3 = p0.addOrReplaceChild("corps", CubeListBuilder.create().texOffs(74, 18).addBox(-7.0F, -4.0F, -4.0F, 14.0F, 6.0F, 8.0F).texOffs(118, 18).addBox(-9.0F, -20.0F, -5.0F, 18.0F, 16.0F, 10.0F).texOffs(174, 18).addBox(-7.0F, -18.0F, -6.0F, 14.0F, 11.0F, 1.0F).texOffs(0, 44).addBox(-8.0F, -4.0F, -5.0F, 16.0F, 2.0F, 10.0F).texOffs(52, 44).addBox(-6.0F, -26.0F, 5.0F, 2.0F, 8.0F, 2.0F).texOffs(60, 44).addBox(4.0F, -24.0F, 5.0F, 2.0F, 6.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -26.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p3.addOrReplaceChild("lueur_coeur_0", CubeListBuilder.create().texOffs(204, 18).addBox(-2.0F, -15.0F, -7.0F, 4.0F, 4.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p4 = p3.addOrReplaceChild("voile", CubeListBuilder.create().texOffs(68, 44).addBox(-1.0F, -10.0F, 0.0F, 2.0F, 24.0F, 1.0F).texOffs(74, 44).addBox(-13.0F, -8.0F, 1.0F, 12.0F, 20.0F, 1.0F).texOffs(100, 44).addBox(1.0F, -8.0F, 1.0F, 12.0F, 20.0F, 1.0F).texOffs(126, 44).addBox(-14.0F, -9.0F, 0.0F, 28.0F, 1.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -18.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p5 = p3.addOrReplaceChild("tete", CubeListBuilder.create().texOffs(186, 44).addBox(-5.0F, -10.0F, -5.0F, 10.0F, 10.0F, 10.0F).texOffs(226, 44).addBox(-6.0F, -6.0F, -6.0F, 12.0F, 2.0F, 1.0F).texOffs(18, 69).addBox(-6.0F, -12.0F, -6.0F, 12.0F, 2.0F, 12.0F).texOffs(66, 69).addBox(-4.0F, -3.0F, -6.0F, 8.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -20.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p5.addOrReplaceChild("lueur_oeil_v_1", CubeListBuilder.create().texOffs(0, 69).addBox(2.0F, -8.0F, -6.0F, 2.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p5.addOrReplaceChild("lueur_oeil_c_2", CubeListBuilder.create().texOffs(6, 69).addBox(-1.0F, -9.0F, -6.0F, 2.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p5.addOrReplaceChild("lueur_oeil_a_3", CubeListBuilder.create().texOffs(12, 69).addBox(-4.0F, -8.0F, -6.0F, 2.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p6 = p3.addOrReplaceChild("bras_g", CubeListBuilder.create().texOffs(84, 69).addBox(-3.0F, -3.0F, -4.0F, 6.0F, 7.0F, 8.0F).texOffs(112, 69).addBox(-2.0F, 4.0F, -2.0F, 4.0F, 14.0F, 4.0F).texOffs(128, 69).addBox(-3.0F, 2.0F, -1.0F, 1.0F, 14.0F, 2.0F).texOffs(134, 69).addBox(-3.0F, 18.0F, -3.0F, 6.0F, 6.0F, 6.0F).texOffs(158, 69).addBox(-3.0F, 17.0F, -3.0F, 6.0F, 2.0F, 6.0F),
                PartPose.offsetAndRotation(-12.0F, -18.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p7 = p3.addOrReplaceChild("bras_d", CubeListBuilder.create().texOffs(182, 69).addBox(-3.0F, -3.0F, -4.0F, 6.0F, 7.0F, 8.0F).texOffs(210, 69).addBox(-2.0F, 4.0F, -2.0F, 4.0F, 14.0F, 4.0F).texOffs(226, 69).addBox(3.0F, 2.0F, -1.0F, 1.0F, 14.0F, 2.0F).texOffs(232, 69).addBox(-3.0F, 18.0F, -3.0F, 6.0F, 6.0F, 6.0F).texOffs(0, 87).addBox(-3.0F, 17.0F, -3.0F, 6.0F, 2.0F, 6.0F),
                PartPose.offsetAndRotation(12.0F, -18.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 256, 128);
    }
}
