package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.hud.InterregneHud.Compteur;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When the visit of the counters opens, and where it comes back to.
 */
class VisiteTest
{
    private static final Visite.Moment CALME = new Visite.Moment(true, false, true, true, false, false, false, false, false, false, false);

    private static boolean ouvre(final Visite visite, final Visite.Moment moment, final int ticks)
    {
        for (int i = 0; i < ticks; i++)
        {
            if (visite.tick(moment))
            {
                return true;
            }
        }
        return false;
    }

    @Test
    void opensOnceTheMomentIsQuiet()
    {
        final Visite visite = new Visite();
        assertFalse(ouvre(visite, CALME, Visite.CALME - 1));
        assertTrue(visite.tick(CALME));
        // Closed at once by an enemy (seen in game, 2026-12-20): not back the next tick
        assertFalse(ouvre(visite, CALME, Visite.CALME - 1));
        assertTrue(visite.tick(CALME));
    }

    /** The war act runs through the card's pauses: the messenger's arrival must not be cut (G8). */
    @Test
    void neverDuringTheWarAct()
    {
        assertTrue(Visite.attend(false, fr.kodistan.interregne.tutorial.Parcours.byId(fr.kodistan.interregne.tutorial.Parcours.DEFENSE)));
        assertTrue(Visite.attend(false, fr.kodistan.interregne.tutorial.Parcours.byId(fr.kodistan.interregne.tutorial.Parcours.VENGEANCE)));
        assertTrue(Visite.attend(true, null));
        assertFalse(Visite.attend(false, fr.kodistan.interregne.tutorial.Parcours.byId(fr.kodistan.interregne.tutorial.Parcours.GARNISON)));
        assertFalse(Visite.attend(false, null));
    }

    /** The assault's clock, as {@code WarAssaults.updateClock} writes it. */
    @Test
    void theAssaultIsReadOnItsBar()
    {
        final String barre = "⚔ Assaut sur Grisemont — 4:59 · prise des ruines 12 %";
        assertTrue(Visite.assaut(barre));
        assertTrue(Visite.assautSur(barre, "Grisemont"));
        assertFalse(Visite.assautSur(barre, "Gris"), "un nom qui commence pareil");
        assertFalse(Visite.assautSur(barre, ""), "sans ville rivale");
        assertFalse(Visite.assaut("Hôtel de ville"));
    }

    @Test
    void neverOpensWhenSeenPassedOrBeforeTheFirstGold()
    {
        assertFalse(ouvre(new Visite(), new Visite.Moment(true, true, true, true, false, false, false, false, false, false, false), 1000), "déjà vue");
        assertFalse(ouvre(new Visite(), new Visite.Moment(false, false, true, true, false, false, false, false, false, false, false), 1000), "tuto passé");
        assertFalse(ouvre(new Visite(), new Visite.Moment(true, false, false, true, false, false, false, false, false, false, false), 1000), "pas encore d'or");
    }

    @Test
    void waitsForEachThingInTheWayThenOpens()
    {
        final List<Visite.Moment> genes = List.of(
          new Visite.Moment(true, false, true, false, false, false, false, false, false, false, false),
          new Visite.Moment(true, false, true, true, true, false, false, false, false, false, false),
          new Visite.Moment(true, false, true, true, false, true, false, false, false, false, false),
          new Visite.Moment(true, false, true, true, false, false, true, false, false, false, false),
          new Visite.Moment(true, false, true, true, false, false, false, true, false, false, false),
          new Visite.Moment(true, false, true, true, false, false, false, false, true, false, false),
          new Visite.Moment(true, false, true, true, false, false, false, false, false, true, false),
          // A task to do on the card (G8)
          new Visite.Moment(true, false, true, true, false, false, false, false, false, false, true));
        for (final Visite.Moment gene : genes)
        {
            final Visite visite = new Visite();
            assertFalse(ouvre(visite, CALME, Visite.CALME - 1));
            assertFalse(ouvre(visite, gene, 1000), gene.toString());
            assertFalse(ouvre(visite, CALME, Visite.CALME - 1), "le calme se recompte");
            assertTrue(visite.tick(CALME), gene.toString());
        }
    }

    /** Two pauses due together: the second counts its own quiet from the end of the first. */
    @Test
    void anotherPauseOpeningStartsTheQuietAgain()
    {
        final Visite visite = new Visite(1);
        assertFalse(ouvre(visite, CALME, Visite.CALME - 1));
        visite.deranger();
        assertFalse(ouvre(visite, CALME, Visite.CALME - 1));
        assertTrue(visite.tick(CALME));
    }

    @Test
    void aBlowAnAssaultOrAnArenaClosesIt()
    {
        assertFalse(CALME.danger());
        assertTrue(new Visite.Moment(true, false, true, true, true, false, true, false, false, false, false).danger());
        assertTrue(new Visite.Moment(true, false, true, true, true, false, false, true, false, false, false).danger());
        assertTrue(new Visite.Moment(true, false, true, true, true, false, false, false, true, false, false).danger());
    }

    @Test
    void comesBackAtTheSameBubbleAndEndsAtTheLast()
    {
        final Visite visite = new Visite();
        assertTrue(visite.suivant());
        assertTrue(visite.suivant());
        // Closed by a blow: it waits for the quiet again, and stands where it was
        assertTrue(ouvre(visite, CALME, Visite.CALME));
        assertEquals(2, visite.etape());
        while (visite.suivant())
        {
        }
        assertEquals(Visite.NOMBRE - 1, visite.etape());
        visite.recommencer();
        assertEquals(0, visite.etape());
    }

    @Test
    void bubblesFollowTheOrderAsked()
    {
        final List<Visite.Etape> etapes = Visite.etapes(0.02);
        assertEquals(Visite.NOMBRE, etapes.size());
        assertEquals(List.of(Compteur.INFLUENCE, Compteur.REGIONALE, Compteur.BOURSE, Compteur.IMPERIALE),
          etapes.stream().map(Visite.Etape::compteur).toList());
        assertTrue(etapes.stream().allMatch(e -> e.texte().chars().filter(c -> c == '.').count() <= 2), "deux phrases au plus");
    }

    @Test
    void theFeeIsTheConfigs()
    {
        assertTrue(Visite.etapes(0.02).get(3).texte().contains("2\u00a0%"));
        assertTrue(Visite.etapes(0.025).get(3).texte().contains("2,5\u00a0%"));
        assertTrue(Visite.etapes(0).get(3).texte().contains("sans frais"));
    }
}
