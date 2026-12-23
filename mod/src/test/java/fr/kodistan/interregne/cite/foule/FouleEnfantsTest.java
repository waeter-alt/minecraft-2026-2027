package fr.kodistan.interregne.cite.foule;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Adults and children (Duncan's visit of 2026-12-11: 70 % / 30 %, varied skins): on the city's real ways, with the
 * clients' seed and count, 27 to 33 % of children, every skin worn at least once, children speaking as children and
 * adults as their role, and the same draw on every client.
 */
class FouleEnfantsTest
{
    @Test
    void thirtyPercentChildrenAndEverySkinWorn()
    {
        final FouleGraphe voies = FouleDensiteTest.voies();
        final int n = FouleDensiteTest.client(voies);
        final List<FouleSim.Passant> list = new FouleSim(voies, FouleDensiteTest.zones(), FouleDensiteTest.GRAINE_CLIENT, n).passants();
        int enfants = 0;
        final Set<String> peaux = new HashSet<>();
        for (final FouleSim.Passant p : list)
        {
            peaux.add(p.peau);
            if (p.enfant)
            {
                enfants++;
                assertEquals(FouleSim.ROLE_ENFANT, p.role, "a child speaks as " + p.role);
                assertTrue(FouleSim.PEAUX_ENFANTS.contains(p.peau), "a child wears " + p.peau);
            }
            else
            {
                assertTrue(FouleSim.ROLES.contains(p.role), "an adult speaks as " + p.role);
                assertTrue(FouleSim.PEAUX_ADULTES.contains(p.peau), "an adult wears " + p.peau);
            }
        }
        final double part = (double) enfants / list.size();
        System.out.printf(java.util.Locale.ROOT, "Foule : %d enfants sur %d passants (%.1f %%), peaux %s%n", enfants, list.size(), part * 100, peaux);
        assertTrue(part >= 0.27 && part <= 0.33, "children: " + part);
        assertTrue(peaux.containsAll(FouleSim.PEAUX_ENFANTS), "children's skins never worn: " + peaux);
        assertTrue(peaux.containsAll(FouleSim.PEAUX_ADULTES), "adults' skins never worn: " + peaux);
        assertTrue(!FouleSim.ROLES.contains(FouleSim.ROLE_ENFANT), "the children's role is one of the adults'");
    }

    @Test
    void everyClientSeesTheSameChildren()
    {
        final FouleGraphe voies = FouleDensiteTest.voies();
        final int n = FouleDensiteTest.client(voies);
        final List<FouleSim.Passant> a = new FouleSim(voies, FouleDensiteTest.zones(), FouleDensiteTest.GRAINE_CLIENT, n).passants();
        final List<FouleSim.Passant> b = new FouleSim(voies, FouleDensiteTest.zones(), FouleDensiteTest.GRAINE_CLIENT, n).passants();
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++)
        {
            assertEquals(a.get(i).enfant, b.get(i).enfant);
            assertEquals(a.get(i).peau, b.get(i).peau);
            assertEquals(a.get(i).role, b.get(i).role);
        }
    }

    @Test
    void aSmallCrowdHasItsChildrenToo()
    {
        // The draw is spread along the index: even a handful of passers-by keeps close to 30 %
        for (final int n : new int[] {10, 20, 50})
        {
            final long enfants = new FouleSim(FouleDensiteTest.voies(), FouleDensiteTest.zones(), 7L, n).passants().stream().filter(p -> p.enfant).count();
            assertTrue(Math.abs(enfants - n * FouleSim.PART_ENFANTS) <= 2, enfants + " children in " + n);
        }
    }
}
