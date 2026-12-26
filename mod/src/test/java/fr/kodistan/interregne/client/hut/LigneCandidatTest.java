package fr.kodistan.interregne.client.hut;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A candidate's line is reworded shorter rather than cut (« Sans emploi · hab… », verif2).
 */
class LigneCandidatTest
{
    @Test
    void theHomeIsReadableBesideTheSkills()
    {
        assertEquals(List.of("habite à 45 blocs", "à 45 blocs"), LigneCandidat.de(null, "habite à 45 blocs", false));
        assertEquals(List.of("sans logement", "sans logement"), LigneCandidat.de(null, "sans logement", false));
    }

    @Test
    void amongEmployedPeopleTheJobComesFirst()
    {
        assertEquals("Sans emploi", LigneCandidat.de(null, "habite ici", true).getLast());
        assertEquals(List.of("Mineur · habite à 45 blocs", "Mineur · à 45 blocs", "Mineur"), LigneCandidat.de("Mineur", "habite à 45 blocs", true));
    }
}
