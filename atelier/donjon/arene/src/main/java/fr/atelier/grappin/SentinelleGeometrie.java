// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/donjon/sentinelle_racines.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class SentinelleGeometrie {
    private SentinelleGeometrie() {
    }

    public static final String[] LUEURS = {
        "corps/lueur_coeur_2",
        "corps/tete/lueur_oeil_g_3",
        "corps/tete/lueur_oeil_d_4",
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
        PartDefinition p1 = p0.addOrReplaceChild("corps", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -12.0F, -2.5F, 8.0F, 12.0F, 5.0F).texOffs(106, 17).addBox(-2.5F, -8.0F, -3.5F, 5.0F, 5.0F, 1.0F).texOffs(80, 17).addBox(-4.0F, -11.0F, 2.5F, 8.0F, 7.0F, 1.0F).texOffs(44, 17).addBox(3.0F, -13.0F, -3.0F, 3.0F, 3.0F, 6.0F).texOffs(62, 17).addBox(-6.0F, -13.0F, -3.0F, 3.0F, 3.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p1.addOrReplaceChild("tresse_g_0", CubeListBuilder.create().texOffs(114, 0).addBox(-1.25F, -5.0F, -0.5F, 2.5F, 10.0F, 1.0F),
                PartPose.offsetAndRotation(3.25F, -6.0F, -2.5F, 0.0F, 0.0F, 0.20944F));
        p1.addOrReplaceChild("tresse_d_1", CubeListBuilder.create().texOffs(0, 17).addBox(-1.25F, -5.0F, -0.5F, 2.5F, 10.0F, 1.0F),
                PartPose.offsetAndRotation(-3.25F, -6.0F, -2.5F, 0.0F, 0.0F, -0.20944F));
        p1.addOrReplaceChild("lueur_coeur_2", CubeListBuilder.create().texOffs(96, 28).addBox(-1.0F, -6.5F, -4.0F, 2.0F, 2.0F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p2 = p1.addOrReplaceChild("tete", CubeListBuilder.create().texOffs(82, 0).addBox(-4.0F, -7.0F, -4.0F, 8.0F, 7.0F, 8.0F).texOffs(8, 17).addBox(-4.5F, -8.0F, -4.5F, 9.0F, 2.0F, 9.0F).texOffs(102, 28).addBox(-3.0F, -1.5F, -4.5F, 6.0F, 1.5F, 0.5F),
                PartPose.offsetAndRotation(0.0F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_oeil_g_3", CubeListBuilder.create().texOffs(116, 28).addBox(1.0F, -4.5F, -4.5F, 2.0F, 1.5F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_oeil_d_4", CubeListBuilder.create().texOffs(122, 28).addBox(-3.0F, -4.5F, -4.5F, 2.0F, 1.5F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("rameau_5", CubeListBuilder.create().texOffs(92, 28).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(-2.5F, -6.5F, -0.5F, 0.0F, 0.0F, -0.349066F));
        PartDefinition p3 = p1.addOrReplaceChild("bras_g", CubeListBuilder.create().texOffs(58, 0).addBox(-1.0F, -1.0F, -1.5F, 3.0F, 13.0F, 3.0F).texOffs(0, 28).addBox(-1.5F, 5.0F, -2.0F, 4.0F, 2.0F, 4.0F).texOffs(16, 28).addBox(-1.5F, 12.0F, -2.5F, 4.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(5.0F, -10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p4 = p1.addOrReplaceChild("bras_d", CubeListBuilder.create().texOffs(70, 0).addBox(-2.0F, -1.0F, -1.5F, 3.0F, 13.0F, 3.0F).texOffs(32, 28).addBox(-2.5F, 5.0F, -2.0F, 4.0F, 2.0F, 4.0F).texOffs(48, 28).addBox(-2.5F, 12.0F, -2.5F, 4.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(-5.0F, -10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p5 = p0.addOrReplaceChild("jambe_g", CubeListBuilder.create().texOffs(26, 0).addBox(-1.75F, 0.0F, -2.0F, 3.75F, 12.0F, 4.0F).texOffs(64, 28).addBox(-2.25F, 10.0F, -3.5F, 4.75F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(2.0F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p5.addOrReplaceChild("radicelle_jambe_g_6", CubeListBuilder.create().texOffs(98, 17).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 5.0F, 2.0F, -0.261799F, 0.0F, 0.0F));
        PartDefinition p6 = p0.addOrReplaceChild("jambe_d", CubeListBuilder.create().texOffs(42, 0).addBox(-2.0F, 0.0F, -2.0F, 3.75F, 12.0F, 4.0F).texOffs(78, 28).addBox(-2.5F, 10.0F, -3.5F, 4.75F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-2.0F, -12.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p6.addOrReplaceChild("radicelle_jambe_d_7", CubeListBuilder.create().texOffs(102, 17).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 5.0F, 2.0F, -0.261799F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 128, 128);
    }
}
