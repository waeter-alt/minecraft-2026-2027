package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import org.junit.jupiter.api.Test;

class ProbeTest
{
    @Test
    void probe()
    {
        final CitePlan plan = CitePlan.load();
        final CiteTerrain t = new CiteTerrain(plan);
        final StringBuilder sb = new StringBuilder();
        for (int z = -62; z <= -30; z += 1)
        {
            sb.append(z).append(":").append(t.ground(-33, z)).append(" ");
        }
        System.out.println("PROBE z-line x=-33 " + sb);
        for (final CitePlan.Element e : plan.elements)
        {
            if (e.id().equals("eglise_et_clocher_portails") || e.id().equals("tableau_des_groupes"))
            {
                System.out.println("PROBE " + e.id() + " entrance=" + fr.kodistan.interregne.cite.build.Site.entrance(plan, e) + " bounds=" + java.util.Arrays.toString(e.shape().bounds()));
            }
        }
    }
}
