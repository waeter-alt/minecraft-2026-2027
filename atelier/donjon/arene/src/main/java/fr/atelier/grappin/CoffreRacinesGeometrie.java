// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/donjon/coffre_racines.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class CoffreRacinesGeometrie {
    private CoffreRacinesGeometrie() {
    }

    public static final String[] LUEURS = {
        "caisse/lueur_tresor_2",
        "caisse/couvercle/lueur_serrure_3",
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
        PartDefinition p1 = p0.addOrReplaceChild("caisse", CubeListBuilder.create().texOffs(0, 21).addBox(-7.5F, -1.5F, -7.5F, 15.0F, 1.5F, 15.0F).texOffs(0, 63).addBox(6.5F, -1.5F, -6.0F, 2.0F, 1.5F, 4.0F).texOffs(12, 63).addBox(-8.5F, -1.5F, 2.0F, 2.0F, 1.5F, 4.0F).texOffs(66, 63).addBox(-1.0F, -1.5F, 6.5F, 4.0F, 1.5F, 2.0F).texOffs(78, 63).addBox(-6.0F, -1.5F, -8.5F, 3.0F, 1.5F, 2.0F).texOffs(8, 52).addBox(-7.0F, -10.0F, 6.0F, 14.0F, 8.5F, 1.0F).texOffs(38, 52).addBox(-7.0F, -10.0F, -7.0F, 14.0F, 8.5F, 1.0F).texOffs(0, 0).addBox(6.0F, -10.0F, -6.0F, 1.0F, 8.5F, 12.0F).texOffs(26, 0).addBox(-7.0F, -10.0F, -6.0F, 1.0F, 8.5F, 12.0F).texOffs(50, 38).addBox(-6.0F, -2.5F, -6.0F, 12.0F, 1.0F, 12.0F).texOffs(98, 38).addBox(5.75F, -10.0F, -7.25F, 1.5F, 8.5F, 1.5F).texOffs(106, 38).addBox(-7.25F, -10.0F, -7.25F, 1.5F, 8.5F, 1.5F).texOffs(114, 38).addBox(5.75F, -10.0F, 5.75F, 1.5F, 8.5F, 1.5F).texOffs(0, 52).addBox(-7.25F, -10.0F, 5.75F, 1.5F, 8.5F, 1.5F).texOffs(100, 63).addBox(-1.5F, -8.5F, 7.0F, 3.0F, 1.5F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p1.addOrReplaceChild("racine_flanc_g_0", CubeListBuilder.create().texOffs(108, 52).addBox(-0.5F, -3.5F, -1.0F, 1.0F, 7.0F, 2.0F),
                PartPose.offsetAndRotation(7.5F, -5.0F, 0.0F, 0.0F, 0.0F, -0.20944F));
        p1.addOrReplaceChild("racine_flanc_d_1", CubeListBuilder.create().texOffs(114, 52).addBox(-0.5F, -2.75F, -1.0F, 1.0F, 5.5F, 2.0F),
                PartPose.offsetAndRotation(-7.5F, -4.25F, 3.0F, 0.0F, 0.0F, 0.261799F));
        p1.addOrReplaceChild("lueur_tresor_2", CubeListBuilder.create().texOffs(24, 63).addBox(-2.0F, -3.5F, -3.0F, 5.0F, 1.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p2 = p1.addOrReplaceChild("couvercle", CubeListBuilder.create().texOffs(60, 21).addBox(-7.0F, -3.0F, 0.0F, 14.0F, 3.0F, 14.0F).texOffs(0, 38).addBox(-6.5F, -4.5F, 1.0F, 13.0F, 1.5F, 12.0F).texOffs(68, 52).addBox(-5.5F, -5.0F, 2.5F, 11.0F, 0.5F, 9.0F).texOffs(42, 63).addBox(2.0F, -5.0F, 1.5F, 4.0F, 0.5F, 4.0F).texOffs(88, 63).addBox(-5.0F, -5.5F, 8.0F, 3.0F, 0.5F, 3.0F).texOffs(0, 69).addBox(-7.5F, -1.0F, 13.5F, 15.0F, 1.0F, 1.0F).texOffs(52, 0).addBox(6.5F, -3.5F, -0.5F, 1.0F, 3.5F, 15.0F).texOffs(84, 0).addBox(-7.5F, -3.5F, -0.5F, 1.0F, 3.5F, 15.0F).texOffs(58, 63).addBox(-1.5F, -2.0F, 14.5F, 3.0F, 4.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -10.0F, -7.0F, 0.0F, 0.0F, 0.0F));
        p2.addOrReplaceChild("lueur_serrure_3", CubeListBuilder.create().texOffs(108, 63).addBox(-1.0F, -1.5F, 15.5F, 2.0F, 2.0F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 128, 128);
    }
}
