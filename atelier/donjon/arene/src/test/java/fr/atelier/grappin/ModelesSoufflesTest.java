// [claude-build] Les bouches a vent de la Tour des Souffles : chaque etat a son modele et ses textures, chaque bloc son objet, son butin et
// ses traductions (un fichier manquant ne donne en jeu qu'un cube violet-noir, sans erreur visible). Les rubans ne brillent qu'allumes, et
// la bouche « gauche » ne pousse pas du meme cote que la bouche « droite ».
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class ModelesSoufflesTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/donjon");
    private static final Path DATA = Path.of("src/main/resources/data/donjon");
    private static final List<String> POSEES = List.of("bouche_ascendante", "bouche_descendante");
    private static final List<String> MURALES = List.of("bouche_droite", "bouche_gauche");

    private static JsonObject json(Path p) throws IOException {
        assertTrue(Files.exists(p), "absent : " + p);
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    private static JsonObject modele(String id) throws IOException {
        return json(ASSETS.resolve("models/" + id.substring(id.indexOf(':') + 1) + ".json"));
    }

    private static void texturesValides(JsonObject m) throws IOException {
        for (Map.Entry<String, JsonElement> t : m.getAsJsonObject("textures").entrySet()) {
            String v = t.getValue().getAsString();
            if (v.startsWith("#")) {
                continue;
            }
            assertTrue(v.startsWith("donjon:block/souffles/"), v);
            Path p = ASSETS.resolve("textures/" + v.substring(v.indexOf(':') + 1) + ".png");
            assertTrue(Files.exists(p), "texture absente : " + p);
            BufferedImage img = ImageIO.read(p.toFile());
            assertEquals(16, img.getWidth(), p.toString());
            assertEquals(16, img.getHeight(), p.toString());
        }
    }

    private static String modeleDe(String bloc, String variante) throws IOException {
        JsonObject variantes = json(ASSETS.resolve("blockstates/" + bloc + ".json")).getAsJsonObject("variants");
        assertTrue(variantes.has(variante), bloc + " sans la variante " + variante);
        return variantes.getAsJsonObject(variante).get("model").getAsString();
    }

    @Test
    void chaqueEtatDesBouchesPoseesAUnModele() throws IOException {
        for (String b : POSEES) {
            assertEquals(2, json(ASSETS.resolve("blockstates/" + b + ".json")).getAsJsonObject("variants").size(), b);
            for (String actif : List.of("false", "true")) {
                String id = modeleDe(b, "actif=" + actif);
                assertTrue(id.endsWith(b + (actif.equals("true") ? "_active" : "_eteinte")), id);
                texturesValides(modele(id));
            }
        }
    }

    @Test
    void lesBouchesMuralesTournentAvecLeurFacade() throws IOException {
        List<String> facades = List.of("north", "east", "south", "west");
        for (String b : MURALES) {
            assertEquals(8, json(ASSETS.resolve("blockstates/" + b + ".json")).getAsJsonObject("variants").size(), b);
            for (int i = 0; i < facades.size(); i++) {
                for (String actif : List.of("false", "true")) {
                    String variante = "facing=" + facades.get(i) + ",actif=" + actif;
                    texturesValides(modele(modeleDe(b, variante)));
                    JsonObject v = json(ASSETS.resolve("blockstates/" + b + ".json")).getAsJsonObject("variants").getAsJsonObject(variante);
                    assertEquals(i * 90, v.has("y") ? v.get("y").getAsInt() : 0, b + " " + variante);
                }
            }
        }
    }

    @Test
    void chaqueObjetAUnModele() throws IOException {
        for (String b : java.util.stream.Stream.concat(POSEES.stream(), MURALES.stream()).toList()) {
            JsonObject objet = json(ASSETS.resolve("models/item/" + b + ".json"));
            texturesValides(modele(objet.get("parent").getAsString()));
        }
    }

    private static int lumineux(String nom) throws IOException {
        int n = 0;
        for (JsonElement e : modele("donjon:block/souffles/" + nom).getAsJsonArray("elements")) {
            n += e.getAsJsonObject().has("neoforge_data") ? 1 : 0;
        }
        return n;
    }

    @Test
    void lesRubansNeBrillentQuAllumes() throws IOException {
        for (String b : java.util.stream.Stream.concat(POSEES.stream(), MURALES.stream()).toList()) {
            assertEquals(0, lumineux(b + "_eteinte"), b);
            assertTrue(lumineux(b + "_active") > 0, b);
        }
    }

    /** Facade au nord : les filets de la bouche « gauche » partent vers +x (la gauche de qui la regarde), ceux de la « droite » vers -x. */
    @Test
    void gaucheEtDroiteNeSontPasDuMemeCote() throws IOException {
        assertTrue(bord("bouche_gauche_active", "to", true) > 16);
        assertTrue(bord("bouche_gauche_active", "from", false) >= 0);
        assertTrue(bord("bouche_droite_active", "from", false) < 0);
        assertTrue(bord("bouche_droite_active", "to", true) <= 16);
    }

    private static double bord(String nom, String cle, boolean max) throws IOException {
        double m = max ? -99 : 99;
        for (JsonElement e : modele("donjon:block/souffles/" + nom).getAsJsonArray("elements")) {
            double x = e.getAsJsonObject().getAsJsonArray(cle).get(0).getAsDouble();
            m = max ? Math.max(m, x) : Math.min(m, x);
        }
        return m;
    }

    @Test
    void butinEtTraductions() throws IOException {
        JsonObject fr = json(ASSETS.resolve("lang/fr_fr.json"));
        JsonObject en = json(ASSETS.resolve("lang/en_us.json"));
        for (String b : java.util.stream.Stream.concat(POSEES.stream(), MURALES.stream()).toList()) {
            JsonObject t = json(DATA.resolve("loot_table/blocks/" + b + ".json"));
            String nom = t.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString();
            assertEquals("donjon:" + b, nom);
            assertTrue(fr.has("block.donjon." + b), "fr : " + b);
            assertTrue(en.has("block.donjon." + b), "en : " + b);
        }
        assertTrue(fr.has("block.donjon.courant_air"));
        assertTrue(en.has("block.donjon.courant_air"));
        json(ASSETS.resolve("blockstates/courant_air.json"));
    }
}
