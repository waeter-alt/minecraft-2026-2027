package fr.kodistan.interregne.colony;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DemolitionSiteTest
{
    @Test
    void lesHabitantsSansToitSontNommes()
    {
        assertNull(DemolitionSite.sansToit(List.of(), 0));
        assertNull(DemolitionSite.sansToit(List.of("Ada"), 1), "une autre maison l'accueille");
        assertEquals("Ada n'a plus de logement : construis une habitation.", DemolitionSite.sansToit(List.of("Ada"), 0));
        assertEquals("Ada, Bo et Cid n'ont plus de logement : construis une habitation.", DemolitionSite.sansToit(List.of("Ada", "Bo", "Cid"), 0));
        // Which of them finds the free bed is MineColonies' choice: counted, not named
        assertEquals("Un habitant n'a plus de logement : construis une habitation.", DemolitionSite.sansToit(List.of("Ada", "Bo"), 1));
    }
}
