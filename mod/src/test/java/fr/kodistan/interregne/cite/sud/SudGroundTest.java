package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Site;
import org.junit.jupiter.api.Test;

class SudGroundTest
{
    private static void map(final String title, final int x0, final int z0, final int x1, final int z1, final CitePlan plan, final CiteTerrain t)
    {
        System.out.println("MAP " + title + " x " + x0 + ".." + x1 + " z " + z0 + ".." + z1);
        for (int z = z0; z <= z1; z += 3)
        {
            final StringBuilder sb = new StringBuilder("MAP ").append(String.format("%4d ", z));
            for (int x = x0; x <= x1; x += 3)
            {
                char ch = '.';
                for (final CitePlan.Element e : plan.elements)
                {
                    if (e.shape().containsBlock(x, z))
                    {
                        ch = e.kind().equals("zone_libre") ? 'H' : e.kind().equals("batiment") ? 'B' : e.kind().equals("maisons") ? 'M' : e.kind().equals("parcelle") ? 'P' : 'x';
                    }
                }
                if (ch == '.' && Site.roadDistance(plan, x + 0.5, z + 0.5) < 2) ch = 'r';
                sb.append(ch);
            }
            System.out.println(sb);
        }
    }

    @Test
    void spots()
    {
        final CitePlan plan = CitePlan.load();
        final CiteTerrain t = new CiteTerrain(plan);
        map("mage", 60, 50, 160, 130, plan, t);
        map("bijou", -140, 40, -60, 90, plan, t);
        System.out.println("MAP heights mage: " + t.ground(140, 88) + " " + t.ground(135, 70) + " " + t.ground(112, 105) + " " + t.ground(100, 100));
    }
}
