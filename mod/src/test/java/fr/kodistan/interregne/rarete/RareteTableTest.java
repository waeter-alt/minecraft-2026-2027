package fr.kodistan.interregne.rarete;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La table de relecture (docs/raretes/table.tsv) et la data map disent la même chose. La table n'existe qu'après la
 * première génération dans le client (tâche T8 du chantier B2c) : d'ici là, le test est ignoré, pas vert.
 */
class RareteTableTest {
    private static final String EN_TETE = "id\tmod\trarete\tregle\tprix\tdouteux";

    @Test
    void tableEtDataMapConcordent() throws IOException {
        final Path table = RareteDataMapTest.trouverOuNull(RaretesCommande.TABLE);
        Assumptions.assumeTrue(table != null, "docs/raretes/table.tsv pas encore générée (/interregne raretes generer)");

        final List<String> lignes = Files.readAllLines(table, StandardCharsets.UTF_8).stream()
                .filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        assertTrue(!lignes.isEmpty(), "table.tsv vide");
        assertEquals(EN_TETE, lignes.get(0), "en-tête de table.tsv");

        final Set<String> ids = new HashSet<>();
        final Set<String> nonCommuns = new HashSet<>();
        for (final String ligne : lignes.subList(1, lignes.size())) {
            final String[] c = ligne.split("\t", -1);
            assertEquals(6, c.length, "colonnes de « " + ligne + " »");
            assertTrue(ids.add(c[0]), "objet en double dans la table : " + c[0]);
            assertEquals(c[0].substring(0, c[0].indexOf(':')), c[1], c[0] + " : colonne mod");
            final Rarete r = Rarete.parId(c[2]);
            assertNotNull(r, c[0] + " : rareté inconnue « " + c[2] + " »");
            if (r != Rarete.COMMUN) nonCommuns.add(c[0]);
        }
        assertTrue(ids.contains("minecraft:stone"), "la table doit couvrir tout le registre (minecraft:stone absent)");

        final Map<String, Rarete> dataMap = RareteDataMapTest.lire();
        assertEquals(new java.util.TreeSet<>(nonCommuns), new java.util.TreeSet<>(dataMap.keySet()),
                "les non communs de la table et les entrées de la data map diffèrent");
        for (final String ligne : lignes.subList(1, lignes.size())) {
            final String[] c = ligne.split("\t", -1);
            if (dataMap.containsKey(c[0])) assertEquals(dataMap.get(c[0]).id(), c[2], c[0] + " : table et data map diffèrent");
        }
    }
}
