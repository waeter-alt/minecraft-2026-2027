// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/donjon/archer_ecorce.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class ArcherGeometrie {
    private ArcherGeometrie() {
    }

    public static final String[] LUEURS = {
        "corps/tete/lueur_oeil_g_1",
        "corps/tete/lueur_oeil_d_2",
        "corps/bras_g/arc/lueur_arc_5",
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
        PartDefinition p1 = p0.addOrReplaceChild("corps", CubeListBuilder.create().texOffs(24, 0).addBox(-3.5F, -12.0F, -1.5F, 7.0F, 12.0F, 3.0F).texOffs(68, 15).addBox(-3.0F, -9.0F, -2.0F, 6.0F, 5.0F, 0.5F).texOffs(82, 15).addBox(-3.75F, -2.0F, -1.75F, 7.5F, 2.0F, 3.5F).texOffs(96, 0).addBox(-4.0F, -12.0F, 1.5F, 8.0F, 11.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p1.addOrReplaceChild("carquois_0", CubeListBuilder.create().texOffs(24, 15).addBox(-1.0F, -4.5F, -1.0F, 2.0F, 9.0F, 2.0F),
                PartPose.offsetAndRotation(-2.0F, -8.5F, 3.5F, 0.0F, 0.0F, -0.261799F));
        PartDefinition p2 = p1.addOrReplaceChild("tete", CubeListBuilder.create().texOffs(0, 15).addBox(-3.0F, -6.0F, -3.0F, 6.0F, 6.0F, 6.0F).texOffs(32, 15).addBox(-3.5F, -7.5F, -3.5F, 7.0F, 1.5F, 7.0F).texOffs(106, 15).addBox(-3.5F, -6.0F, 3.0F, 7.0F, 5.0F, 1.0F).texOffs(64, 0).addBox(3.0F, -6.5F, -3.5F, 1.0F, 5.5F, 7.0F).texOffs(80, 0).addBox(-4.0F, -6.5F, -3.5F, 1.0F, 5.5F, 7.0F),
                PartPose.offsetAndRotation(0.0F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_oeil_g_1", CubeListBuilder.create().texOffs(60, 27).addBox(0.5F, -4.0F, -3.5F, 2.0F, 1.0F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_oeil_d_2", CubeListBuilder.create().texOffs(66, 27).addBox(-2.5F, -4.0F, -3.5F, 2.0F, 1.0F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p3 = p1.addOrReplaceChild("bras_g", CubeListBuilder.create().texOffs(44, 0).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 13.0F, 2.0F).texOffs(24, 27).addBox(-1.25F, 8.5F, -1.25F, 2.5F, 1.5F, 2.5F),
                PartPose.offsetAndRotation(4.5F, -10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p4 = p3.addOrReplaceChild("arc", CubeListBuilder.create().texOffs(48, 27).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F).texOffs(60, 0).addBox(-0.25F, -6.5F, 1.0F, 0.5F, 13.0F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 11.0F, -2.5F, 0.0F, 0.0F, 0.0F));
        p4.addOrReplaceChild("arc_haut_3", CubeListBuilder.create().texOffs(60, 15).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -4.5F, -0.5F, 0.314159F, 0.0F, 0.0F));
        p4.addOrReplaceChild("arc_bas_4", CubeListBuilder.create().texOffs(64, 15).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 4.5F, -0.5F, -0.314159F, 0.0F, 0.0F));
        p4.addOrReplaceChild("lueur_arc_5", CubeListBuilder.create().texOffs(52, 27).addBox(-0.75F, -0.5F, -0.75F, 1.5F, 1.0F, 1.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p5 = p1.addOrReplaceChild("bras_d", CubeListBuilder.create().texOffs(52, 0).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 13.0F, 2.0F).texOffs(36, 27).addBox(-1.25F, 8.5F, -1.25F, 2.5F, 1.5F, 2.5F),
                PartPose.offsetAndRotation(-4.5F, -10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p6 = p0.addOrReplaceChild("jambe_g", CubeListBuilder.create().texOffs(0, 0).addBox(-1.25F, 0.0F, -1.25F, 2.5F, 12.0F, 2.5F).texOffs(0, 27).addBox(-1.5F, 5.0F, -1.5F, 3.0F, 2.0F, 3.0F),
                PartPose.offsetAndRotation(1.75F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p7 = p0.addOrReplaceChild("jambe_d", CubeListBuilder.create().texOffs(12, 0).addBox(-1.25F, 0.0F, -1.25F, 2.5F, 12.0F, 2.5F).texOffs(12, 27).addBox(-1.5F, 5.0F, -1.5F, 3.0F, 2.0F, 3.0F),
                PartPose.offsetAndRotation(-1.75F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 128, 128);
    }
}
