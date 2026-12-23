package fr.kodistan.interregne.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PeauTest
{
    private static List<Peau> voisinage(final Object... paires)
    {
        final List<Peau> v = new ArrayList<>();
        for (int i = 0; i < paires.length; i += 2)
        {
            v.addAll(Collections.nCopies((Integer) paires[i + 1], (Peau) paires[i]));
        }
        return v;
    }

    @Test
    void unePeauVivanteEstGardeeQuelQueSoitLeVoisinage()
    {
        for (final Peau p : new Peau[] {Peau.HERBE, Peau.SABLE, Peau.SABLE_ROUGE, Peau.NEIGE, Peau.MYCELIUM, Peau.PODZOL, Peau.TERRE_CUITE})
        {
            assertTrue(p.vivante(), p + " est vivante");
            assertEquals(p, Peau.choisir(p, voisinage(Peau.ROCHE, 80)), p + " gardée au milieu de la roche");
            assertEquals(p, Peau.choisir(p, List.of()), p + " gardée sans voisinage");
        }
    }

    @Test
    void lesPeauxMortesNeSontJamaisRendues()
    {
        for (final Peau p : new Peau[] {Peau.TERRE, Peau.AUTRE, Peau.GRAVIER, Peau.ROCHE})
        {
            assertFalse(p.vivante(), p + " n'est pas vivante");
            assertEquals(Peau.HERBE, Peau.choisir(p, List.of()), p + " sans voisinage devient de l'herbe");
            assertEquals(Peau.HERBE, Peau.choisir(p, voisinage(Peau.TERRE, 40, Peau.GRAVIER, 20, Peau.AUTRE, 20)),
              p + " sans peau vivante autour devient de l'herbe");
        }
    }

    @Test
    void laTerreNuePrendLaPeauVivanteMajoritaire()
    {
        assertEquals(Peau.HERBE, Peau.choisir(Peau.TERRE, voisinage(Peau.HERBE, 60, Peau.SABLE, 10, Peau.TERRE, 10)));
        assertEquals(Peau.SABLE, Peau.choisir(Peau.TERRE, voisinage(Peau.HERBE, 10, Peau.SABLE, 60, Peau.GRAVIER, 10)));
        assertEquals(Peau.NEIGE, Peau.choisir(Peau.AUTRE, voisinage(Peau.NEIGE, 30, Peau.ROCHE, 30, Peau.HERBE, 20)));
        assertEquals(Peau.PODZOL, Peau.choisir(Peau.GRAVIER, voisinage(Peau.PODZOL, 5, Peau.TERRE, 70)));
        // La terre nue des voisines ne compte pas : une seule colonne d'herbe suffit
        assertEquals(Peau.HERBE, Peau.choisir(Peau.TERRE, voisinage(Peau.TERRE, 79, Peau.HERBE, 1)));
    }

    @Test
    void aEgaliteLHerbeGagne()
    {
        assertEquals(Peau.HERBE, Peau.choisir(Peau.TERRE, voisinage(Peau.SABLE, 20, Peau.HERBE, 20)));
        assertEquals(Peau.HERBE, Peau.choisir(Peau.TERRE, voisinage(Peau.PODZOL, 20, Peau.HERBE, 20)));
    }

    @Test
    void laRocheResteSurUnFlancDeMontagneNu()
    {
        // Plus de la moitié du voisinage en roche : la roche est la peau du lieu, même pour une colonne de terre
        assertEquals(Peau.ROCHE, Peau.choisir(Peau.ROCHE, voisinage(Peau.ROCHE, 41, Peau.HERBE, 39)));
        assertEquals(Peau.ROCHE, Peau.choisir(Peau.TERRE, voisinage(Peau.ROCHE, 41, Peau.HERBE, 39)));
        assertEquals(Peau.ROCHE, Peau.choisir(Peau.GRAVIER, voisinage(Peau.ROCHE, 80)));
        // La moitié pile ou moins : un caillou dans un pré devient de l'herbe
        assertEquals(Peau.HERBE, Peau.choisir(Peau.ROCHE, voisinage(Peau.ROCHE, 40, Peau.HERBE, 40)));
        assertEquals(Peau.HERBE, Peau.choisir(Peau.ROCHE, voisinage(Peau.ROCHE, 10, Peau.HERBE, 70)));
        assertEquals(Peau.SABLE, Peau.choisir(Peau.ROCHE, voisinage(Peau.ROCHE, 30, Peau.SABLE, 50)));
    }

    @Test
    void uneColonneSeuleDeRocheResteDeLaRoche()
    {
        // Ce que Terrassier.filtre demande pour un bloc lu sans voisinage : lui-même pour tout voisinage
        assertEquals(Peau.ROCHE, Peau.choisir(Peau.ROCHE, List.of(Peau.ROCHE)));
        assertEquals(Peau.HERBE, Peau.choisir(Peau.TERRE, List.of(Peau.TERRE)));
        assertEquals(Peau.HERBE, Peau.choisir(Peau.GRAVIER, List.of(Peau.GRAVIER)));
        assertEquals(Peau.HERBE, Peau.choisir(Peau.AUTRE, List.of(Peau.AUTRE)));
    }
}
