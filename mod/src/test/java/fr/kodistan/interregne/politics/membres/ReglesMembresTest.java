package fr.kodistan.interregne.politics.membres;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The town-members rules (pure functions of {@code now}) and their bookkeeping: full at two, 24 h invitations,
 * accepting one cancels the others, waiting time, no leaving at war, a notice that waits for peace.
 */
class ReglesMembresTest
{
    private static final long T0 = 1_000_000_000L;
    private static final UUID A = new UUID(7, 1);
    private static final UUID B = new UUID(7, 2);
    private static final UUID C = new UUID(7, 3);

    @Test
    void fullAtTwo()
    {
        assertNull(Regles.refusInviter(1, 2, false, true, "Luca", false, false), "a lone member invites");
        assertEquals(Regles.COMPLETE, Regles.refusInviter(2, 2, false, true, "Luca", false, false), "two members: full");
        assertEquals(Regles.villeComplete("Brumeval"), Regles.refusAccepter(T0 + 10, true, "Brumeval", 2, 2, false, 0, T0), "accepting into a full town is refused");
        assertNull(Regles.refusAccepter(T0 + 10, true, "Brumeval", 1, 2, false, 0, T0));
    }

    @Test
    void placesSetByAdmins()
    {
        final MembresData data = new MembresData();
        assertEquals(2, data.places(4), "two places by default");
        assertEquals(3, data.changerPlaces(4, 1));
        assertNull(Regles.refusInviter(2, data.places(4), false, true, "Luca", false, false), "a third place lets the pair invite");
        assertNull(Regles.refusAccepter(T0 + 10, true, "Brumeval", 2, data.places(4), false, 0, T0));
        assertEquals(Regles.COMPLETE, Regles.refusInviter(3, data.places(4), false, true, "Luca", false, false), "three members: full");
        assertEquals(2, data.places(5), "another town keeps its two places");

        assertEquals(2, data.changerPlaces(4, -1));
        assertEquals(1, data.changerPlaces(4, -1));
        assertEquals(1, data.changerPlaces(4, -1), "never under one place");
        assertEquals(Regles.COMPLETE, Regles.refusInviter(2, data.places(4), false, true, "Luca", false, false),
          "fewer places than members: nobody leaves, the door closes");
        for (int i = 0; i < 20; i++)
        {
            data.changerPlaces(6, 1);
        }
        assertEquals(Regles.PLACES_MAX, data.places(6));

        final MembresData back = MembresData.loadForTest(data.save(new net.minecraft.nbt.CompoundTag(), null));
        assertEquals(1, back.places(4), "saved");
        assertEquals(Regles.PLACES_MAX, back.places(6));
        assertEquals(2, back.places(5));
    }

    @Test
    void inviteRefusals()
    {
        assertEquals(Regles.SANS_VILLE, Regles.refusInviter(-1, 2, false, true, "Luca", false, false));
        assertEquals(Regles.SOI, Regles.refusInviter(1, 2, true, true, "Luca", false, false));
        assertEquals(Regles.INCONNU, Regles.refusInviter(1, 2, false, false, "", false, false));
        assertEquals("Luca fait déjà partie d'une ville.", Regles.refusInviter(1, 2, false, true, "Luca", true, false));
        assertEquals(Regles.DEJA_INVITE, Regles.refusInviter(1, 2, false, true, "Luca", false, true));
    }

    @Test
    void invitationExpiresAfter24h()
    {
        final MembresData data = new MembresData();
        final MembresData.Invitation i = data.inviter(4, "Brumeval", A, "Duncan", B, "Luca", T0);
        assertEquals(T0 + 24 * Regles.HEURE, i.expireA);
        assertEquals(1, data.recues(B, T0 + 24 * Regles.HEURE - 1).size(), "still there a millisecond before");
        assertEquals(Regles.EXPIREE, Regles.refusAccepter(i.expireA, true, "Brumeval", 1, 2, false, 0, T0 + 24 * Regles.HEURE));
        assertTrue(data.recues(B, T0 + 24 * Regles.HEURE).isEmpty(), "gone at 24 h");
        assertEquals(List.of(i), data.expirer(T0 + 24 * Regles.HEURE));
        assertTrue(data.expirer(T0 + 48 * Regles.HEURE).isEmpty());
        assertTrue(data.aInvite(4), "the town has invited, for the tutorial");
    }

    @Test
    void acceptingOneCancelsTheOthers()
    {
        final MembresData data = new MembresData();
        final MembresData.Invitation first = data.inviter(4, "Brumeval", A, "Duncan", B, "Luca", T0);
        final MembresData.Invitation second = data.inviter(5, "Fort-aux-Saules", C, "Ariuk", B, "Luca", T0 + 5);
        data.inviter(4, "Brumeval", A, "Duncan", C, "Ariuk", T0);
        assertEquals(2, data.recues(B, T0).size(), "two invitations wait for Luca");
        assertEquals(2, data.sorties(4, T0).size(), "a town may have several invitations out");
        final List<MembresData.Invitation> removed = data.retirerToutes(B);
        assertEquals(2, removed.size());
        assertTrue(removed.contains(first) && removed.contains(second));
        assertTrue(data.recues(B, T0).isEmpty());
        assertEquals(1, data.sorties(4, T0).size(), "the invitation to someone else stays");
    }

