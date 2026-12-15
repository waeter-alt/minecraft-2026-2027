package fr.kodistan.interregne.rpg;

import fr.kodistan.interregne.rpg.liaison.CoutLiaison;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Binding price by spell rank, read from the config string without Spell Engine.
 */
class CoutLiaisonTest
{
    private static final String DEFAUT = "80,200,500,1200";

    @Test
    void prixParRang()
    {
        assertEquals(80, CoutLiaison.prix(DEFAUT, 0), "rang 0");
        assertEquals(80, CoutLiaison.prix(DEFAUT, 1), "rang 1");
        assertEquals(200, CoutLiaison.prix(DEFAUT, 2), "rang 2");
        assertEquals(500, CoutLiaison.prix(DEFAUT, 3), "rang 3");
        assertEquals(1200, CoutLiaison.prix(DEFAUT, 4), "rang 4");
        assertEquals(1200, CoutLiaison.prix(DEFAUT, 5), "au-delà du rang 4 : le dernier prix");
        assertEquals(80, CoutLiaison.prix(DEFAUT, -1), "rang négatif : le premier prix");
    }

    @Test
    void listeCourteOuEspaces()
    {
        assertEquals(10, CoutLiaison.prix(" 10 , 20 ", 1));
        assertEquals(20, CoutLiaison.prix(" 10 , 20 ", 2));
        assertEquals(20, CoutLiaison.prix(" 10 , 20 ", 4), "liste plus courte : le dernier prix");
        assertEquals(0, CoutLiaison.prix("0", 3), "gratuit seulement si on l'écrit");
    }

    @Test
    void configIllisibleRendLesValeursParDefaut()
    {
        for (final String mauvaise : new String[] {"", "   ", null, "80,abc,500", "80,-5,500", "80,,500"})
        {
            assertEquals(80, CoutLiaison.prix(mauvaise, 1), "rang 1 avec « " + mauvaise + " »");
            assertEquals(500, CoutLiaison.prix(mauvaise, 3), "rang 3 avec « " + mauvaise + " »");
            assertEquals(1200, CoutLiaison.prix(mauvaise, 5), "rang 5 avec « " + mauvaise + " »");
        }
    }
}
