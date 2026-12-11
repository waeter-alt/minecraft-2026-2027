// [claude-build] Base des modeles des monstres du Donjon Suspendu (sentinelle, archer) : la tete suit le regard, et les parties `lueur_*`
// (yeux, coeur, ambre de l'arc) sont redessinees en pleine lumiere, comme les yeux du Rodeur.
package fr.atelier.grappin;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.Mob;

public abstract class ModeleMonstreDonjon<T extends Mob> extends HierarchicalModel<T> {
    private static final float DEG = (float) Math.PI / 180F;
    private static final float REGARD_MAX = 40;

    protected final ModelPart racine;
    private final ModelPart tete;
    private final List<ModelPart> lueurs = new ArrayList<>();
    private final List<ModelPart> toutes;
    private final Vector3f tampon = new Vector3f();

    protected ModeleMonstreDonjon(ModelPart maillage, String cheminTete, String[] cheminsLueurs) {
        this.racine = maillage.getChild("racine");
        this.tete = os(cheminTete);
        for (String chemin : cheminsLueurs) {
            lueurs.add(os(chemin));
        }
        this.toutes = racine.getAllParts().toList();
    }

    private ModelPart os(String chemin) {
        ModelPart p = racine;
        for (String nom : chemin.split("/")) {
            p = p.getChild(nom);
        }
        return p;
    }

    @Override
    public ModelPart root() {
        return racine;
    }

    /** Pose une animation a un instant donne (en secondes), sans etat : pour le coup porte, qui suit attackTime. */
    protected void poserA(AnimationDefinition anim, float secondes) {
        KeyframeAnimations.animate(this, anim, (long) (secondes * 1000), 1.0F, tampon);
    }

    protected void regarder(T monstre, float netHeadYaw, float headPitch) {
        if (monstre.deathTime == 0) {
            tete.yRot += Math.max(-REGARD_MAX, Math.min(REGARD_MAX, netHeadYaw)) * DEG;
            tete.xRot += Math.max(-REGARD_MAX, Math.min(REGARD_MAX, headPitch)) * DEG;
        }
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer sommets, int lumiere, int superposition, int couleur) {
        lueurs.forEach(p -> p.visible = false);
        racine.render(pose, sommets, lumiere, superposition, couleur);
        lueurs.forEach(p -> p.visible = true);
        for (ModelPart p : toutes) {
            p.skipDraw = !lueurs.contains(p);
        }
        racine.render(pose, sommets, LightTexture.FULL_BRIGHT, superposition, couleur);
        toutes.forEach(p -> p.skipDraw = false);
    }
}
