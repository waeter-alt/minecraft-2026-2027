// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/station/coffre_station.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class CoffreStationGeometrie {
    private CoffreStationGeometrie() {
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
        PartDefinition p1 = p0.addOrReplaceChild("caisse", CubeListBuilder.create().texOffs(0, 0).addBox(-7.0F, -10.0F, -7.0F, 14.0F, 9.0F, 14.0F).texOffs(0, 23).addBox(-7.0F, -1.0F, -7.0F, 14.0F, 1.0F, 14.0F).texOffs(56, 23).addBox(5.5F, -10.0F, -7.5F, 2.0F, 10.0F, 2.0F).texOffs(64, 23).addBox(-7.5F, -10.0F, -7.5F, 2.0F, 10.0F, 2.0F).texOffs(72, 23).addBox(5.5F, -10.0F, 5.5F, 2.0F, 10.0F, 2.0F).texOffs(80, 23).addBox(-7.5F, -10.0F, 5.5F, 2.0F, 10.0F, 2.0F).texOffs(54, 38).addBox(-1.0F, -8.0F, 7.0F, 2.0F, 2.0F, 0.5F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p2 = p1.addOrReplaceChild("couvercle", CubeListBuilder.create().texOffs(56, 0).addBox(-7.0F, -4.0F, 0.0F, 14.0F, 4.0F, 14.0F).texOffs(88, 23).addBox(5.5F, -4.5F, -0.5F, 2.0F, 4.5F, 2.0F).texOffs(96, 23).addBox(-7.5F, -4.5F, -0.5F, 2.0F, 4.5F, 2.0F).texOffs(104, 23).addBox(5.5F, -4.5F, 12.5F, 2.0F, 4.5F, 2.0F).texOffs(112, 23).addBox(-7.5F, -4.5F, 12.5F, 2.0F, 4.5F, 2.0F).texOffs(14, 38).addBox(-1.5F, -2.0F, 14.0F, 3.0F, 4.5F, 1.0F).texOffs(46, 38).addBox(-1.0F, -5.5F, 6.0F, 2.0F, 1.5F, 2.0F).texOffs(60, 38).addBox(-3.0F, -5.0F, 6.5F, 6.0F, 0.5F, 1.0F).texOffs(0, 38).addBox(-0.5F, -5.0F, 4.0F, 1.0F, 0.5F, 6.0F).texOffs(74, 38).addBox(-3.0F, -5.5F, 3.5F, 6.0F, 1.0F, 1.0F).texOffs(88, 38).addBox(-3.0F, -5.5F, 9.5F, 6.0F, 1.0F, 1.0F).texOffs(22, 38).addBox(-3.5F, -5.5F, 4.5F, 1.0F, 1.0F, 5.0F).texOffs(34, 38).addBox(2.5F, -5.5F, 4.5F, 1.0F, 1.0F, 5.0F),
                PartPose.offsetAndRotation(0.0F, -10.0F, -7.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 128, 128);
    }
}
