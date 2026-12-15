package fr.kodistan.interregne.rpg;

import fr.kodistan.interregne.rpg.niveau.MonteesEnAttente;
import fr.kodistan.interregne.rpg.niveau.MonteesEnAttente.Annonce;
import fr.kodistan.interregne.rpg.niveau.MonteesEnAttente.Montee;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Level-up detection by cache (docs/rpg-niveau.md): a level that went up is announced once, with "+N"; a refund or a
 * spent point is not a level-up.
 */
class MonteesEnAttenteTest
{
    private static final String CLASSE = "skill_tree_rpgs:class_skills";
    private static final String ARME = "skill_tree_rpgs:weapon_skills";

    private final MonteesEnAttente cache = new MonteesEnAttente();
    private final UUID joueur = UUID.randomUUID();

    @Test
    void threeLevelsAtOnceGiveOneAnnouncementOfThreePoints()
    {
        cache.initialiser(joueur, Map.of(CLASSE, 4), 0);
        final Annonce annonce = cache.comparer(joueur, Map.of(CLASSE, 7), 3).orElseThrow();
        assertEquals(List.of(new Montee(CLASSE, 4, 7)), annonce.montees());
        assertEquals(3, annonce.pointsGagnes());
        assertEquals(3, annonce.niveaux());
        // Nothing new afterwards: the cache followed
        assertTrue(cache.comparer(joueur, Map.of(CLASSE, 7), 3).isEmpty());
    }

    @Test
    void refundedPointsWithoutALevelAnnounceNothing()
    {
        cache.initialiser(joueur, Map.of(CLASSE, 4), 0);
        assertTrue(cache.comparer(joueur, Map.of(CLASSE, 4), 2).isEmpty());
        // And the refund is not counted in the next level-up's "+N"
        assertEquals(1, cache.comparer(joueur, Map.of(CLASSE, 5), 3).orElseThrow().pointsGagnes());
    }

    @Test
    void aLevelTakenAwayIsFollowedSilently()
    {
        cache.initialiser(joueur, Map.of(CLASSE, 9), 0);
        assertTrue(cache.comparer(joueur, Map.of(CLASSE, 2), 0).isEmpty());
        final Annonce annonce = cache.comparer(joueur, Map.of(CLASSE, 3), 1).orElseThrow();
        assertEquals(List.of(new Montee(CLASSE, 2, 3)), annonce.montees());
    }

    @Test
    void bothTreesUpTogetherMergeIntoOneAnnouncement()
    {
        cache.initialiser(joueur, Map.of(CLASSE, 6, ARME, 4), 0);
        final Annonce annonce = cache.comparer(joueur, Map.of(CLASSE, 7, ARME, 5), 2).orElseThrow();
        // Sorted by category id, so the client always lists them in the same order
        assertEquals(List.of(new Montee(CLASSE, 6, 7), new Montee(ARME, 4, 5)), annonce.montees());
        assertEquals(2, annonce.pointsGagnes());
    }

    @Test
    void aPointSpentInTheSameWindowStillShowsTheLevelsGained()
    {
        cache.initialiser(joueur, Map.of(ARME, 1), 1);
        // Two levels gained, but the player spent three points in the same second: unspent points went down
        assertEquals(2, cache.comparer(joueur, Map.of(ARME, 3), 0).orElseThrow().pointsGagnes());
    }

    @Test
    void anUnknownPlayerOrANewCategoryIsOnlyRecorded()
    {
        assertTrue(cache.comparer(joueur, Map.of(CLASSE, 12), 5).isEmpty());
        assertTrue(cache.connait(joueur));
        // A category unlocked since the last look has no "before": recorded, not announced
        assertTrue(cache.comparer(joueur, Map.of(CLASSE, 12, ARME, 3), 5).isEmpty());
        assertEquals(1, cache.comparer(joueur, Map.of(CLASSE, 12, ARME, 4), 6).orElseThrow().pointsGagnes());
    }

    @Test
    void aForgottenPlayerStartsOverWithoutAnnouncement()
    {
        cache.initialiser(joueur, Map.of(CLASSE, 1), 0);
        cache.oublier(joueur);
        assertFalse(cache.connait(joueur));
        final Optional<Annonce> apresReconnexion = cache.comparer(joueur, Map.of(CLASSE, 8), 7);
        assertTrue(apresReconnexion.isEmpty());
    }
}
