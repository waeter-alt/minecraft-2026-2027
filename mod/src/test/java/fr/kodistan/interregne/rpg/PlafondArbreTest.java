package fr.kodistan.interregne.rpg;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Duncan's rule (2026-12-21): a player can invest in two full class paths at most, and weapon skills have no limit.
 * A class path of Skill Tree RPG holds 28 nodes, 12 of which are the losing side of an either/or choice: 16 points.
 */
class PlafondArbreTest
{
    private static final String BASE = "/data/skill_tree_rpgs/puffish_skills/categories/";
    private static final int POINTS_PAR_VOIE = 16;
    private static final int NIVEAU_MAX_ATTENDU = 2 * POINTS_PAR_VOIE;

    private static String lire(final String fichier) throws IOException
    {
        try (InputStream in = PlafondArbreTest.class.getResourceAsStream(BASE + fichier))
        {
            assertTrue(in != null, fichier + " absent");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void classesPlafonneesADeuxVoiesCompletes() throws IOException
    {
        final Matcher m = Pattern.compile("\"spent_points_limit\"\\s*:\\s*(\\d+)").matcher(lire("class_skills/category.json"));
        assertTrue(m.find(), "plafond de classe absent");
        assertEquals(2 * POINTS_PAR_VOIE, Integer.parseInt(m.group(1)));
        assertTrue(lire("class_skills/category.json").contains("\"exclusive_root\": false"), "les voies doivent rester cumulables");
    }

    @Test
    void armesSansLimite() throws IOException
    {
        assertFalse(lire("weapon_skills/category.json").contains("spent_points_limit"));
    }

    @Test
    void deuxVoiesAtteignablesSansEtreImmediates() throws IOException
    {
        final Matcher m = Pattern.compile("min\\(\\(level \\* (\\d+)\\) \\^ ([\\d.]+) \\+ (\\d+), (\\d+)\\)").matcher(lire("class_skills/experience.json"));
        assertTrue(m.find(), "courbe d'XP illisible");
        final double a = Double.parseDouble(m.group(1)), p = Double.parseDouble(m.group(2)), b = Double.parseDouble(m.group(3)), cap = Double.parseDouble(m.group(4));
        double total = 0;
        for (int niveau = 0; niveau < NIVEAU_MAX_ATTENDU; niveau++)
        {
            total += Math.min(Math.pow(niveau * a, p) + b, cap);
        }
        // Un zombie vaut ~5,5 XP : de 30 000 à 60 000 XP, des semaines de jeu et pas une soirée.
        assertTrue(total >= 30_000 && total <= 60_000, "XP pour " + NIVEAU_MAX_ATTENDU + " niveaux : " + total);
    }
}
