package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import org.junit.jupiter.api.Test;

class SudGroundTest
{
    @Test
    void ground()
    {
        final CitePlan plan = CitePlan.load();
        final CiteTerrain t = new CiteTerrain(plan);
        for (final String id : new String[] {"atelier_d_armes", "tour_du_mage", "enchanteur", "apothicaire", "bazar", "bijouterie", "forge", "ecuries", "stand_de_tir_a_l_arc"})
        {
            final var e = plan.element(id);
            final Site s = Site.of(plan, t, e, new MemoryCanvas(), "x");
            final StringBuilder sb = new StringBuilder("GROUND " + id + " y=" + e.y() + " " + s.width() + "x" + s.depth() + " " + s.entrance() + " outside:");
            for (int x = 0; x < s.width(); x += Math.max(1, s.width() / 6)) sb.append(' ').append(s.ground(x, s.depth())).append('/').append(s.ground(x, s.depth() + 1)).append('/').append(s.ground(x, s.depth() + 2));
            sb.append(" back:").append(s.ground(s.width() / 2, -1)).append(" left:").append(s.ground(-1, s.depth() / 2)).append(" right:").append(s.ground(s.width(), s.depth() / 2));
            System.out.println(sb);
        }
    }
}
