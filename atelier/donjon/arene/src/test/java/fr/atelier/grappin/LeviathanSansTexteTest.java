// [claude-build] Refonte de la Station (Luca, 10/12) : le Leviathan n'ecrit plus rien a l'ecran ; sa barre de vie, ses sons et ses effets restent.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class LeviathanSansTexteTest {
    private static String lire(String chemin) throws IOException {
        return Files.readString(Path.of(chemin));
    }

    @Test
    void plusDeMessages() throws IOException {
        String java = lire("src/main/java/fr/atelier/grappin/Leviathan.java") + lire("src/main/java/fr/atelier/grappin/LeviathanComportement.java");
        assertFalse(java.contains("leviathan.phase2\""), "message de deuxieme phase");
        assertFalse(java.contains("leviathan.perle\""), "message de la perle");
        for (String langue : new String[] {"fr_fr", "en_us"}) {
            String l = lire("src/main/resources/assets/donjon/lang/" + langue + ".json");
            assertFalse(l.contains("La perle est exposée") || l.contains("The pearl is exposed"), langue);
            assertFalse(l.contains("Le Léviathan se déchaîne") || l.contains("The Leviathan unleashes"), langue);
        }
        assertTrue(java.contains("ENDER_DRAGON_GROWL"), "le rugissement de la deuxieme phase a disparu");
    }
}
