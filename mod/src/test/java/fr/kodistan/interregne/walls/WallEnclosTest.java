package fr.kodistan.interregne.walls;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WallEnclosTest
{
    private static final int MARGE = 7;
    private static final int ECART = 5;
    private static final int RETRAIT = 4;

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
        final WallEnclos.Enclos enclos = WallEnclos.proposer(boites, 0, ville(72), ville(68), MARGE, ECART, RETRAIT);
        assertNotNull(enclos);
        assertTrue(enclos.dehors().isEmpty(), "personne dehors");
        // Wide: the wall may stand up to 68, a setback of 4 kept, whatever the buildings of the day (naif-2, 183)
        assertEquals(-64, enclos.x0());
        assertEquals(-64, enclos.z0());
        assertEquals(64, enclos.x1());
        assertEquals(64, enclos.z1());
        assertEquals(4, enclos.coins().size());
    }

    @Test
    void unRavinRameneLeRectangleVersLeSerre()
    {
        final List<WallEnclos.Boite> boites = List.of(HOTEL, new WallEnclos.Boite(20, -30, 30, -20), new WallEnclos.Boite(-40, 10, -30, 25));
        // A ravine east of x = 50: the wide wall (x1 = 64) cannot stand there
        final WallEnclos.Enclos enclos = WallEnclos.proposer(boites, 0, ville(72), ville(68), MARGE, ECART, RETRAIT, e -> e.x1() <= 50);
        assertNotNull(enclos);
        assertEquals(50, enclos.x1(), "à mi-chemin du serré (37) et du large (64)");
        assertTrue(enclos.x0() < -47 && enclos.z0() < -37 && enclos.z1() > 32, "toujours plus large que le serré");
        // Nothing wide can stand: the tight rectangle, as before
        final WallEnclos.Enclos serre = WallEnclos.proposer(boites, 0, ville(72), ville(68), MARGE, ECART, RETRAIT, e -> false);
        assertEquals(37, serre.x1());
        assertEquals(-47, serre.x0());
        // Everything can: the wide one
        assertEquals(64, WallEnclos.proposer(boites, 0, ville(72), ville(68), MARGE, ECART, RETRAIT, e -> true).x1());
    }

    @Test
    void sansRetraitLeRectangleSerreLesBatiments()
    {
        final List<WallEnclos.Boite> boites = List.of(HOTEL, new WallEnclos.Boite(20, -30, 30, -20), new WallEnclos.Boite(-40, 10, -30, 25));
        final WallEnclos.Enclos enclos = WallEnclos.proposer(boites, 0, ville(72), ville(68), MARGE, ECART, -1);
        assertNotNull(enclos);
        assertEquals(-47, enclos.x0());
        assertEquals(-37, enclos.z0());
        assertEquals(37, enclos.x1());
        assertEquals(32, enclos.z1());
    }

    @Test
    void unBatimentAuRasDeLaLimiteResteDehorsEtLeMurPasseDevant()
    {
        // The hen house reaches z = 66 in a town that ends at 72: no wall fits behind it
        final WallEnclos.Boite poulailler = new WallEnclos.Boite(-50, 55, -40, 66);
        final WallEnclos.Boite maison = new WallEnclos.Boite(20, 20, 30, 30);
        final WallEnclos.Enclos enclos = WallEnclos.proposer(List.of(HOTEL, poulailler, maison), 0, ville(72), ville(68), MARGE, ECART, RETRAIT);
        assertNotNull(enclos);
        assertEquals(List.of(1), enclos.dehors(), "le poulailler seul reste dehors");
        assertTrue(enclos.z1() < poulailler.minZ() - ECART || enclos.x0() > poulailler.maxX() + ECART, "le mur ne traverse pas sa place");
        assertTrue(enclos.x1() >= maison.maxX() + MARGE && enclos.z1() >= maison.maxZ() + MARGE, "la maison est dedans");
        // Wide on the three free sides, stopped in front of the hen house on the fourth
        assertEquals(-64, enclos.x0());
        assertEquals(-64, enclos.z0());
        assertEquals(64, enclos.x1());
        assertEquals(49, enclos.z1());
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
        final WallEnclos.Enclos enclos = WallEnclos.proposer(boites, 0, ronde, ronde, MARGE, ECART, RETRAIT);
        assertNotNull(enclos);
        for (final WallTrace.Point coin : enclos.coins())
        {
            assertTrue(ronde.test(coin.x(), coin.z()), "coin " + coin + " dans la ville");
        }
        assertTrue(enclos.x0() < HOTEL.minX() - ECART && enclos.x1() > HOTEL.maxX() + ECART, "l'hôtel de ville est dedans");
        final WallEnclos.Enclos serre = WallEnclos.proposer(boites, 0, ronde, ronde, MARGE, ECART, -1);
        assertTrue(enclos.x0() <= serre.x0() && enclos.z0() <= serre.z0() && enclos.x1() >= serre.x1() && enclos.z1() >= serre.z1(), "jamais plus petit que le serré");
        assertTrue((long) (enclos.x1() - enclos.x0()) * (enclos.z1() - enclos.z0()) > (long) (serre.x1() - serre.x0()) * (serre.z1() - serre.z0()), "plus large que le serré");
        // The setback: pushed out by 4, the corners are still in the town
        assertTrue(ronde.test(enclos.x0() - RETRAIT, enclos.z0() - RETRAIT) && ronde.test(enclos.x1() + RETRAIT, enclos.z1() + RETRAIT), "retrait gardé");
    }

    /** The town of the check of 24/12: thirteen buildings, all inside the limit, « Pas de rectangle possible ». */
    private static final List<WallEnclos.Boite> VERIF = List.of(new WallEnclos.Boite(76, 2527, 107, 2558), new WallEnclos.Boite(112, 2538, 127, 2553),
      new WallEnclos.Boite(122, 2568, 137, 2575), new WallEnclos.Boite(94, 2562, 109, 2577), new WallEnclos.Boite(42, 2518, 66, 2548),
      new WallEnclos.Boite(71, 2582, 86, 2613), new WallEnclos.Boite(52, 2575, 67, 2590), new WallEnclos.Boite(153, 2520, 181, 2539),
      new WallEnclos.Boite(70, 2561, 85, 2576), new WallEnclos.Boite(102, 2508, 117, 2523), new WallEnclos.Boite(133, 2510, 148, 2525),
      new WallEnclos.Boite(71, 2508, 86, 2523), new WallEnclos.Boite(146, 2552, 161, 2559));

    private static boolean limiteVerif(final int x, final int z)
    {
        final int rang = Math.floorDiv(z, 16) * 16;
        final int debut = rang == 2624 || rang == 2640 ? 16 : 0;
        final int fin = switch (rang)
        {
            case 2448, 2624 -> 175;
            case 2464, 2608 -> 191;
            case 2592 -> 207;
            case 2640 -> 127;
            default -> rang >= 2480 && rang <= 2576 ? 223 : -1;
        };
        return x >= debut && x <= fin;
    }

    private static BiPredicate<Integer, Integer> couvre(final BiPredicate<Integer, Integer> ville, final int avant, final int apres)
    {
        return (x, z) -> ville.test(x - avant, z - avant) && ville.test(x + apres, z - avant) && ville.test(x - avant, z + apres) && ville.test(x + apres, z + apres);
    }

    @Test
    void laVilleDeLaVerificationEstEntouree()
    {
        final BiPredicate<Integer, Integer> tour = couvre(WallEnclosTest::limiteVerif, 3, 4);
        final BiPredicate<Integer, Integer> mur = couvre(WallEnclosTest::limiteVerif, 2, 3);
        final WallEnclos.Enclos enclos = WallEnclos.proposer(VERIF, 0, tour, mur, MARGE, 4, 3, e -> true);
        assertNotNull(enclos);
        assertEquals(List.of(), enclos.dehors(), "tous les bâtiments dedans");
        for (final WallTrace.Point coin : enclos.coins())
        {
            assertTrue(tour.test(coin.x(), coin.z()), "tour " + coin + " dans la ville");
        }
    }

    @Test
    void unCoinDeVilleManquantNeLaisseQuUnBatimentDehors()
    {
        // No land to the south-east: both sides came in together and both houses stayed outside, when one is enough
        final BiPredicate<Integer, Integer> tour = (x, z) -> ville(72).test(x, z) && (x <= 30 || z <= 30);
        final List<WallEnclos.Boite> boites = List.of(HOTEL, new WallEnclos.Boite(40, -5, 50, 5), new WallEnclos.Boite(-5, 40, 5, 50));
        final WallEnclos.Enclos enclos = WallEnclos.proposer(boites, 0, tour, tour, MARGE, ECART, RETRAIT);
        assertNotNull(enclos);
        assertEquals(1, enclos.dehors().size(), "dehors : " + enclos.dehors());
    }

    /** The new player's town of 26/12: three buildings to the east, told « trop près de la limite » when he walled them in by hand. */
    private static final List<WallEnclos.Boite> NEUF = List.of(new WallEnclos.Boite(-175, 2389, -160, 2404), new WallEnclos.Boite(-180, 2410, -165, 2425),
      new WallEnclos.Boite(-194, 2521, -179, 2536), new WallEnclos.Boite(-113, 2503, -98, 2510), new WallEnclos.Boite(-222, 2473, -207, 2480),
      new WallEnclos.Boite(-119, 2480, -104, 2495), new WallEnclos.Boite(-206, 2498, -191, 2513), new WallEnclos.Boite(-176, 2465, -145, 2496),
      new WallEnclos.Boite(-178, 2429, -163, 2444), new WallEnclos.Boite(-125, 2443, -101, 2473), new WallEnclos.Boite(-170, 2507, -142, 2526));

    /** Its limit, chunk by chunk, read off the capture 188 and the box the log gives (-272, 2352 to -47, 2593). */
    private static boolean limiteNeuf(final int x, final int z)
    {
        final int rang = Math.floorDiv(z, 16) * 16;
        final int debut = rang < 2368 ? -224 : rang < 2416 ? -240 : rang < 2528 ? -272 : rang < 2560 ? -256 : -240;
        final int fin = rang < 2400 ? -113 : rang < 2432 ? -65 : rang < 2560 ? -49 : rang < 2576 ? -65 : -129;
        return rang >= 2352 && rang <= 2576 && x >= debut && x <= fin;
    }

    @Test
    void unBatimentHorsDuRectangleNEstPasDitCollerALaLimite()
    {
        final BiPredicate<Integer, Integer> tour = couvre(WallEnclosTest::limiteNeuf, 3, 4);
        final BiPredicate<Integer, Integer> mur = couvre(WallEnclosTest::limiteNeuf, 2, 3);
        final WallEnclos.Enclos enclos = WallEnclos.proposer(NEUF, 7, tour, mur, MARGE, 4, 3, e -> true);
        assertNotNull(enclos);
        assertEquals(List.of(3, 5, 9), enclos.dehors(), "les trois bâtiments de l'est, comme en jeu");
        for (final int index : enclos.dehors())
        {
            assertFalse(WallEnclos.colleALaLimite(NEUF.get(index), mur, 4), "un mur passe tout autour du bâtiment " + index);
        }
        // The hen house of the first test is really against the limit
        assertTrue(WallEnclos.colleALaLimite(new WallEnclos.Boite(-50, 55, -40, 66), ville(68), ECART));
        assertFalse(WallEnclos.colleALaLimite(new WallEnclos.Boite(20, 20, 30, 30), ville(68), ECART));
    }

    @Test
    void leCoupableEstNomme()
    {
        assertEquals(0, WallEnclos.coupable(List.of(HOTEL), 0, ville(12), ville(12), MARGE, ECART), "l'hôtel de ville lui-même");
        // Against the town hall, up to the limit: the wall passes neither behind nor in front
        final WallEnclos.Boite colle = new WallEnclos.Boite(10, -5, 70, 5);
        assertNull(WallEnclos.proposer(List.of(HOTEL, colle), 0, ville(72), ville(68), MARGE, ECART, RETRAIT));
        assertEquals(1, WallEnclos.coupable(List.of(HOTEL, colle), 0, ville(72), ville(68), MARGE, ECART));
    }

    @Test
    void pasDeRectangleQuandLHotelDeVilleToucheLaLimite()
    {
        assertNull(WallEnclos.proposer(List.of(HOTEL), 0, ville(12), ville(12), MARGE, ECART, RETRAIT));
        assertNull(WallEnclos.proposer(List.of(HOTEL), 3, ville(72), ville(72), MARGE, ECART, RETRAIT), "pas d'hôtel de ville");
    }
}
