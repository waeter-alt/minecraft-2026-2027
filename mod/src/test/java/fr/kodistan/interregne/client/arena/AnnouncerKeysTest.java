package fr.kodistan.interregne.client.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The announcer's table (spec 6.2): multi-kills up to the sextuple, series, and the hook for the arena entry.
 */
class AnnouncerKeysTest
{
    @Test
    void folderNamesLoseTheirAccents()
    {
        assertEquals("doublee", AnnouncerKeys.key("doublée"));
        assertEquals("legendaire", AnnouncerKeys.key("légendaire"));
        assertEquals("un_ennemi_est_legendaire", AnnouncerKeys.key("un_ennemi_est_légendaire"));
        assertEquals("meurtre_en_serie_ennemie", AnnouncerKeys.key("meurtre_en_série_ennemie"));
        assertEquals("bienvenue_dans_la_breche_de_cristal", AnnouncerKeys.key("bienvenue_dans_la_brèche_de_cristal"));
        assertEquals("l_ennemi_est_un_dieu", AnnouncerKeys.key("L'ennemi est un dieu"));
        assertEquals("annonce.carnage", AnnouncerKeys.event("carnage"));
    }

    @Test
    void multiKillsForBothSides()
    {
        assertEquals("doublee", AnnouncerKeys.kill(2, 2, true));
        assertEquals("doublee_ennemie", AnnouncerKeys.kill(2, 2, false));
        assertEquals("triplee", AnnouncerKeys.kill(3, 3, true));
        assertEquals("triplee_ennemie", AnnouncerKeys.kill(3, 3, false));
        assertEquals("quadruple", AnnouncerKeys.kill(4, 4, true));
        assertEquals("quadruple_ennemi", AnnouncerKeys.kill(4, 4, false));
    }

    @Test
    void fiveIsTheQuintupleSixAndMoreTheSextuple()
    {
        assertEquals("quintuple", AnnouncerKeys.kill(5, 5, true));
        assertEquals("quintuple_ennemi", AnnouncerKeys.kill(5, 5, false));
        assertEquals("sextuple", AnnouncerKeys.kill(6, 6, true));
        assertEquals("sextuple_ennemi", AnnouncerKeys.kill(6, 6, false));
        assertEquals("sextuple", AnnouncerKeys.kill(9, 9, true), "past six, still a sextuple");
    }

    @Test
    void theSextupleIsOnlyForSixAndTheUnusedClipsNeverPlay()
    {
        for (int multi = 0; multi <= 8; multi++)
        {
            for (int streak = 0; streak <= 12; streak++)
            {
                for (final boolean mine : new boolean[] {true, false})
                {
                    final String key = AnnouncerKeys.kill(multi, streak, mine);
                    assertEquals(multi >= 6, key != null && key.startsWith("sextuple"), multi + "/" + streak);
                    assertFalse(key != null && (key.equals("ace") || key.startsWith("bienvenue")), "unused clip: " + key);
                }
            }
        }
    }

    @Test
    void streaksForBothSides()
    {
        assertNull(AnnouncerKeys.kill(0, 1, true));
        assertNull(AnnouncerKeys.kill(0, 2, false));
        assertNull(AnnouncerKeys.kill(0, 3, true), "a streak of 3 has no clip for the killer's side");
        assertEquals("meurtre_en_serie_ennemie", AnnouncerKeys.kill(0, 3, false));
        assertEquals("carnage", AnnouncerKeys.kill(0, 4, true));
        assertEquals("carnage_ennemi", AnnouncerKeys.kill(0, 4, false));
        assertEquals("invincible", AnnouncerKeys.kill(0, 5, true));
        assertEquals("un_ennemi_est_invincible", AnnouncerKeys.kill(0, 5, false));
        assertEquals("domination", AnnouncerKeys.kill(0, 6, true));
        assertEquals("un_ennemi_domine", AnnouncerKeys.kill(0, 6, false));
        assertEquals("divin", AnnouncerKeys.kill(0, 7, true));
        assertEquals("l_ennemi_est_un_dieu", AnnouncerKeys.kill(0, 7, false));
        assertEquals("legendaire", AnnouncerKeys.kill(0, 8, true));
        assertEquals("un_ennemi_est_legendaire", AnnouncerKeys.kill(0, 15, false));
    }

    @Test
    void theMultiKillWinsOverTheStreak()
    {
        assertEquals("doublee", AnnouncerKeys.kill(2, 6, true));
        assertEquals("triplee_ennemie", AnnouncerKeys.kill(3, 9, false));
    }

    @Test
    void sameClipForEveryoneAndArenaEntry()
    {
        assertEquals("premier_sang", AnnouncerKeys.firstBlood());
        assertEquals("interruption", AnnouncerKeys.shutdown());
        assertEquals("entree_portes", AnnouncerKeys.entry("portes"));
        assertEquals("entree_foret_torturee", AnnouncerKeys.entry("Forêt torturée"));
    }
}
