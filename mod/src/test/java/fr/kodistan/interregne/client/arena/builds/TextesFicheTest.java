package fr.kodistan.interregne.client.arena.builds;

import fr.kodistan.interregne.network.ArenaBuildsPayload.Entree;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Genre;
import fr.kodistan.interregne.network.ArenaBuildsPayload.Valeur;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The figures of the sheets as the player reads them: rounded, never false, and only what changes something. */
class TextesFicheTest
{
    @Test
    void oneDecimalUnderTenNoneAbove()
    {
        assertEquals("2,7", TextesFiche.nombre("recharge", 2.68));
        assertEquals("42", TextesFiche.nombre("recharge", 41.67));
        assertEquals("13", TextesFiche.nombre("recharge", 13.39));
        assertEquals("10", TextesFiche.nombre("recharge", 9.97));
        assertEquals("10", TextesFiche.nombre("recharge", 10));
        assertEquals("100", TextesFiche.nombre("chance|%", 100));
        assertEquals("8", TextesFiche.nombre("temps:0|s", 8));
        assertEquals("14", TextesFiche.nombre("d:0", 14.08));
        assertEquals("1,8", TextesFiche.nombre("h:0", 1.76));
    }

    @Test
    void halfABlockStaysWhateverTheDistance()
    {
        assertEquals("3,5", TextesFiche.nombre("zone", 3.5));
        assertEquals("13,5", TextesFiche.nombre("allonge", 13.5));
        assertEquals("2,5", TextesFiche.nombre("rayon:m", 2.5));
        assertEquals("64", TextesFiche.nombre("portee", 64));
    }

    @Test
    void aGainUnderFivePercentIsNotOne()
    {
        assertFalse(TextesFiche.change(new Valeur("recharge", 8.93, 8.62)));
        assertFalse(TextesFiche.change(new Valeur("incantation", 0.45, 0.43)));
        assertTrue(TextesFiche.change(new Valeur("recharge", 11.11, 7.14)));
        assertTrue(TextesFiche.change(new Valeur("chance|%", 5, 10)));
        assertTrue(TextesFiche.change(new Valeur("zone", 2, 3.5)));
    }

    @Test
    void theHeaderSaysNeitherNoCastNorTheInnerLimitOfABonus()
    {
        final List<Valeur> instantane = List.of(new Valeur("recharge", 0, 0), new Valeur("portee", 0, 0), new Valeur("incantation", 0, 0));
        assertEquals(1, TextesFiche.bandeau(new Entree("a:b", Genre.SORT, false, instantane), 1).size(), "« Recharge aucune » et rien d'autre");
        assertEquals(0, TextesFiche.bandeau(new Entree("a:b", Genre.BONUS, false, List.of(new Valeur("recharge", 0.93, 0.89))), 1).size());
        assertEquals(1, TextesFiche.bandeau(new Entree("a:b", Genre.BONUS, false, List.of(new Valeur("recharge", 8.93, 8.62))), 1).size());
        assertEquals(1, TextesFiche.bandeau(new Entree("a:b", Genre.SORT, false, List.of(new Valeur("recharge", 1.85, 1.79))), 1).size());
    }
}
