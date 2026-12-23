// Genere par atelier/scripts/bbmodel_vers_java.py depuis art/donjon_tuto/mannequin_armes.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class MannequinGeometrie {
    private MannequinGeometrie() {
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
        PartDefinition p1 = p0.addOrReplaceChild("pieu", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -14.0F, -1.0F, 2.0F, 12.0F, 2.0F).texOffs(8, 0).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p2 = p0.addOrReplaceChild("corps", CubeListBuilder.create().texOffs(24, 0).addBox(-5.0F, -12.0F, -3.0F, 10.0F, 12.0F, 6.0F).texOffs(56, 0).addBox(-4.0F, -11.0F, 3.0F, 8.0F, 8.0F, 1.0F).texOffs(74, 0).addBox(-5.0F, -2.0F, -3.0F, 10.0F, 2.0F, 6.0F).texOffs(106, 0).addBox(-3.0F, -11.0F, -4.0F, 6.0F, 6.0F, 1.0F).texOffs(120, 0).addBox(-1.0F, -9.0F, -5.0F, 2.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -14.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p3 = p2.addOrReplaceChild("tete", CubeListBuilder.create().texOffs(0, 18).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F).texOffs(32, 18).addBox(-5.0F, -9.0F, -5.0F, 10.0F, 3.0F, 10.0F).texOffs(72, 18).addBox(-1.0F, -11.0F, -4.0F, 2.0F, 2.0F, 8.0F).texOffs(104, 18).addBox(-3.0F, -2.0F, -5.0F, 6.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p3.addOrReplaceChild("lueur_oeil_g_0", CubeListBuilder.create().texOffs(92, 18).addBox(-3.0F, -5.0F, -5.0F, 2.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p3.addOrReplaceChild("lueur_oeil_d_1", CubeListBuilder.create().texOffs(98, 18).addBox(1.0F, -5.0F, -5.0F, 2.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p4 = p2.addOrReplaceChild("bras_g", CubeListBuilder.create().texOffs(0, 34).addBox(-2.0F, 0.0F, -1.0F, 3.0F, 10.0F, 3.0F).texOffs(12, 34).addBox(-3.0F, -1.0F, -2.0F, 4.0F, 3.0F, 4.0F),
                PartPose.offsetAndRotation(-6.0F, -11.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p5 = p4.addOrReplaceChild("epee", CubeListBuilder.create().texOffs(28, 34).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 1.0F, 4.0F).texOffs(42, 34).addBox(-0.5F, -1.0F, -16.0F, 1.0F, 2.0F, 14.0F),
                PartPose.offsetAndRotation(-0.5F, 9.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p6 = p2.addOrReplaceChild("bras_d", CubeListBuilder.create().texOffs(72, 34).addBox(-1.0F, 0.0F, -1.0F, 3.0F, 10.0F, 3.0F).texOffs(84, 34).addBox(-1.0F, -1.0F, -2.0F, 4.0F, 3.0F, 4.0F).texOffs(100, 34).addBox(3.0F, 2.0F, -5.0F, 1.0F, 10.0F, 10.0F).texOffs(0, 54).addBox(4.0F, 5.0F, -2.0F, 1.0F, 4.0F, 4.0F),
                PartPose.offsetAndRotation(6.0F, -11.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 128, 64);
    }
}
