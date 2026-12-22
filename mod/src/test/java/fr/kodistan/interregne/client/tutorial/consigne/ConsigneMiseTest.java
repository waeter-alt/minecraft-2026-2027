package fr.kodistan.interregne.client.tutorial.consigne;

import fr.kodistan.interregne.client.dev.MaquetteCarte;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Bloc;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Genre;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mesure;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Mise;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Place;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise.Style;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The quest card's three shapes hold at every screen (tuto-interface, P12): for each state of the mock-ups, each screen
 * from 388×252 (Duncan's scale 4) to 776×505 and each style, the card lies on the screen, no text is cut (every word is
 * on a measured line that fits), and the card is no taller than promised.
 */
class ConsigneMiseTest
{
    /** Screens in GUI units: 1553×1011 at scales 4, 3 and 2, 1280×720 at 3, 854×480 at 2. */
    private static final int[][] ECRANS = {{388, 252, 4}, {426, 240, 3}, {427, 240, 2}, {517, 337, 3}, {776, 505, 2}};

    /** The game font's advances, close enough to the real ones; bold adds a pixel a character. */
    private static final Mesure POLICE = (texte, gras) -> {
        int w = 0;
        for (final char ch : texte.toCharArray())
        {
            w += ("i!,.:;'|·".indexOf(ch) >= 0 ? 2 : "l`".indexOf(ch) >= 0 ? 3 : "It[] \u00A0îï".indexOf(ch) >= 0 ? 4 : "fk\"()*<>{}›".indexOf(ch) >= 0 ? 5
                    : "@~…⚒".indexOf(ch) >= 0 ? 8 : 6) + (gras ? 1 : 0);
        }
        return w;
    };

    private static Place place(final int[] ecran, final boolean barre)
    {
        // The counters of the top right corner are 164 real pixels wide
        return new Place(ecran[0], ecran[1], barre ? 27 : 0, ecran[0] - (164 + ecran[2] - 1) / ecran[2]);
    }

    @Test
    void chaqueEtatTientAChaqueTailleDansChaqueStyle()
    {
        final List<String> ecarts = new ArrayList<>();
        for (final MaquetteCarte.Cas cas : MaquetteCarte.cas(false))
        {
            for (final int[] ecran : ECRANS)
            {
                for (final Style style : Style.values())
                {
                    final Place place = place(ecran, cas.barre());
                    final Mise mise = ConsigneMise.calculer(POLICE, style, cas.consigne(), place, cas.relance());
                    for (final String each : ConsigneMise.controler(POLICE, mise, place, MaquetteCarte.lignesMax(style, cas.consigne(), cas.relance())))
                    {
                        ecarts.add(cas.id() + " " + style + " " + ecran[0] + "×" + ecran[1] + " : " + each);
                    }
                }
            }
        }
        assertTrue(ecarts.isEmpty(), String.join("\n", ecarts));
    }

    @Test
    void lesConsignesDuChangementTiennentAussi()
    {
        for (final Changement.Sequence s : List.of(MaquetteCarte.sequence(false), MaquetteCarte.sequenceSans(false)))
        {
            for (final int[] ecran : ECRANS)
            {
                for (final Style style : Style.values())
                {
                    final Place place = place(ecran, false);
                    final Mise mise = ConsigneMise.calculer(POLICE, style, s.nouvelle(), place, false);
                    assertEquals(List.of(), ConsigneMise.controler(POLICE, mise, place, MaquetteCarte.lignesMax(style, s.nouvelle(), false)));
                }
            }
        }
    }

    @Test
    void laConsigneEstEntiereEtJamaisTronquee()
    {
        final String texte = "Construis l'académie de combat";
        final List<String> lignes = ConsigneMise.envelopper(POLICE, texte, 100, true);
        assertEquals(texte, String.join(" ", lignes));
        assertTrue(lignes.size() > 1);
        for (final String ligne : lignes)
        {
            assertTrue(POLICE.largeur(ligne, true) <= 100, ligne);
        }
        // French punctuation stays on its word
        for (final String ligne : ConsigneMise.envelopper(POLICE, "Seul ? Dis-le là.", 8, false))
        {
            assertTrue(!ligne.startsWith("?"), ligne);
        }
    }

    @Test
    void bNeMontreAucunPasAVenir()
    {
        final MaquetteCarte.Cas or = cas("or2");
        final Mise b = ConsigneMise.calculer(POLICE, Style.B, or.consigne(), place(ECRANS[0], false), false);
        final List<String> faits = b.blocs().stream().filter(x -> x.genre() == Genre.FAIT).map(Bloc::source).toList();
        assertEquals(List.of("Construis la Banque régionale"), faits);
        assertTrue(b.blocs().stream().noneMatch(x -> x.source().equals("Ramasse l'or de la mine")));
        assertNull(b.piluleTexte(), "B lists its steps: no step counter");
        // A says the same with a counter, and lists nothing
        final Mise a = ConsigneMise.calculer(POLICE, Style.A, or.consigne(), place(ECRANS[0], false), false);
        assertEquals("2/3", a.piluleTexte());
        assertTrue(a.blocs().stream().noneMatch(x -> x.genre() == Genre.FAIT));
    }