    @Test
    void answerLaterComesBackAtLogin()
    {
        final MembresData data = new MembresData();
        data.inviter(4, "Brumeval", A, "Duncan", B, "Luca", T0);
        data.reporter(B);
        assertTrue(data.aMontrer(B, T0).isEmpty(), "put off: not shown again this session");
        assertEquals(1, data.recues(B, T0).size(), "but still pending");
        data.rendre(B);
        assertEquals(1, data.aMontrer(B, T0).size(), "back at the next login");
    }

    @Test
    void waitingTimeAfterLeaving()
    {
        final MembresData data = new MembresData();
        data.attendre(B, T0 + Regles.ATTENTE);
        final long fin = data.attenteFin(B);
        assertEquals("Tu pourras fonder ou rejoindre une ville dans 23 h 59.", Regles.refusFondation(false, fin, T0 + 1));
        assertEquals(Regles.attente(fin - T0 - Regles.HEURE), Regles.refusAccepter(T0 + 99 * Regles.HEURE, true, "Brumeval", 1, 2, false, fin, T0 + Regles.HEURE),
          "joining waits too");
        assertNull(Regles.refusFondation(false, fin, fin), "free at 24 h");
        assertEquals(Regles.DEJA_MEMBRE, Regles.refusFondation(true, 0, T0), "a member founds nothing");
        data.purgerAttentes(fin);
        assertEquals(0, data.attenteFin(B));
    }

    @Test
    void noLeavingAtWarNorAlone()
    {
        assertNull(Regles.refusQuitter(2, false, false, false));
        assertEquals(Regles.GUERRE, Regles.refusQuitter(2, true, false, false));
        assertEquals(Regles.DERNIER, Regles.refusQuitter(1, false, false, false), "the last member may not leave in this lot");
        assertNull(Regles.refusQuitter(1, false, false, true), "lot 4 turns it into abandoning");
        assertEquals(Regles.DEPART_PREVU, Regles.refusQuitter(2, false, true, false));
        assertEquals(Regles.GUERRE, Regles.refusRenvoyer(2, true, true, false));
        assertEquals(Regles.PREAVIS_EN_COURS, Regles.refusRenvoyer(2, true, false, true));
        assertEquals(Regles.PAS_MEMBRE, Regles.refusRenvoyer(2, false, false, false));
        assertNull(Regles.refusRenvoyer(2, true, false, false));
    }

    @Test
    void noticeWaitsForPeace()
    {
        final long fin = T0 + Regles.PREAVIS;
        assertFalse(Regles.preavisEchu(fin, fin - 1, false), "not before 24 h");
        assertTrue(Regles.preavisEchu(fin, fin, false));
        assertFalse(Regles.preavisEchu(fin, fin + 5 * Regles.HEURE, true), "a war holds it");
        assertTrue(Regles.preavisEchu(fin, fin + 6 * Regles.HEURE, false), "it applies at peace");
    }

    @Test
    void pauseSlidesEveryDeadline()
    {
        final MembresData data = new MembresData();
        final MembresData.Invitation i = data.inviter(4, "Brumeval", A, "Duncan", B, "Luca", T0);
        data.attendre(C, T0 + Regles.ATTENTE);
        data.preavis(4, new MembresData.Preavis(B, "Luca", A, "Duncan", T0 + Regles.PREAVIS));
        data.glisser(Regles.HEURE);
        assertEquals(T0 + 25 * Regles.HEURE, i.expireA);
        assertEquals(T0 + 25 * Regles.HEURE, data.attenteFin(C));
        assertEquals(T0 + 25 * Regles.HEURE, data.preavis(4).fin());
    }

    @Test
    void durationFormat()
    {
        assertEquals("23 h 59", Regles.duree(24 * Regles.HEURE - 1));
        assertEquals("9 h 12", Regles.duree(9 * Regles.HEURE + 12 * 60_000));
        assertEquals("5 min", Regles.duree(5 * 60_000 + 30_000));
        assertEquals("moins d'une minute", Regles.duree(10_000));
    }

    @Test
    void savedAndLoaded()
    {
        final MembresData data = new MembresData();
        data.inviter(4, "Brumeval", A, "Duncan", B, "Luca", T0);
        data.attendre(C, T0 + 7);
        data.preavis(4, new MembresData.Preavis(B, "Luca", A, "Duncan", T0 + 9));
        data.garderAvis(B, new fr.kodistan.interregne.network.MembresAvisPayload("parti", A, "Duncan", "Duncan a quitté la ville", "x", false, "", ""));
        final net.minecraft.nbt.CompoundTag tag = data.save(new net.minecraft.nbt.CompoundTag(), null);
        final MembresData back = MembresData.loadForTest(tag);
        assertEquals(1, back.recues(B, T0).size());
        assertEquals(T0 + 7, back.attenteFin(C));
        assertEquals(T0 + 9, back.preavis(4).fin());
        assertEquals("Duncan a quitté la ville", back.prendreAvis(B).get(0).titre());
        assertTrue(back.aInvite(4));
        assertEquals(2, back.inviter(4, "Brumeval", A, "Duncan", C, "Ariuk", T0).id, "ids keep counting");
    }
}
