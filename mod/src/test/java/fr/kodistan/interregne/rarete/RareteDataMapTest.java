package fr.kodistan.interregne.rarete;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** La data map interregne:rarete écrite par le générateur (ou sa version d'attente) se lit et respecte ses règles. */
class RareteDataMapTest {

    /** Le répertoire de travail des tests unitaires n'est pas mod/ : on remonte jusqu'au fichier cherché (chemin depuis mod/). */
    static Path trouver(Path relatif) {
        final Path p = trouverOuNull(relatif);
        if (p == null) throw new IllegalStateException(relatif + " introuvable depuis " + Path.of("").toAbsolutePath());
        return p;
    }

    static Path trouverOuNull(Path relatif) {
        Path classes = null;
        try {
            classes = Path.of(RareteDataMapTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (Exception ignored) {
            // on se contente du répertoire de travail
        }
        for (final Path depart : new Path[]{Path.of("").toAbsolutePath(), classes}) {
            for (Path dir = depart; dir != null; dir = dir.getParent()) {
                // mod/ est le dossier qui porte les corrections : le fichier cherché s'y résout, qu'il existe ou non
                if (Files.isRegularFile(dir.resolve(RaretesCommande.CORRECTIONS))) {
                    final Path p = dir.resolve(relatif);
                    return Files.isRegularFile(p) ? p : null;
                }
            }
        }
        return null;
    }

    /** Lit la data map : id → rareté, en vérifiant chaque entrée au passage. */
    static Map<String, Rarete> lire() throws IOException {
        final Path fichier = trouver(RaretesCommande.DATA_MAP);
        final JsonObject racine;
        try (Reader r = Files.newBufferedReader(fichier, StandardCharsets.UTF_8)) {
            racine = JsonParser.parseReader(r).getAsJsonObject();
        }
        assertTrue(racine.has("values") && racine.get("values").isJsonObject(), "rarete.json : objet « values » attendu");
        final Map<String, Rarete> map = new LinkedHashMap<>();
        for (final Map.Entry<String, JsonElement> e : racine.getAsJsonObject("values").entrySet()) {
            final String id = e.getKey();
            assertTrue(id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), "identifiant invalide : " + id);
            final String ns = id.substring(0, id.indexOf(':'));
            final JsonElement v = e.getValue();
            final String valeur;
            if (v.isJsonPrimitive()) {
                valeur = v.getAsString();
            } else {
                final JsonObject o = v.getAsJsonObject();
                assertTrue(o.has("value"), id + " : champ « value » manquant");
                valeur = o.get("value").getAsString();
            }
            if (!ns.equals("minecraft") && !ns.equals("interregne")) verifierCondition(id, v);
            final Rarete rarete = Rarete.parId(valeur);
            assertNotNull(rarete, id + " : rareté inconnue « " + valeur + " »");
            assertNotEquals(Rarete.COMMUN, rarete, id + " : une entrée commune n'a rien à faire dans la data map");
            map.put(id, rarete);
        }
        return map;
    }

    private static void verifierCondition(String id, JsonElement v) {
        if (!v.isJsonObject() || !v.getAsJsonObject().has("neoforge:conditions")) {
            fail(id + " : une entrée hors minecraft/interregne doit porter sa condition neoforge:item_exists");
        }
        final JsonArray conditions = v.getAsJsonObject().getAsJsonArray("neoforge:conditions");
        for (final JsonElement c : conditions) {
            final JsonObject o = c.getAsJsonObject();
            if ("neoforge:item_exists".equals(o.get("type").getAsString()) && id.equals(o.get("item").getAsString())) return;
        }
        fail(id + " : condition neoforge:item_exists sur ce même objet attendue");
    }

    @Test
    void seLitSansValeurInconnueNiCommun() throws IOException {
        assertTrue(!lire().isEmpty(), "rarete.json est vide");
    }

    @Test
    void objetsDeDonjonLegendaires() throws IOException {
        final Map<String, Rarete> map = lire();
        for (final String id : new String[]{"donjon:grappin", "donjon:paravoile", "donjon:cape_lestee"}) {
            assertEquals(Rarete.LEGENDAIRE, map.get(id), id + " doit être légendaire");
        }
    }
}
