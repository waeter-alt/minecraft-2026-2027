package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.client.arena.ZoneStyle;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The match screen's one place for messages, what each event says, and the panel's states. */
class AnnoncesTest
{
    private static final UUID MOI = UUID.randomUUID();
    private static final UUID AUTRE = UUID.randomUUID();

    private final Annonces file = new Annonces();

    private static Annonce simple(final Annonce.Sorte sorte)
    {
        return Annonce.de(sorte, "", 0xFFFFFF, Component.literal(sorte.name()), null);
    }

    private static ArenaEventPayload event(final ArenaEventPayload.Kind kind, final int serie, final int multi)
    {
        return new ArenaEventPayload(kind, MOI, "moi", 1, AUTRE, "autre", 2, serie, multi, false, true);
    }

    private static String cle(final Component texte)
    {
        return texte.getContents() instanceof TranslatableContents contents ? contents.getKey() : texte.getString();
    }

    @Test
    void oneMessageAtATimeInTheOrderTheyCame()
    {
        final Annonce kill = simple(Annonce.Sorte.ELIMINATION);
        final Annonce coffre = simple(Annonce.Sorte.COFFRE);
        file.offrir(kill, 0, false);
        file.offrir(coffre, 10, false);
        assertSame(kill, file.courante());
        file.avancer(1999);
        assertSame(kill, file.courante());
        file.avancer(2000);
        assertSame(coffre, file.courante());
        file.avancer(2000 + 2600);
        assertNull(file.courante());
    }

    @Test
    void theNoticeComesBackAfterAShortMessage()
    {
        // The notice is no message of the line: it shows whenever the line has nothing
        assertNull(file.courante());
        file.offrir(simple(Annonce.Sorte.ELIMINATION), 5000, true);
        assertNotNull(file.courante(), "a kill during the notice is shown at once");
        file.avancer(7000);
        assertNull(file.courante(), "and the notice has the place again");
    }

    @Test
    void anOldMessageIsThrownAwayExceptTheBountyOnOneself()
    {
        file.offrir(simple(Annonce.Sorte.ARENE), 0, false);
        file.offrir(simple(Annonce.Sorte.PRIME), 100, false);
        final Annonce prime = simple(Annonce.Sorte.PRIME_MOI);
        file.offrir(prime, 110, false);
        file.offrir(simple(Annonce.Sorte.COFFRE), 120, false);
        file.avancer(3500);
        assertSame(prime, file.courante());
        assertEquals(0, file.attendent());
    }

    @Test
    void theArenaNameComesFirstAndAnItemOnlyWhenTheplaceIsFree()
    {
        file.offrir(simple(Annonce.Sorte.ELIMINATION), 0, false);
        file.offrir(simple(Annonce.Sorte.COFFRE), 1, false);
        final Annonce arene = simple(Annonce.Sorte.ARENE);
        file.offrir(arene, 2, false);
        file.offrir(simple(Annonce.Sorte.OBJET), 3, false);
        assertEquals(2, file.attendent(), "the item is not kept for later");
        file.avancer(2000);
        assertSame(arene, file.courante());

        file.vider();
        file.offrir(simple(Annonce.Sorte.OBJET), 9000, true);
        assertNull(file.courante(), "not over a notice");
        file.offrir(simple(Annonce.Sorte.OBJET), 9000, false);
        assertNotNull(file.courante());
    }

    @Test
    void aKillItsBountyItsGainsAndItsSeriesAreOneMessage()
    {
        file.offrir(SuiviMatch.pour(event(ArenaEventPayload.Kind.KILL, 5, 1), true, true, false), 0, false);
        file.gain(false, 5, 2);
        file.offrir(SuiviMatch.pour(event(ArenaEventPayload.Kind.BOUNTY, 0, 0), true, true, false), 3, false);
        file.gain(false, 7, 4);
        assertTrue(file.recompense(Component.literal("munitions"), 5));
        final Annonce une = file.courante();
        assertNotNull(une);
        assertEquals("interregne.arena.announce.bounty", cle(une.titre()));
        assertEquals("munitions", une.sous().getString());
        assertEquals(12, une.gain());
        assertEquals(0, file.attendent());
        file.gain(false, 9, 2000);
        assertEquals(12, une.gain(), "a later gain is another kill's");
    }

    @Test
    void aCaptureTakesTheGainPaidJustBefore()
    {
        file.gain(true, 6, 0);
        file.offrir(SuiviMatch.pour(ArenaEventPayload.objective(MOI, "moi", 1, "forge"), true, true, true), 1, false);
        assertEquals(6, file.courante().gain());
        assertNull(file.courante().sous(), "the panel said what it gives until it was taken");
    }

    @Test
    void aCaptureThatPaysNothingStillSaysWhatItGives()
    {
        // The panel said « aucun gain » in the place of the effect
        file.offrir(SuiviMatch.pour(ArenaEventPayload.objective(MOI, "moi", 1, "forge"), true, true, true), 0, false);
        assertEquals("interregne.arena.objective.forge.effect", cle(file.courante().sous()));
    }

