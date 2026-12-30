package fr.kodistan.interregne.routes.plan;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The profile of a tunnel under a town, along the line of the road that crossed it. */
class TunnelVilleTest
{
    private static final int SOL = 80;
    private static final int LONG = 200;

    private static HeightField plaine()
    {
        final HeightField field = new HeightField(0, 0, LONG, 33);
        for (int x = 0; x < LONG; x++)
        {
            for (int z = 0; z < 33; z++)
            {
                field.set(x, z, SOL, SOL, 0);
            }
        }
        return field;
    }

    private static RoutePlan creuser(final HeightField field, final int debut, final int fin, final int profondeur)
    {
        final int[] x = new int[LONG];
        final int[] z = new int[LONG];
        final boolean[] sous = new boolean[LONG];
        for (int i = 0; i < LONG; i++)
        {
            x[i] = i;
            z[i] = 16;
            sous[i] = i >= debut && i <= fin;
        }
        return RoutePlanner.tunnel(field, x, z, sous, profondeur, SOL, SOL);
    }

    private static void juger(final RoutePlan plan, final int debut, final int fin, final int plafond)
    {
        assertNotNull(plan);
        assertEquals(SOL, plan.y[0]);
        assertEquals(SOL, plan.y[LONG - 1]);
        for (int i = 0; i < LONG; i++)
        {
            assertTrue(i == 0 || Math.abs(plan.y[i] - plan.y[i - 1]) <= 1, "marche trop haute à " + i);
            if (i >= debut && i <= fin)
            {
                assertEquals(RoutePlan.TUNNEL, plan.mode[i], "cellule " + i);
                assertTrue(plan.y[i] <= plafond, "cellule " + i + " à " + plan.y[i]);
            }
        }
        assertEquals(RoutePlan.SURFACE, plan.mode[1]);
        assertEquals(RoutePlan.SURFACE, plan.mode[LONG - 2]);
    }

    @Test
    void sousUneVilleEnPlaine()
    {
        juger(creuser(plaine(), 60, 140, 6), 60, 140, SOL - 6);
        juger(creuser(plaine(), 60, 140, 12), 60, 140, SOL - 12);
    }

    @Test
    void leFondDUnePieceDEauEtLesToitsNeComptentPasCommeLeSol()
    {
        final HeightField field = plaine();
        for (int x = 80; x < 110; x++)
        {
            for (int z = 0; z < 33; z++)
            {
                if (x < 95)
                {
                    field.set(x, z, SOL + 12, SOL + 12, HeightField.BLOCKED);
                }
                else
                {
                    field.set(x, z, SOL - 5, SOL - 5, 0);
                }
            }
        }
        final RoutePlan plan = creuser(field, 60, 140, 6);
        juger(plan, 60, 140, SOL - 6);
        for (int i = 95; i < 110; i++)
        {
            assertTrue(plan.y[i] <= SOL - 11, "le tunnel perce le fond de l'eau à " + i);
        }
    }

    @Test
    void sansPlacePourDescendrePasDeTunnel()
    {
        assertNull(creuser(plaine(), 3, 140, 6));
    }
}
