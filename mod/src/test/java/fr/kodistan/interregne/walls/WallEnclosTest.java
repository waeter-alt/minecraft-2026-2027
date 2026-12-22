package fr.kodistan.interregne.walls;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WallEnclosTest
{
    private static final int MARGE = 7;
    private static final int ECART = 5;

    /** A square town of this half-side around 0, 0. */
    private static BiPredicate<Integer, Integer> ville(final int demi)
    {
        return (x, z) -> Math.abs(x) <= demi && Math.abs(z) <= demi;
    }

    private static final WallEnclos.Boite HOTEL = new WallEnclos.Boite(-8, -8, 8, 8);

    @Test
    void entoureTousLesBatimentsQuandLaVilleEstAssezGrande()
    {
        final List<WallEnclos.Boite> boites = List.of(HOTEL, new WallEnclos.Boite(20, -30, 30, -20), new WallEnclos.Boite(-40, 10, -30, 25));
        final WallEnclos.Enclos enclos = WallEnclos.proposer(boites, 0, ville(72), ville(68), MARGE, ECART);
        assertNotNull(enclos);
        assertTrue(enclos.dehors().isEmpty(), "personne dehors");
        assertEquals(-47, enclos.x0());
        assertEquals(-37, enclos.z0());
        assertEquals(37, enclos.x1());
        assertEquals(32, enclos.z1());
        assertEquals(4, enclos.coins().size());
    }

    @Test
    void unBatimentAuRasDeLaLimiteResteDehorsEtLeMurPasseDevant()
    {
        // The hen house reaches z = 66 in a town that ends at 72: no wall fits behind it
        final WallEnclos.Boite poulailler = new WallEnclos.Boite(-50, 55, -40, 66);
        final WallEnclos.Boite maison = new WallEnclos.Boite(20, 20, 30, 30);
        final WallEnclos.Enclos enclos = WallEnclos.proposer(List.of(HOTEL, poulailler, maison), 0, ville(72), ville(68), MARGE, ECART);
        assertNotNull(enclos);
        assertEquals(List.of(1), enclos.dehors(), "le poulailler seul reste dehors");
        assertTrue(enclos.z1() < poulailler.minZ() - ECART || enclos.x0() > poulailler.maxX() + ECART, "le mur ne traverse pas sa place");
        assertTrue(enclos.x1() >= maison.maxX() + MARGE && enclos.z1() >= maison.maxZ() + MARGE, "la maison est dedans");
        for (final WallTrace.Point coin : enclos.coins())
        {
            assertTrue(ville(72).test(coin.x(), coin.z()), "chaque tour dans la ville");
        }
    }

    @Test
    void uneVilleRondeRameneLesCoins()
    {
        final BiPredicate<Integer, Integer> ronde = (x, z) -> x * x + z * z <= 60 * 60;
        final List<WallEnclos.Boite> boites = List.of(HOTEL, new WallEnclos.Boite(30, -5, 40, 5), new WallEnclos.Boite(-5, 30, 5, 40));
        final WallEnclos.Enclos enclos = WallEnclos.proposer(boites, 0, ronde, ronde, MARGE, ECART);
        assertNotNull(enclos);
        for (final WallTrace.Point coin : enclos.coins())
        {
            assertTrue(ronde.test(coin.x(), coin.z()), "coin " + coin + " dans la ville");
        }
        assertTrue(enclos.x0() < HOTEL.minX() - ECART && enclos.x1() > HOTEL.maxX() + ECART, "l'hôtel de ville est dedans");
    }

    @Test
    void pasDeRectangleQuandLHotelDeVilleToucheLaLimite()
    {
        assertNull(WallEnclos.proposer(List.of(HOTEL), 0, ville(12), ville(12), MARGE, ECART));
        assertNull(WallEnclos.proposer(List.of(HOTEL), 3, ville(72), ville(72), MARGE, ECART), "pas d'hôtel de ville");
    }
}