    @Test
    void theFlameIsGivenATimeOnlyWhenItIsKnown()
    {
        final Objectifs.Evenement panne = new Objectifs.Evenement("panne", ArenaGimmickPayload.REST, 1000);
        assertEquals(1000, Objectifs.avantPanne(panne));
        assertEquals(140, Objectifs.avantPanne(new Objectifs.Evenement("panne", ArenaGimmickPayload.WARNING, 140)));
        assertEquals(0, Objectifs.avantPanne(new Objectifs.Evenement("panne", ArenaGimmickPayload.ACTIVE, 300)), "what is left of it");
        assertEquals(0, Objectifs.avantPanne(new Objectifs.Evenement("frenesie", ArenaGimmickPayload.REST, 300)));
        assertEquals(0, Objectifs.avantPanne(null));
        assertEquals("interregne.arena.match.in", cle(EtatObjectif.PREMIERE_PANNE.precision("flamme", 50, "", false)));
        assertEquals("interregne.arena.match.first_blackout", cle(EtatObjectif.PREMIERE_PANNE.precision("flamme", 0, "", false)));
    }

    @Test
    void anEnemyCaptureIsRedWithoutAGainAndSaysWhatItChanges()
    {
        final Annonce ennemie = SuiviMatch.pour(ArenaEventPayload.objective(AUTRE, "autre", 2, "forge"), false, false, true);
        assertEquals(SuiviMatch.ROUGE, ennemie.couleur());
        assertEquals("interregne.arena.match.announce.enemy", cle(ennemie.titre()));
        assertEquals("interregne.arena.match.against.forge", cle(ennemie.sous()));
        file.gain(true, 6, 0);
        file.offrir(ennemie, 1, false);
        file.gain(true, 6, 2);
        assertEquals(0, file.courante().gain());
    }

    @Test
    void theEffectIsToldOnlyToThoseWhoGetIt()
    {
        final ArenaEventPayload forge = ArenaEventPayload.objective(AUTRE, "allie", 1, "forge");
        assertEquals("allie", SuiviMatch.pour(forge, false, true, false).sous().getString(), "away from the circle: who took it");
        assertEquals("interregne.arena.objective.forge.effect", cle(SuiviMatch.pour(forge, false, true, true).sous()));
        final ArenaEventPayload noyau = ArenaEventPayload.objective(AUTRE, "allie", 1, "noyau");
        assertEquals("interregne.arena.objective.noyau.effect", cle(SuiviMatch.pour(noyau, false, true, false).sous()), "for the whole side");
    }

    @Test
    void aPlainKillIsToldToItsAuthorOnly()
    {
        assertNotNull(SuiviMatch.pour(event(ArenaEventPayload.Kind.KILL, 1, 1), true, true, false));
        assertNull(SuiviMatch.pour(event(ArenaEventPayload.Kind.KILL, 1, 1), false, true, false));
        assertNull(SuiviMatch.pour(event(ArenaEventPayload.Kind.TRAP_KILL, 1, 1), true, true, false));
        assertEquals(SuiviMatch.ROUGE, SuiviMatch.pour(event(ArenaEventPayload.Kind.KILL, 3, 1), false, false, false).couleur());
    }

    @Test
    void thePanelTellsWhatToDoInEachState()
    {
        assertEquals(EtatObjectif.LIBRE, zone(false, false, false, false, 0, false));
        assertEquals(EtatObjectif.PRENDS, zone(false, false, false, true, 1, true));
        assertEquals(EtatObjectif.PRENDS, zone(false, true, true, true, 1, true));
        assertEquals(EtatObjectif.REPRENDS, zone(false, true, false, true, 1, true));
        assertEquals(EtatObjectif.AIDE, zone(false, true, true, false, 1, true));
        assertEquals(EtatObjectif.AIDE, zone(false, true, false, false, 1, true), "an ally empties the enemy's bar");
        assertEquals(EtatObjectif.ENNEMI, zone(false, true, false, false, 1, false));
        assertEquals(EtatObjectif.ENNEMI, zone(false, true, true, false, 1, false), "an enemy empties ours");
        assertEquals(EtatObjectif.LIBRE, zone(false, true, false, false, 0, false), "left by everyone, the bar only goes down");
        assertEquals(EtatObjectif.CONTESTE_DEDANS, zone(true, true, true, true, 2, true));
        assertEquals(EtatObjectif.CONTESTE_DEHORS, zone(true, true, true, false, 2, true));
        // Without the server's count
        assertEquals(EtatObjectif.ENNEMI, zone(false, true, false, false, -1, false));
        assertEquals(EtatObjectif.LIBRE, zone(false, false, false, false, -1, false));
        for (final EtatObjectif etat : EtatObjectif.values())
        {
            assertEquals(0xFF000000 | etat.style().rgb(), etat.couleur());
            assertFalse(cle(etat.consigne("forge")).isEmpty());
        }
        assertEquals(ZoneStyle.State.CONTESTED, EtatObjectif.CONTESTE_DEDANS.style());
    }

