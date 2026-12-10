// Genere par atelier/scripts/bbmodel_vers_java.py depuis atelier/modeles/donjon/cloche_racine.bbmodel : ne pas modifier a la main.
package fr.atelier.grappin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class ClocheGeometrie {
    private ClocheGeometrie() {
    }

    public static final String[] LUEURS = {
        "socle/cloche/battant/lueur_battant_2",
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
        PartDefinition p1 = p0.addOrReplaceChild("socle", CubeListBuilder.create().texOffs(24, 0).addBox(-7.0F, -3.0F, -6.0F, 14.0F, 3.0F, 12.0F).texOffs(0, 19).addBox(-4.0F, -5.0F, -4.0F, 8.0F, 2.0F, 8.0F).texOffs(48, 29).addBox(2.0F, -4.0F, 2.0F, 4.0F, 1.0F, 4.0F).texOffs(96, 19).addBox(6.0F, -2.0F, -2.0F, 3.0F, 2.0F, 4.0F).texOffs(110, 19).addBox(-9.0F, -2.0F, -3.0F, 3.0F, 2.0F, 4.0F).texOffs(64, 29).addBox(-3.0F, -2.0F, 6.0F, 4.0F, 2.0F, 3.0F).texOffs(0, 0).addBox(4.0F, -19.0F, -1.5F, 3.0F, 16.0F, 3.0F).texOffs(12, 0).addBox(-7.0F, -19.0F, -1.5F, 3.0F, 16.0F, 3.0F).texOffs(0, 29).addBox(3.5F, -11.0F, -2.0F, 4.0F, 2.0F, 4.0F).texOffs(16, 29).addBox(-7.5F, -16.0F, -2.0F, 4.0F, 2.0F, 4.0F).texOffs(60, 19).addBox(-6.0F, -23.0F, -2.0F, 12.0F, 4.0F, 4.0F).texOffs(102, 29).addBox(3.0F, -19.0F, -0.5F, 1.0F, 3.0F, 1.0F).texOffs(114, 29).addBox(-4.0F, -19.0F, -0.5F, 1.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p1.addOrReplaceChild("crosse_g_0", CubeListBuilder.create().texOffs(78, 29).addBox(-2.0F, -1.5F, -1.0F, 4.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(7.0F, -19.5F, 0.0F, 0.0F, 0.0F, 0.523599F));
        p1.addOrReplaceChild("crosse_d_1", CubeListBuilder.create().texOffs(90, 29).addBox(-2.0F, -1.5F, -1.0F, 4.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(-7.0F, -19.5F, 0.0F, 0.0F, 0.0F, -0.523599F));
        PartDefinition p2 = p1.addOrReplaceChild("cloche", CubeListBuilder.create().texOffs(118, 29).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 2.0F, 1.0F).texOffs(32, 29).addBox(-2.0F, 2.0F, -2.0F, 4.0F, 2.0F, 4.0F).texOffs(76, 0).addBox(-3.0F, 4.0F, -3.0F, 6.0F, 5.0F, 6.0F).texOffs(32, 19).addBox(-3.5F, 9.0F, -3.5F, 7.0F, 1.5F, 7.0F),
                PartPose.offsetAndRotation(0.0F, -21.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p3 = p2.addOrReplaceChild("battant", CubeListBuilder.create().texOffs(92, 19).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        p3.addOrReplaceChild("lueur_battant_2", CubeListBuilder.create().texOffs(106, 29).addBox(-1.0F, 6.0F, -1.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(maillage, 128, 128);
    }
}
