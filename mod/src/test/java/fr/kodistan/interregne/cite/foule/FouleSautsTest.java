package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.foule.FouleGraphe.Voie;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nobody jumps (Duncan's visit of 2026-12-11: passers-by seen leaping a few blocks): on the city's real ways, the
 * clients' whole crowd walked 6,000 ticks by {@link FouleSim} then {@link FouleLissage}, with blocks that refuse one
 * cell in three to the side steps and a player crossing the crowd along a way. At every tick, everybody moves at most
 * {@link #PLAN} in plan and {@link #HAUTEUR} in height: the walk (0.06), the seam of a turn (0.03), the side step (0.03)
 * and the gap to the player (0.03) add up to 0.15 in plan. A jump of the old walk was 0.5 to 2 blocks.
 */
class FouleSautsTest
{
    static final double PLAN = 0.16;
    static final double HAUTEUR = 0.10;
    private static final int TICKS = 6000;
    /** The fake player's pace along its way, a little faster than the crowd so it catches up with some. */
    private static final double JOUEUR = 0.1;

    @Test
    void sixThousandTicksWithoutAJump()
    {
        final FouleGraphe voies = FouleDensiteTest.voies();
        final FouleZones zones = FouleDensiteTest.zones();
        final FouleSim sim = new FouleSim(voies, zones, FouleDensiteTest.GRAINE_CLIENT, FouleDensiteTest.client(voies));
        final FouleLissage lissage = new FouleLissage(sim);
        final FouleLissage.Libre libre = (x, y, z) -> !zones.dedans(x, z)
          && Math.floorMod((long) Math.floor(x) * 31 + (long) Math.floor(y) * 7 + (long) Math.floor(z) * 17, 3L) != 0;

        // The player walks back and forth along the longest way, through whoever walks it
        Voie route = voies.voies().get(0);
        for (final Voie v : voies.voies())
        {
            route = v.size() > route.size() ? v : route;
        }
        double s = 0;
        int sens = 1;

        double planMax = 0;
        double hautMax = 0;
        long proches = 0;
        final List<String> sauts = new ArrayList<>();
        for (int t = 0; t < TICKS; t++)
        {
            s += sens * JOUEUR;
            if (s <= 0 || s >= route.size() - 1)
            {
                s = Math.max(0, Math.min(route.size() - 1, s));
                sens = -sens;
            }
            final int i = Math.min(route.size() - 2, (int) Math.floor(s));
            final double px = route.x()[i] + 0.5 + (route.x()[i + 1] - route.x()[i]) * (s - i);
            final double pz = route.z()[i] + 0.5 + (route.z()[i + 1] - route.z()[i]) * (s - i);

            sim.step();
            lissage.pas(t, px, pz, 128, libre);
            for (int k = 0; k < lissage.nombre(); k++)
            {
                final double plan = Math.hypot(lissage.x1(k) - lissage.x0(k), lissage.z1(k) - lissage.z0(k));
                final double haut = Math.abs(lissage.y1(k) - lissage.y0(k));
                planMax = Math.max(planMax, plan);
                hautMax = Math.max(hautMax, haut);
                if (Math.hypot(lissage.x1(k) - px, lissage.z1(k) - pz) < 1)
                {
                    proches++;
                }
                if ((plan > PLAN || haut > HAUTEUR || lissage.saut(k)) && sauts.size() < 20)
                {
                    sauts.add(String.format(Locale.ROOT, "tick %d, passant %d : %.3f en plan, %.3f en hauteur%s, à %.1f %.1f %.1f", t, k, plan, haut,
                      lissage.saut(k) ? " (saut)" : "", lissage.x1(k), lissage.y1(k), lissage.z1(k)));
                }
            }
        }
        System.out.printf(Locale.ROOT, "Foule : %d passants, %d ticks, pas max %.3f en plan et %.3f en hauteur, %d bifurcations, %d passages à moins d'un bloc du joueur%n",
          sim.passants().size(), TICKS, planMax, hautMax, sim.bifurcations(), proches);
        assertTrue(sauts.isEmpty(), "sauts :\n" + String.join("\n", sauts));
        assertTrue(sim.bifurcations() >= 500, "too few turns at a crossing to tell: " + sim.bifurcations());
        assertTrue(proches > 0, "the player never came near anybody: the gap was not tried");
        assertEquals(0, sim.refus(), "steps refused at a zone's edge, or seams cut short");
    }

    @Test
    void theSeamWearsAway()
    {
        final FouleGraphe voies = FouleDensiteTest.voies();
        final FouleSim sim = new FouleSim(voies, FouleDensiteTest.zones(), FouleDensiteTest.GRAINE_CLIENT, FouleDensiteTest.client(voies));
        double max = 0;
        for (int t = 0; t < 2000; t++)
        {
            sim.step();
            for (final FouleSim.Passant p : sim.passants())
            {
                max = Math.max(max, p.raccord());
            }
        }
        System.out.printf(Locale.ROOT, "Foule : raccord le plus long %.2f bloc%n", max);
        assertTrue(max > 0.03, "no seam was ever left: the turns do not land beside the old place");
        assertTrue(max < 4, "a seam of " + max + " blocks: a turn lands too far away");
    }
}
