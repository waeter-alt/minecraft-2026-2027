// Genere par atelier/scripts/bbmodel_vers_java.py depuis modeles/roc/roc.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class RocGeometrie {
    private RocGeometrie() {
    }

    public static final String[] LUEURS = {
        "cou/tete/lueur_oeil_g_0",
        "cou/tete/lueur_oeil_d_1",
    };
    public static final String[] ROUGES = {
    };
    public static final String[] MASQUES = {
    };
    public static final String[][] PETALES = {
    };
    public static final String TETE = "cou/tete";

    public static LayerDefinition creerCouche() {
        MeshDefinition maillage = new MeshDefinition();
        PartDefinition p0 = maillage.getRoot().addOrReplaceChild("corps", CubeListBuilder.create().texOffs(0, 0).addBox(-9.0F, -7.0F, -12.0F, 18.0F, 13.0F, 30.0F).texOffs(96, 0).addBox(-10.0F, -5.0F, -16.0F, 20.0F, 13.0F, 18.0F).texOffs(84, 87).addBox(-7.0F, -5.0F, 18.0F, 14.0F, 9.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p1 = p0.addOrReplaceChild("cou", CubeListBuilder.create().texOffs(80, 43).addBox(-6.5F, -6.0F, -9.0F, 13.0F, 11.0F, 11.0F),
                PartPose.offsetAndRotation(0.0F, -3.0F, -13.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p2 = p1.addOrReplaceChild("tete", CubeListBuilder.create().texOffs(128, 43).addBox(-6.0F, -6.0F, -10.0F, 12.0F, 11.0F, 11.0F).texOffs(0, 104).addBox(-6.5F, -7.0F, -10.5F, 13.0F, 3.0F, 5.0F),
                PartPose.offsetAndRotation(0.0F, -2.0F, -8.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_oeil_g_0", CubeListBuilder.create().texOffs(218, 104).addBox(-0.5F, -1.5F, -1.5F, 1.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(6.5F, -1.5F, -7.5F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_oeil_d_1", CubeListBuilder.create().texOffs(210, 104).addBox(-0.5F, -1.5F, -1.5F, 1.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(-6.5F, -1.5F, -7.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p3 = p2.addOrReplaceChild("bec", CubeListBuilder.create().texOffs(188, 87).addBox(-3.0F, -3.0F, -4.0F, 6.0F, 6.0F, 5.0F).texOffs(144, 104).addBox(-2.0F, -1.0F, -6.0F, 4.0F, 5.0F, 2.0F).texOffs(156, 104).addBox(-1.5F, 2.0F, -8.0F, 3.0F, 5.0F, 2.0F).texOffs(192, 104).addBox(-2.5F, 3.0F, -3.0F, 5.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -10.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p4 = p2.addOrReplaceChild("crete", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -6.5F, -6.0F, 0.0F, 0.0F, 0.0F));
        p4.addOrReplaceChild("plume_2", CubeListBuilder.create().texOffs(124, 87).addBox(-1.0F, -0.5F, 0.0F, 2.0F, 1.0F, 14.0F),
                PartPose.offsetAndRotation(2.0F, 0.5F, 0.0F, 0.314159F, 0.20944F, 0.0F));
        p4.addOrReplaceChild("plume_3", CubeListBuilder.create().texOffs(0, 87).addBox(-1.0F, -0.5F, 0.0F, 2.0F, 1.0F, 16.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.418879F, 0.0F, 0.0F));
        p4.addOrReplaceChild("plume_4", CubeListBuilder.create().texOffs(156, 87).addBox(-1.0F, -0.5F, 0.0F, 2.0F, 1.0F, 14.0F),
                PartPose.offsetAndRotation(-2.0F, 0.5F, 0.0F, 0.314159F, -0.20944F, 0.0F));
        PartDefinition p5 = p0.addOrReplaceChild("queue", CubeListBuilder.create().texOffs(72, 66).addBox(-2.0F, -1.5F, 0.0F, 4.0F, 1.0F, 19.0F).texOffs(226, 104).addBox(-2.0F, -1.5F, 19.0F, 4.0F, 1.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 18.0F, 0.0F, 0.0F, 0.0F));
        p5.addOrReplaceChild("rectrice_5", CubeListBuilder.create().texOffs(204, 66).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 16.0F),
                PartPose.offsetAndRotation(0.0F, 0.5F, 0.0F, 0.0F, 0.471239F, 0.0F));
        p5.addOrReplaceChild("rectrice_bout_6", CubeListBuilder.create().texOffs(226, 104).addBox(-2.0F, -0.5F, 16.0F, 4.0F, 1.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.5F, 0.0F, 0.0F, 0.471239F, 0.0F));
        p5.addOrReplaceChild("rectrice_7", CubeListBuilder.create().texOffs(162, 66).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 17.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.314159F, 0.0F));
        p5.addOrReplaceChild("rectrice_bout_8", CubeListBuilder.create().texOffs(226, 104).addBox(-2.0F, -0.5F, 17.0F, 4.0F, 1.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.314159F, 0.0F));
        p5.addOrReplaceChild("rectrice_9", CubeListBuilder.create().texOffs(118, 66).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 18.0F),
                PartPose.offsetAndRotation(0.0F, -0.5F, 0.0F, 0.0F, 0.15708F, 0.0F));
        p5.addOrReplaceChild("rectrice_bout_10", CubeListBuilder.create().texOffs(226, 104).addBox(-2.0F, -0.5F, 18.0F, 4.0F, 1.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, -0.5F, 0.0F, 0.0F, 0.15708F, 0.0F));
        p5.addOrReplaceChild("rectrice_11", CubeListBuilder.create().texOffs(118, 66).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 18.0F),
                PartPose.offsetAndRotation(0.0F, -0.5F, 0.0F, 0.0F, -0.15708F, 0.0F));
        p5.addOrReplaceChild("rectrice_bout_12", CubeListBuilder.create().texOffs(226, 104).addBox(-2.0F, -0.5F, 18.0F, 4.0F, 1.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, -0.5F, 0.0F, 0.0F, -0.15708F, 0.0F));
        p5.addOrReplaceChild("rectrice_13", CubeListBuilder.create().texOffs(162, 66).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 17.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.314159F, 0.0F));
        p5.addOrReplaceChild("rectrice_bout_14", CubeListBuilder.create().texOffs(226, 104).addBox(-2.0F, -0.5F, 17.0F, 4.0F, 1.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.314159F, 0.0F));
        p5.addOrReplaceChild("rectrice_15", CubeListBuilder.create().texOffs(204, 66).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 16.0F),
                PartPose.offsetAndRotation(0.0F, 0.5F, 0.0F, 0.0F, -0.471239F, 0.0F));
        p5.addOrReplaceChild("rectrice_bout_16", CubeListBuilder.create().texOffs(226, 104).addBox(-2.0F, -0.5F, 16.0F, 4.0F, 1.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.5F, 0.0F, 0.0F, -0.471239F, 0.0F));
        PartDefinition p6 = p0.addOrReplaceChild("patte_g", CubeListBuilder.create().texOffs(210, 87).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 5.0F, 4.0F).texOffs(80, 120).addBox(-1.0F, 3.0F, -1.0F, 2.0F, 2.0F, 2.0F).texOffs(124, 104).addBox(-2.0F, 5.0F, -4.0F, 4.0F, 1.0F, 6.0F).texOffs(88, 120).addBox(-2.0F, 5.0F, -5.0F, 4.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(4.0F, 6.0F, 2.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p7 = p0.addOrReplaceChild("patte_d", CubeListBuilder.create().texOffs(210, 87).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 5.0F, 4.0F).texOffs(80, 120).addBox(-1.0F, 3.0F, -1.0F, 2.0F, 2.0F, 2.0F).texOffs(124, 104).addBox(-2.0F, 5.0F, -4.0F, 4.0F, 1.0F, 6.0F).texOffs(88, 120).addBox(-2.0F, 5.0F, -5.0F, 4.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(-4.0F, 6.0F, 2.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p8 = p0.addOrReplaceChild("aile_g_bras", CubeListBuilder.create().texOffs(0, 43).addBox(0.0F, -1.5F, -4.0F, 20.0F, 3.0F, 20.0F).texOffs(36, 104).addBox(0.0F, -2.0F, -7.0F, 20.0F, 4.0F, 3.0F).texOffs(242, 104).addBox(2.0F, -1.0F, 16.0F, 4.0F, 2.0F, 3.0F).texOffs(242, 104).addBox(8.0F, -1.0F, 16.0F, 4.0F, 2.0F, 3.0F).texOffs(242, 104).addBox(14.0F, -1.0F, 16.0F, 4.0F, 2.0F, 3.0F),
                PartPose.offsetAndRotation(8.0F, -1.5F, -2.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p9 = p8.addOrReplaceChild("aile_g_avant", CubeListBuilder.create().texOffs(0, 66).addBox(0.0F, -1.5F, -3.0F, 18.0F, 3.0F, 18.0F).texOffs(82, 104).addBox(0.0F, -2.0F, -6.0F, 18.0F, 4.0F, 3.0F).texOffs(242, 104).addBox(1.0F, -1.0F, 15.0F, 4.0F, 2.0F, 3.0F).texOffs(242, 104).addBox(7.0F, -1.0F, 15.0F, 4.0F, 2.0F, 3.0F).texOffs(242, 104).addBox(13.0F, -1.0F, 15.0F, 4.0F, 2.0F, 3.0F),
                PartPose.offsetAndRotation(20.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p10 = p9.addOrReplaceChild("aile_g_main", CubeListBuilder.create().texOffs(36, 87).addBox(0.0F, -1.0F, -2.0F, 10.0F, 2.0F, 14.0F).texOffs(166, 104).addBox(0.0F, -1.5F, -5.0F, 10.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(18.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p10.addOrReplaceChild("remige_17", CubeListBuilder.create().texOffs(94, 116).addBox(0.0F, -0.5F, -1.5F, 20.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(6.0F, 0.0F, -3.5F, 0.0F, -0.069813F, 0.0F));
        p10.addOrReplaceChild("remige_18", CubeListBuilder.create().texOffs(148, 112).addBox(0.0F, -0.5F, -1.5F, 21.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(6.0F, 0.4F, -0.9F, 0.0F, -0.235619F, 0.0F));
        p10.addOrReplaceChild("remige_19", CubeListBuilder.create().texOffs(50, 112).addBox(0.0F, -0.5F, -1.5F, 22.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(6.0F, 0.8F, 1.7F, 0.0F, -0.401426F, 0.0F));
        p10.addOrReplaceChild("remige_20", CubeListBuilder.create().texOffs(0, 116).addBox(0.0F, -0.5F, -1.5F, 21.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(6.0F, 1.2F, 4.3F, 0.0F, -0.567232F, 0.0F));
        p10.addOrReplaceChild("remige_21", CubeListBuilder.create().texOffs(184, 116).addBox(0.0F, -0.5F, -1.5F, 19.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(6.0F, 1.6F, 6.9F, 0.0F, -0.733038F, 0.0F));
        p10.addOrReplaceChild("remige_22", CubeListBuilder.create().texOffs(40, 120).addBox(0.0F, -0.5F, -1.5F, 17.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(6.0F, 2.0F, 9.5F, 0.0F, -0.898845F, 0.0F));
        PartDefinition p11 = p0.addOrReplaceChild("aile_d_bras", CubeListBuilder.create().texOffs(172, 0).addBox(-20.0F, -1.5F, -4.0F, 20.0F, 3.0F, 20.0F).texOffs(36, 104).addBox(-20.0F, -2.0F, -7.0F, 20.0F, 4.0F, 3.0F).texOffs(242, 104).addBox(-6.0F, -1.0F, 16.0F, 4.0F, 2.0F, 3.0F).texOffs(242, 104).addBox(-12.0F, -1.0F, 16.0F, 4.0F, 2.0F, 3.0F).texOffs(242, 104).addBox(-18.0F, -1.0F, 16.0F, 4.0F, 2.0F, 3.0F),
                PartPose.offsetAndRotation(-8.0F, -1.5F, -2.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p12 = p11.addOrReplaceChild("aile_d_avant", CubeListBuilder.create().texOffs(174, 43).addBox(-18.0F, -1.5F, -3.0F, 18.0F, 3.0F, 18.0F).texOffs(82, 104).addBox(-18.0F, -2.0F, -6.0F, 18.0F, 4.0F, 3.0F).texOffs(242, 104).addBox(-5.0F, -1.0F, 15.0F, 4.0F, 2.0F, 3.0F).texOffs(242, 104).addBox(-11.0F, -1.0F, 15.0F, 4.0F, 2.0F, 3.0F).texOffs(242, 104).addBox(-17.0F, -1.0F, 15.0F, 4.0F, 2.0F, 3.0F),
                PartPose.offsetAndRotation(-20.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p13 = p12.addOrReplaceChild("aile_d_main", CubeListBuilder.create().texOffs(36, 87).addBox(-10.0F, -1.0F, -2.0F, 10.0F, 2.0F, 14.0F).texOffs(166, 104).addBox(-10.0F, -1.5F, -5.0F, 10.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(-18.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p13.addOrReplaceChild("remige_23", CubeListBuilder.create().texOffs(48, 116).addBox(-20.0F, -0.5F, -1.5F, 20.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(-6.0F, 0.0F, -3.5F, 0.0F, 0.069813F, 0.0F));
        p13.addOrReplaceChild("remige_24", CubeListBuilder.create().texOffs(100, 112).addBox(-21.0F, -0.5F, -1.5F, 21.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(-6.0F, 0.4F, -0.9F, 0.0F, 0.235619F, 0.0F));
        p13.addOrReplaceChild("remige_25", CubeListBuilder.create().texOffs(0, 112).addBox(-22.0F, -0.5F, -1.5F, 22.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(-6.0F, 0.8F, 1.7F, 0.0F, 0.401426F, 0.0F));
        p13.addOrReplaceChild("remige_26", CubeListBuilder.create().texOffs(196, 112).addBox(-21.0F, -0.5F, -1.5F, 21.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(-6.0F, 1.2F, 4.3F, 0.0F, 0.567232F, 0.0F));
        p13.addOrReplaceChild("remige_27", CubeListBuilder.create().texOffs(140, 116).addBox(-19.0F, -0.5F, -1.5F, 19.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(-6.0F, 1.6F, 6.9F, 0.0F, 0.733038F, 0.0F));
        p13.addOrReplaceChild("remige_28", CubeListBuilder.create().texOffs(0, 120).addBox(-17.0F, -0.5F, -1.5F, 17.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(-6.0F, 2.0F, 9.5F, 0.0F, 0.898845F, 0.0F));
        return LayerDefinition.create(maillage, 256, 256);
    }
}
