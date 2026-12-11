// [claude-build] Blocs de decor du Donjon de la Station (pompe, chaudiere, cadran) : chaque etat a son modele, chaque modele ses textures,
// chaque objet son modele, chaque bloc son butin et ses traductions (un fichier manquant ne donne en jeu qu'un cube violet-noir, sans
// erreur visible). Verifie aussi la regle des cubes lumineux (texture *_allume) et les formes tournees.
package fr.atelier.grappin;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class ModelesStationTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/donjon");
    private static final Path DATA = Path.of("src/main/resources/data/donjon");
    /** bloc -> sa propriete booleenne en plus de facing (ou null). */
    private static final Map<String, String> BLOCS = Map.ofEntries(Map.entry("pompe_station", "en_marche"), Map.entry("chaudiere", "allumee"),
            Map.entry("cadran", ""), Map.entry("douche", "coule"), Map.entry("lavabo", ""),
            // la refonte de la piscine (zone 1) : atelier/scripts/piscine_blocs.py
            Map.entry("plongeoir_planche", ""), Map.entry("plongeoir_pied", ""), Map.entry("ligne_eau", ""), Map.entry("echelle_bassin", ""),
            Map.entry("bouee", ""), Map.entry("transat_tete", ""), Map.entry("transat_pied", ""), Map.entry("chrono_mural", ""),
            Map.entry("grille_bonde", ""), Map.entry("cabine", "occupee"), Map.entry("lampe_cage", "allumee"),
            Map.entry("conduite_droit", ""), Map.entry("conduite_coude", ""), Map.entry("conduite_jonction", ""), Map.entry("conduite_bride", ""),
            Map.entry("filtre_sable", ""), Map.entry("armoire_elec", "allumee"), Map.entry("caillebotis", ""), Map.entry("hublot", ""),
            Map.entry("rotor_turbine", "marche"));

    private static JsonObject json(Path p) throws IOException {
        assertTrue(Files.exists(p), "absent : " + p);
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    private static JsonObject modele(String id) throws IOException {
        return json(ASSETS.resolve("models/" + id.substring(id.indexOf(':') + 1) + ".json"));
    }

    /** Les textures du modele existent, en 16 de large (16 de haut, ou une bande animee de 16 x 16n). */
    private static void texturesValides(JsonObject m) throws IOException {
        for (Map.Entry<String, JsonElement> t : m.getAsJsonObject("textures").entrySet()) {
            String v = t.getValue().getAsString();
            if (v.startsWith("#")) {
                continue;
            }
            Path p = ASSETS.resolve("textures/" + v.substring(v.indexOf(':') + 1) + ".png");
            assertTrue(Files.exists(p), "texture absente : " + p);
            BufferedImage img = ImageIO.read(p.toFile());
            assertEquals(16, img.getWidth(), p.toString());
            assertEquals(0, img.getHeight() % 16, p.toString());
        }
    }

    @Test
    void chaqueEtatAUnModeleValide() throws IOException {
        for (Map.Entry<String, String> b : BLOCS.entrySet()) {
            JsonObject variantes = json(ASSETS.resolve("blockstates/" + b.getKey() + ".json")).getAsJsonObject("variants");
            Set<String> attendus = new HashSet<>();
            for (String f : List.of("north", "east", "south", "west")) {
                if (b.getValue().isEmpty()) {
                    attendus.add("facing=" + f);
                } else {
                    attendus.add("facing=" + f + "," + b.getValue() + "=false");
                    attendus.add("facing=" + f + "," + b.getValue() + "=true");
                }
            }
            assertEquals(attendus, variantes.keySet(), b.getKey());
            for (Map.Entry<String, JsonElement> v : variantes.entrySet()) {
                texturesValides(modele(v.getValue().getAsJsonObject().get("model").getAsString()));
            }
        }
        texturesValides(modele("donjon:block/station/pompe_station_volant"));
    }

    @Test
    void chaqueObjetAUnModele() throws IOException {
        for (String b : BLOCS.keySet()) {
            JsonObject objet = json(ASSETS.resolve("models/item/" + b + ".json"));
            texturesValides(modele(objet.get("parent").getAsString()));
        }
    }

    @Test
    void echelleBassinEstGrimpable() throws IOException {
        JsonObject tag = json(Path.of("src/main/resources/data/minecraft/tags/block/climbable.json"));
        assertTrue(tag.getAsJsonArray("values").toString().contains("donjon:echelle_bassin"));
    }

    @Test
    void lampeLumineuseSeulementAllumee() throws IOException {
        assertEquals(0, lumineux("../piscine/lampe_cage_eteinte"));
        assertTrue(lumineux("../piscine/lampe_cage_allumee") > 0);
    }

    @Test
    void armoireLumineuseSeulementAllumee() throws IOException {
        assertEquals(0, lumineux("../piscine/armoire_elec_eteinte"));
        assertTrue(lumineux("../piscine/armoire_elec_allumee") > 0);
    }

    @Test
    void caillebotisPorteLeJoueur() {
        assertEquals(16.0, FormesStation.CAILLEBOTIS[0][4]);                 // le dessus a hauteur de bloc : on marche dessus comme sur une dalle haute
        assertTrue(FormesStation.CAILLEBOTIS[0][1] <= 13.0);
    }

    @Test
    void lueurSeulementAllume() throws IOException {
        assertEquals(0, lumineux("pompe_station_arret"));
        assertTrue(lumineux("pompe_station_marche") > 0);
        assertEquals(0, lumineux("chaudiere_eteinte"));
        assertTrue(lumineux("chaudiere_allumee") > 0);
    }

    private static int lumineux(String nom) throws IOException {
        int n = 0;
        for (JsonElement e : modele("donjon:block/station/" + nom).getAsJsonArray("elements")) {
            n += e.getAsJsonObject().has("neoforge_data") ? 1 : 0;
        }
        return n;
    }

    @Test
    void butinEtTraductions() throws IOException {
        JsonObject fr = json(ASSETS.resolve("lang/fr_fr.json"));
        JsonObject en = json(ASSETS.resolve("lang/en_us.json"));
        for (String b : BLOCS.keySet()) {
            JsonObject t = json(DATA.resolve("loot_table/blocks/" + b + ".json"));
            String nom = t.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString();
            assertEquals("donjon:" + b, nom);
            assertTrue(fr.has("block.donjon." + b), "fr : " + b);
            assertTrue(en.has("block.donjon." + b), "en : " + b);
        }
    }

    @Test
    void formesTournees() {
        double[] nord = {3, 0, 12.5, 13, 13.5, 16};                                  // le cadran, contre le mur sud
        assertArrayEquals(new double[] {0, 0, 3, 3.5, 13.5, 13}, StationLogique.tourner(nord, 1), 1e-9);    // mur a l'ouest
        assertArrayEquals(new double[] {3, 0, 0, 13, 13.5, 3.5}, StationLogique.tourner(nord, 2), 1e-9);   // mur au nord
        assertArrayEquals(new double[] {12.5, 0, 3, 16, 13.5, 13}, StationLogique.tourner(nord, 3), 1e-9);  // mur a l'est
    }

    /** Le banc (multipart) : son assise dans chaque orientation, et chaque pied seulement quand il n'est pas raccorde de ce cote. */
    @Test
    void bancMultipart() throws IOException {
        Set<String> vus = new HashSet<>();
        for (JsonElement e : json(ASSETS.resolve("blockstates/banc.json")).getAsJsonArray("multipart")) {
            JsonObject quand = e.getAsJsonObject().getAsJsonObject("when");
            String modele = e.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString();
            texturesValides(modele(modele));
            String cle = quand.get("facing").getAsString() + ":" + modele.substring(modele.lastIndexOf('/') + 1);
            if (modele.endsWith("pied_g")) {
                assertEquals("false", quand.get("joint_g").getAsString(), cle);
            } else if (modele.endsWith("pied_d")) {
                assertEquals("false", quand.get("joint_d").getAsString(), cle);
            } else {
                assertEquals(1, quand.size(), cle);
            }
            vus.add(cle);
        }
        assertEquals(12, vus.size());
        texturesValides(modele(json(ASSETS.resolve("models/item/banc.json")).get("parent").getAsString()));
        assertTrue(Files.exists(DATA.resolve("loot_table/blocks/banc.json")));
        assertTrue(json(ASSETS.resolve("lang/fr_fr.json")).has("block.donjon.banc"));
        assertTrue(json(ASSETS.resolve("lang/en_us.json")).has("block.donjon.banc"));
    }
}
