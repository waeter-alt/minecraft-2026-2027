// [claude-build] Le coffre de la Tour des Souffles (atelier/modeles/souffles/coffre_souffles.bbmodel) : son couvercle se leve sur sa
// charniere arriere quand on l'ouvre, et retombe a sa place quand on le ferme. Calcule sur CoffreSoufflesSquelette, genere du .bbmodel.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class CoffreSoufflesTest {
    private static final Squelette S = CoffreSoufflesSquelette.SQUELETTE;

    private static double[] fermoir(Map<String, Float> temps) {
        return S.point("fermoir", temps, "", 0, 0);
    }

    @Test
    void auReposLeFermoirEstDevantLaCharniereAHauteurDuCouvercle() {
        double[] charniere = S.point("couvercle", Map.of(), "", 0, 0);
        double[] f = fermoir(Map.of());
        assertTrue(f[2] - charniere[2] > 12, "le fermoir est a l'avant (+z) : " + f[2] + " / " + charniere[2]);
        assertTrue(Math.abs(f[1] - charniere[1]) < 3, "a hauteur du couvercle : " + f[1] + " / " + charniere[1]);
    }

    @Test
    void ouvertLeCouvercleSeDresseAuDessusDeLaCharniere() {
        double[] charniere = S.point("couvercle", Map.of(), "", 0, 0);
        double[] f = fermoir(Map.of("ouvrir", 0.5F));
        // Minecraft a y vers le bas : plus haut, c'est plus petit
        assertTrue(charniere[1] - f[1] > 11, "le fermoir monte : " + f[1] + " / " + charniere[1]);
        assertTrue(Math.abs(f[2] - charniere[2]) < 4, "presque a la verticale de la charniere : " + f[2] + " / " + charniere[2]);
        double[] mi = fermoir(Map.of("ouvrir", 0.25F));
        assertTrue(charniere[1] - mi[1] > 6, "a mi-course il est deja bien leve : " + mi[1]);
    }

    @Test
    void fermeLeCouvercleRetombeASaPlace() {
        double[] repos = fermoir(Map.of());
        double[] ferme = fermoir(Map.of("fermer", 0.5F));
        for (int k = 0; k < 3; k++) {
            assertEquals(repos[k], ferme[k], 0.05, "axe " + k);
        }
        double[] debut = fermoir(Map.of("fermer", 0.0F));
        assertEquals(fermoir(Map.of("ouvrir", 0.5F))[1], debut[1], 0.05, "fermer part d'ou ouvrir s'arrete");
    }
}
