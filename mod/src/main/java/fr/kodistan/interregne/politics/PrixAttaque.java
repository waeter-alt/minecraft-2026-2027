package fr.kodistan.interregne.politics;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.commerce.Pillages;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.tutorial.Rivale;
import net.minecraft.server.MinecraftServer;

/**
 * What an attack costs: read by the page that shows it and by the attack that takes it, so the price seen is the price paid.
 *
 * @param route    couronnes for the war road, 0 when a road already joins the two towns
 * @param revanche ticks left on the revenge right that makes the Influence free (commerce/Pillages), 0 without it
 */
public record PrixAttaque(long influence, long route, long revanche)
{
    private static final PrixAttaque GRATUITE = new PrixAttaque(0, 0, 0);

    public static PrixAttaque pour(final MinecraftServer server, final int attaquante, final int cible)
    {
        if (Rivale.estRivaleDe(server, attaquante, cible))
        {
            return GRATUITE;
        }
        final long revanche = Pillages.get(server).revanche(attaquante, cible, server.overworld().getGameTime());
        return new PrixAttaque(revanche > 0 ? 0L : Config.WAR_DECLARATION_COST.get(), routeManque(server, attaquante, cible) ? Config.WAR_ROAD_COST.get() : 0L, revanche);
    }

    /** Whether no road joins the two towns, nor is being built between them. */
    static boolean routeManque(final MinecraftServer server, final int a, final int b)
    {
        return RouteRegistry.get(server).roadBetween(a, b) < 0 && !WarRoad.building(a, b);
    }
}
