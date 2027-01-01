package fr.kodistan.interregne.admin;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The stable ids of the actions, their bounds, and the cleaning of the announcement. */
class AdminActionTest
{
    /** An id whose action is gone: never given to another one. */
    private static final String RETIRED = "";

    /** Frozen: a client of another version must never trigger another action. Append, never renumber. */
    private static final List<String> FROZEN = List.of("MODE", "TP_CITE", "TP_VILLE", "TP_ARENE", "TP_DONJON", "TP_JOUEUR", "JOUR_SUIVANT", "DIME",
      "FINIR_CHANTIER", "DON_COURONNES", "DON_INFLUENCE", "DON_CAISSES", "TUTO_REJOUER", "TUTO_PASSER", "MANNEQUIN", "ARENE_OUVRIR", "ARENE_FERMER",
      "ARENE_AUTO", "ARENE_EVENEMENT", "GUERRE_FIN", "BOUCLIER_POSER", "BOUCLIER_RETIRER", "DONJON_VIDER_FILE", "DONJON_RAMENER", "ANNONCE", "PAUSE",
      "REPRISE", "JOUEUR_TEST", "REDEVENIR_INTENDANT", "ARRIVEE_CITE", "RANGER_TABLETTE", "ESTRADE_COIN", "PUBLIC_ASSIS", "PUBLIC_LIBERER", "PLACES",
      "GUERRE_DECLARER", "GUERRE_OUVRIR", "ASSAUT_LANCER", "ASSAUT_FINIR", "ALLIANCE_POSER", "ALLIANCE_ROMPRE", "RETRAIT_INFLUENCE",
      "JOUEUR_FAIRE_VENIR", "JOUEUR_KIT", "JOUEUR_RETIRER", RETIRED, "JOUEUR_AJOUTER", "NIVEAU_HDV", "VITESSE",
      "ARENE_SORTIR");

    @Test
    void idsAreUniqueAndFrozen()
    {
        final Set<Integer> ids = new HashSet<>();
        for (final AdminAction a : AdminAction.values())
        {
            assertTrue(ids.add(a.id()), "duplicate id " + a.id());
            assertSame(a, AdminAction.byId(a.id()));
        }
        for (int i = 0; i < FROZEN.size(); i++)
        {
            final AdminAction action = AdminAction.byId(i);
            assertEquals(FROZEN.get(i), action == null ? RETIRED : action.name(), "id " + i);
        }
        assertEquals(FROZEN.size() - 1, AdminAction.values().length);
        assertNull(AdminAction.byId(-1));
        assertNull(AdminAction.byId(FROZEN.size()));
    }

    @Test
    void boundsOfN()
    {
        assertTrue(AdminAction.DON_INFLUENCE.accepts(1));
        assertTrue(AdminAction.DON_INFLUENCE.accepts(10_000));
        assertFalse(AdminAction.DON_INFLUENCE.accepts(0));
        assertFalse(AdminAction.DON_INFLUENCE.accepts(10_001));
        assertFalse(AdminAction.DON_COURONNES.accepts(-5));
        assertFalse(AdminAction.DON_COURONNES.accepts(1_000_001));
        assertFalse(AdminAction.DON_CAISSES.accepts(4097));
        assertFalse(AdminAction.BOUCLIER_POSER.accepts(59));
        assertTrue(AdminAction.BOUCLIER_POSER.accepts(7 * 24 * 3600));
        assertFalse(AdminAction.BOUCLIER_POSER.accepts(7 * 24 * 3600 + 1));
        assertFalse(AdminAction.MODE.accepts(4));
        assertFalse(AdminAction.GUERRE_FIN.accepts(3));
        assertFalse(AdminAction.TP_CITE.accepts(1));
        assertTrue(AdminAction.FINIR_CHANTIER.accepts(Long.MIN_VALUE));
        assertTrue(Arrays.stream(AdminAction.values()).filter(AdminAction::needsTown).count() >= 9);
    }

    @Test
    void theAnnouncementIsCleaned()
    {
        assertEquals("Fête ce soir sur la place", AdminText.clean("  Fête §ace soir\nsur  la\r\nplace  ", 60));
        assertEquals("", AdminText.clean("§a§l", 60));
        assertEquals("", AdminText.clean(null, 60));
        assertEquals(AdminText.TITRE_MAX, AdminText.clean("x".repeat(500), AdminText.TITRE_MAX).length());
        assertEquals("a b", AdminText.clean("a\tb\u0007", 60));
    }
}
