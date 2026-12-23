package fr.kodistan.interregne.client.catalogue;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CarteEtatTest
{
    @Test
    void uniqueDejaBatiNePlusPosable()
    {
        assertEquals(CarteEtat.PLUS_POSABLE, CarteEtat.de(true, 1, false, false));
        // Les exigences de MineColonies échouent justement parce qu'il existe déjà : il reste « plus posable »
        assertEquals(CarteEtat.PLUS_POSABLE, CarteEtat.de(true, 1, false, true));
    }

    @Test
    void uniquePasEncoreBatiSuitLeNiveau()
    {
        assertEquals(CarteEtat.POSABLE, CarteEtat.de(true, 0, false, false));
        assertEquals(CarteEtat.VERROUILLE, CarteEtat.de(true, 0, false, true));
    }

    @Test
    void reconstructibleResteSansMarque()
    {
        assertEquals(CarteEtat.POSABLE, CarteEtat.de(false, 0, false, false));
        assertEquals(CarteEtat.POSABLE, CarteEtat.de(false, 5, false, false));
    }

    @Test
    void quotaAtteintTraiteCommeUnique()
    {
        assertEquals(CarteEtat.PLUS_POSABLE, CarteEtat.de(false, 3, true, false));
    }

    @Test
    void verrouilleParNiveau()
    {
        assertEquals(CarteEtat.VERROUILLE, CarteEtat.de(false, 0, false, true));
        assertEquals(CarteEtat.VERROUILLE, CarteEtat.de(false, 2, false, true));
    }
}