    private static EtatObjectif zone(final boolean conteste, final boolean tenu, final boolean aMoi, final boolean dedans, final int camps, final boolean mien)
    {
        return EtatObjectif.de(new EtatObjectif.Situation("zone", false, conteste, tenu, aMoi, dedans, camps, mien, false, false));
    }

    @Test
    void theHillOneStandsInIsFollowedThenTheNearest()
    {
        final EtatObjectif.Candidat loin = new EtatObjectif.Candidat(false, false, 30);
        final EtatObjectif.Candidat pres = new EtatObjectif.Candidat(false, false, 27);
        assertEquals(1, EtatObjectif.suivi(List.of(loin, pres), -1));
        assertEquals(0, EtatObjectif.suivi(List.of(loin, pres), 0), "no flicker halfway");
        assertEquals(0, EtatObjectif.suivi(List.of(new EtatObjectif.Candidat(true, false, 3), pres), 1));
        assertEquals(1, EtatObjectif.suivi(List.of(new EtatObjectif.Candidat(false, true, 5), loin), 0), "an open one before one to come");
    }

    @Test
    void theBarRunsOnBetweenTwoPackets()
    {
        final BarreLissee barre = new BarreLissee();
        final Object un = new Object();
        final Object deux = new Object();
        barre.valeur("forge", un, 0.2F, false, 0);
        for (int t = 1000; t < 1500; t += 16)
        {
            barre.valeur("forge", deux, 0.3F, false, t);
        }
        final float apres = barre.valeur("forge", deux, 0.3F, false, 1500);
        assertTrue(apres > 0.3F && apres < 0.36F, "run on: " + apres);
        assertEquals(0.8F, barre.valeur("coeur", deux, 0.8F, false, 1510), "another objective starts at its own value");
    }

    @Test
    void everyIconIsTwelveByTwelveAndEachObjectiveAndEventHasOne()
    {
        IconesMatch.toutes().forEach((id, lignes) -> {
            assertEquals(12, lignes.length, id);
            for (final String ligne : lignes)
            {
                assertEquals(12, ligne.length(), id);
            }
        });
        for (final String id : List.of("feu_tour", "forge", "relique", "noyau", "porte_doree", "flamme", "coeur", "eruption", "blizzard", "orage",
          "surtension", "brouillage", "panne", "maelstrom", "frenesie", IconesMatch.COFFRE, IconesMatch.CRANE, IconesMatch.COURONNE))
        {
            assertTrue(IconesMatch.existe(id), id);
        }
    }

    @Test
    void nobodyIsSentToADeadlyObjective()
    {
        final EtatObjectif libre = EtatObjectif.de(new EtatObjectif.Situation("zone", false, false, false, false, false, 0, false, false, true));
        assertEquals(EtatObjectif.MENACE, libre);
        assertTrue(libre.gris());
        assertFalse(libre.barre());
        // Somebody takes it all the same: the colour and the bar say so, the order is still to keep off
        final EtatObjectif ennemi = EtatObjectif.de(new EtatObjectif.Situation("zone", false, false, true, false, false, 1, false, false, true));
        final EtatObjectif moi = EtatObjectif.de(new EtatObjectif.Situation("zone", false, false, true, true, true, 1, true, false, true));
        assertEquals(EtatObjectif.ENNEMI, ennemi);
        assertEquals(EtatObjectif.PRENDS, moi);
        for (final EtatObjectif etat : List.of(libre, ennemi, moi))
        {
            assertEquals("interregne.arena.match.menace.noyau", cle(etat.consigne("noyau", true)));
        }
        assertEquals("interregne.arena.match.stay", cle(moi.consigne("noyau", false)));
        assertEquals(EtatObjectif.ATTENTE, EtatObjectif.de(new EtatObjectif.Situation("zone", true, false, false, false, false, 0, false, false, true)));
        // With two places open, the panel follows the one that does not kill
        assertEquals(1, EtatObjectif.suivi(List.of(new EtatObjectif.Candidat(false, EtatObjectif.MENACE.gris(), 2), new EtatObjectif.Candidat(false, false, 60)), 0));
    }

    @Test
    void anEventTintsTheEdgesAtItsStartAndEndOnly()
    {
        assertEquals(1F, AnnonceHud.halo(0, 1800));
        assertEquals(0F, AnnonceHud.halo(60, 1740));
        assertEquals(0F, AnnonceHud.halo(900, 900));
        assertEquals(1F, AnnonceHud.halo(1740, 60));
    }

    @Test
    void theClockIsInMinutes()
    {
        assertEquals("1:12", HorlogeEvenement.minutes(72));
        assertEquals("0:05", HorlogeEvenement.minutes(5));
    }
}
