// [claude-build] Dans le donjon les bouches ne se voient pas : les particules sont le seul repere d'un courant d'air. Elles doivent donc
// naitre quel que soit le reglage « Particules » du joueur. Le bloc ne peut pas tourner sans le jeu : on verifie l'appel dans sa source.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class CourantAirParticulesTest {
    @Test
    void lesParticulesIgnorentLeReglageDuJoueur() throws IOException {
        String source = Files.readString(Path.of("src/main/java/fr/atelier/grappin/CourantAir.java"));
        Matcher appels = Pattern.compile("niveau\\.(add\\w*Particle)\\(([^,]+),\\s*(\\w+)").matcher(source);
        int n = 0;
        while (appels.find()) {
            n++;
            // addAlwaysVisibleParticle(particule, true, ...) : la seule forme qui passe en « Particules : minimales »
            // (sans le true, le jeu n'en garde qu'une sur quinze environ ; addParticle n'en garde aucune).
            assertTrue(appels.group(1).equals("addAlwaysVisibleParticle") && appels.group(3).equals("true"), appels.group());
        }
        assertTrue(n > 0, "le courant n'emet plus de particules");
    }
}
