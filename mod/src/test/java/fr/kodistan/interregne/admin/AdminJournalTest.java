package fr.kodistan.interregne.admin;

import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The journal's storage: bounded, saved whole, presence merged per hour, paged and filtered. */
class AdminJournalTest
{
    private static JournalRing.Stored entry(final long at, final byte type, final String text)
    {
        return new JournalRing.Stored(at, 3, type, 1, -1, 0, text, "");
    }

    @Test
    void theRingKeepsAThousandAndDropsTheOldest()
    {
        final JournalRing ring = new JournalRing();
        for (int i = 0; i < JournalRing.MAX + 5; i++)
        {
            ring.add(entry(i, AdminJournalPayload.ADMIN, "n" + i));
        }
        assertEquals(JournalRing.MAX, ring.size());
        assertEquals("n" + (JournalRing.MAX + 4), ring.all().getFirst().texte());
        assertEquals("n5", ring.all().getLast().texte());
    }

    @Test
    void aSaveThenALoadGivesTheSameEntries()
    {
        final JournalRing ring = new JournalRing();
        ring.add(new JournalRing.Stored(123456789L, 42, AdminJournalPayload.GUERRE_DECLAREE, 7, 9, 0, "A déclare la guerre à B", ""));
        ring.addGrouped(new JournalRing.Stored(123456999L, 42, AdminJournalPayload.INFLUENCE, 7, -1, 1, "", "presence:7"), n -> "A +" + n + " ★");
        final JournalRing back = JournalRing.load(ring.save());
        assertEquals(ring.all(), back.all());
    }

    @Test
    void presenceGainsOfOneTownGatherWithinAnHour()
    {
        final JournalRing ring = new JournalRing();
        final long t0 = 1_000_000L;
        for (int i = 0; i < 6; i++)
        {
            ring.addGrouped(new JournalRing.Stored(t0 + i * 5 * 60_000L, 1, AdminJournalPayload.INFLUENCE, 4, -1, 1, "", "presence:4"),
              n -> "Ville +" + n + " ★ (présence)");
            ring.add(entry(t0 + i * 5 * 60_000L + 1, AdminJournalPayload.ADMIN, "autre"));
        }
        assertEquals(7, ring.size(), "one presence entry for the hour, plus the six others");
        assertTrue(ring.all().stream().anyMatch(e -> e.texte().equals("Ville +6 ★ (présence)")));
        ring.addGrouped(new JournalRing.Stored(t0 + JournalRing.GROUP_MILLIS + 1, 1, AdminJournalPayload.INFLUENCE, 4, -1, 1, "", "presence:4"),
          n -> "Ville +" + n + " ★ (présence)");
        assertEquals(8, ring.size(), "an hour later a new entry starts");
        ring.addGrouped(new JournalRing.Stored(t0 + JournalRing.GROUP_MILLIS + 2, 1, AdminJournalPayload.INFLUENCE, 5, -1, 1, "", "presence:5"),
          n -> "Autre +" + n + " ★ (présence)");
        assertEquals(9, ring.size(), "another town never merges in");
    }

    @Test
    void pagesAreFortyMostRecentFirstAndFiltered()
    {
        final JournalRing ring = new JournalRing();
        for (int i = 0; i < 100; i++)
        {
            ring.add(entry(i, i % 2 == 0 ? AdminJournalPayload.MORT_JCJ : AdminJournalPayload.INFLUENCE, "e" + i));
        }
        final AdminJournalPayload first = ring.page(0, AdminJournalPayload.FILTRE_TOUT);
        assertEquals(100, first.total());
        assertEquals(AdminJournalPayload.PAR_PAGE, first.entries().size());
        assertEquals("e99", first.entries().getFirst().texte());
        final AdminJournalPayload last = ring.page(2, AdminJournalPayload.FILTRE_TOUT);
        assertEquals(20, last.entries().size());
        assertEquals("e0", last.entries().getLast().texte());
        final AdminJournalPayload deaths = ring.page(0, AdminJournalPayload.FILTRE_MORTS);
        assertEquals(50, deaths.total());
        assertTrue(deaths.entries().stream().allMatch(e -> e.type() == AdminJournalPayload.MORT_JCJ));
        assertEquals(0, ring.page(0, AdminJournalPayload.FILTRE_ADMIN).total());
        assertTrue(ring.page(9, AdminJournalPayload.FILTRE_TOUT).entries().isEmpty());
    }
}
