// [claude-build] Les particules des courants d'air : chaque image citee existe (une image manquante ne donne en jeu qu'un carre violet-noir,
// sans erreur visible), un filet est un trait fin qui s'efface sur ses bords, et le courant lance bien les filets et la poussiere, plus les
// etincelles d'avant.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class ParticulesVentTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/donjon");

    private static int textures(String particule, int largeur, int hauteur) throws IOException {
        var json = JsonParser.parseString(Files.readString(ASSETS.resolve("particles/" + particule + ".json"))).getAsJsonObject();
        int n = 0;
        for (JsonElement t : json.getAsJsonArray("textures")) {
            String nom = t.getAsString();
            assertTrue(nom.startsWith("donjon:"), nom);
            BufferedImage image = ImageIO.read(ASSETS.resolve("textures/particle/" + nom.substring(7) + ".png").toFile());
            assertEquals(largeur, image.getWidth(), nom);
            assertEquals(hauteur, image.getHeight(), nom);
            n++;
        }
        return n;
    }

    private static int alpha(BufferedImage image, int x, int y) {
        return image.getRGB(x, y) >>> 24;
    }

    @Test
    void chaqueImageCiteeExiste() throws IOException {
        assertTrue(textures("filet_vent", 8, 64) >= 2);
        assertTrue(textures("poussiere_vent", 4, 4) >= 2);
    }

    @Test
    void unFiletEstUnTraitFinQuiSEffaceSurSesBords() throws IOException {
        BufferedImage image = ImageIO.read(ASSETS.resolve("textures/particle/filet_vent_0.png").toFile());
        for (int y = 0; y < 64; y++) {
            assertEquals(0, alpha(image, 0, y), "bord gauche " + y);
            assertEquals(0, alpha(image, 7, y), "bord droit " + y);
        }
        for (int x = 0; x < 8; x++) {
            assertEquals(0, alpha(image, x, 0), "bout " + x);
            assertEquals(0, alpha(image, x, 63), "bout " + x);
        }
        int plein = 0;
        for (int x = 0; x < 8; x++) {
            plein = Math.max(plein, alpha(image, x, 32));
        }
        assertTrue(plein > 150, "le milieu du trait doit se voir");
    }

    @Test
    void leCourantLanceLesFiletsEtLaPoussiere() throws IOException {
        String source = Files.readString(Path.of("src/main/java/fr/atelier/grappin/CourantAir.java"));
        assertTrue(source.contains("Grappin.FILET_VENT.get()"), "filets");
        assertTrue(source.contains("Grappin.POUSSIERE_VENT.get()"), "poussiere");
        assertTrue(source.contains("FiletVentCalcul.chance("), "la densite suit la force");
        assertFalse(source.contains("END_ROD"), "plus d'etincelles");
        String client = Files.readString(Path.of("src/main/java/fr/atelier/grappin/GrappinClient.java"));
        assertTrue(client.contains("RegisterParticleProvidersEvent"), "fournisseurs des particules");
    }
}
