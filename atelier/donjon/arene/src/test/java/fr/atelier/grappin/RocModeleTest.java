// [claude-build] Le modele du Roc des Souffles se construit comme au lancement du jeu (quand son rendu est cree : un chemin d'os faux y
// ferait planter le client), et chaque os que ses animations bougent est trouve par animate() (sinon l'animation ne fait rien, sans erreur).
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;

class RocModeleTest {
    private static final Map<String, AnimationDefinition> ANIMATIONS = Map.of("vol", RocAnimations.VOL, "plane", RocAnimations.PLANE,
            "pique", RocAnimations.PIQUE, "rafale", RocAnimations.RAFALE, "perche", RocAnimations.PERCHE, "battement", RocAnimations.BATTEMENT);

    @Test
    void leModeleSeConstruitEtSesAnimationsTrouventTousLeursOs() {
        RocModele modele = new RocModele(RocGeometrie.creerCouche().bakeRoot());
        ANIMATIONS.forEach((nom, animation) -> {
            for (String os : animation.boneAnimations().keySet()) {
                assertTrue(modele.getAnyDescendantWithName(os).isPresent(), "animation " + nom + " : os " + os + " introuvable");
            }
            for (long ms = 0; ms <= 4000; ms += 250) {
                modele.root().getAllParts().forEach(p -> p.resetPose());
                KeyframeAnimations.animate(modele, animation, ms, 1.0F, new Vector3f());
            }
        });
    }
}