    @Test
    void laCarteDescendSousUneBarreQuElleAtteint()
    {
        final MaquetteCarte.Cas barre = cas("barre");
        for (final Style style : Style.values())
        {
            final Mise sans = ConsigneMise.calculer(POLICE, style, barre.consigne(), place(ECRANS[0], false), false);
            final Mise avec = ConsigneMise.calculer(POLICE, style, barre.consigne(), place(ECRANS[0], true), false);
            assertTrue(sans.boite()[1] <= 6, style + " en haut sans barre");
            // At 388 wide the corner card reaches the bar's column; the centred plate always does
            assertEquals(27, avec.boite()[1], style + " sous la barre");
        }
        // On a roomy screen the corner card stays clear of the bar: it keeps its place
        final Mise large = ConsigneMise.calculer(POLICE, Style.A, barre.consigne(), place(ECRANS[4], true), false);
        assertEquals(4, large.boite()[1]);
    }

    @Test
    void laRelanceRemplaceLaRaisonParLaVersionLongue()
    {
        final MaquetteCarte.Cas relance = cas("relance");
        final Mise mise = ConsigneMise.calculer(POLICE, Style.A, relance.consigne(), place(ECRANS[0], false), true);
        assertNotNull(mise.bloc(Genre.LONG));
        assertNull(mise.bloc(Genre.RAISON));
        assertNotNull(ConsigneMise.calculer(POLICE, Style.A, relance.consigne(), place(ECRANS[0], false), false).bloc(Genre.RAISON));
    }

    @Test
    void leChangementDureLeTempsDeLire()
    {
        final Changement.Sequence payee = MaquetteCarte.sequence(false);
        // Ten words to read: 350 ms each, after the success and its reward
        assertEquals(3500, Changement.annonce(payee.nouvelle()));
        assertEquals(Changement.REUSSITE_MS, Changement.debutAnnonce(payee));
        final Changement.Sequence sans = MaquetteCarte.sequenceSans(false);
        assertEquals(0, Changement.debutAnnonce(sans));
        assertEquals(2500, Changement.annonce(sans.nouvelle()));
        assertEquals(2500 + Changement.GLISSE_MS, Changement.duree(sans));
    }

    /** The zone's sign and the town's sign never cover the card nor the plate (finitions, point 1). */
    @Test
    void uneEnseigneDuHautNeCouvreNiLaCarteNiLaPlaque()
    {
        final List<int[]> carte = List.of(new int[] {4, 6, 205, 93});
        // Free: its own place
        assertEquals(List.of(293, 0), liste(ConsigneMise.degager(carte, 293, 190, 74, 720, 505)));
        assertEquals(List.of(99, 0), liste(ConsigneMise.degager(List.of(), 99, 190, 74, 347, 252)));
        // The town's sign, 95 wide at scale 4: right of the card, left of the counters
        assertEquals(List.of(209, 0), liste(ConsigneMise.degager(carte, 146, 95, 33, 347, 252)));
        // The zone's sign at 517×337: beside the card; with wider counters, under it and above the crosshair
        final List<int[]> courte = List.of(new int[] {4, 6, 210, 60});
        assertEquals(List.of(214, 0), liste(ConsigneMise.degager(courte, 163, 190, 74, 462, 337)));
        assertEquals(List.of(163, 63), liste(ConsigneMise.degager(courte, 163, 190, 74, 380, 337)));
        // Duncan's scale 4: neither beside nor under without covering the crosshair, the card steps aside
        assertNull(ConsigneMise.degager(carte, 99, 190, 74, 347, 252));
        // Whatever it answers, nothing is covered and nothing leaves the screen
        for (final int[] ecran : ECRANS)
        {
            for (final int w : new int[] {95, 127, 190})
            {
                final int[] p = ConsigneMise.degager(carte, (ecran[0] - w) / 2, w, 74, ecran[0] - 45, ecran[1]);
                if (p != null)
                {
                    assertTrue(p[0] >= 0 && p[0] + w <= ecran[0] && p[1] + 74 <= ecran[1] / 2, ecran[0] + "×" + ecran[1] + " " + w);
                    assertTrue(p[0] >= 205 || p[1] >= 93 || p[0] + w <= 4, ecran[0] + "×" + ecran[1] + " " + w);
                }
            }
        }
    }

    private static List<Integer> liste(final int[] p)
    {
        assertNotNull(p);
        return List.of(p[0], p[1]);
    }

    private static MaquetteCarte.Cas cas(final String id)
    {
        return MaquetteCarte.cas(false).stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }
}
