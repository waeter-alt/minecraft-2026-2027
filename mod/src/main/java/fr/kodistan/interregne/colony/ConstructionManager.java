package fr.kodistan.interregne.colony;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs every construction and demolition site on the server tick, our own pace instead of Structurize's queue
 * (which drains as fast as it can, so nothing would be visible).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ConstructionManager
{
    private static final List<Site> SITES = new ArrayList<>();

    private ConstructionManager()
    {
    }

    static void start(final Site site)
    {
        site.start();
        SITES.add(site);
        resync(site);
    }

    /** Whether a site already works at this position (a building's, or a decoration's anchor). */
    public static boolean siteAt(final net.minecraft.core.BlockPos pos)
    {
        for (final Site site : SITES)
        {
            if (pos.equals(site.anchor()))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * The level our site on this building is heading for, or null when none runs there. MineColonies reads it as the
     * building's work order, so its views know a site is running (« Chantier », progress in the hut window).
     */
    @Nullable
    public static Integer siteLevel(final IBuilding building)
    {
        for (final Site site : SITES)
        {
            if (site.building() == building)
            {
                return site.targetLevel();
            }
        }
        return null;
    }

    /**
     * Ticks until the site raising this building to a higher level is done, or -1 when no such site runs.
     */
    public static int upgradeTicksLeft(final IBuilding building)
    {
        for (final Site site : SITES)
        {
            if (site.building() == building && site.targetLevel() > building.getBuildingLevel() && !(site instanceof DemolitionSite))
            {
                return site.ticksLeft();
            }
        }
        return -1;
    }

    /**
     * A site of a town as /admin lists it.
     *
     * @param building the building it works on, null for a wall
     * @param wall     a wall of the town (no building)
     */
    public record SiteView(@Nullable IBuilding building, boolean wall, boolean demolition, BlockPos anchor, int targetLevel, float progress)
    {
    }

    /**
     * The sites running for this town: its buildings' (construction, demolition, repair) and its wall's. Routes are left
     * out: a road belongs to a pair of towns, or to a war whose timing it is part of.
     */
    public static List<SiteView> sitesOf(final IColony colony)
    {
        final List<SiteView> out = new ArrayList<>();
        for (final Site site : SITES)
        {
            if (site.building() != null && site.building().getColony() == colony)
            {
                out.add(new SiteView(site.building(), false, site instanceof DemolitionSite, site.anchor(), site.targetLevel(), site.progress()));
            }
            else if (site.building() == null && colony.getCenter().equals(site.home()))
            {
                out.add(new SiteView(null, true, false, site.anchor(), site.targetLevel(), site.progress()));
            }
        }
        return out;
    }

    /**
     * Finishes at once the site of this town that stands at {@code anchor} (/admin): the same completion as at the end
     * of its time (blueprint data, level up, tutorial event, wall registered), then the site leaves the list, so it never
     * finishes a second time.
     *
     * @return false when this town has no such site
     */
    public static boolean finishNow(final IColony colony, final BlockPos anchor)
    {
        for (final Site site : new ArrayList<>(SITES))
        {
            final boolean ours = site.building() != null ? site.building().getColony() == colony : colony.getCenter().equals(site.home());
            if (!ours || !site.anchor().equals(anchor))
            {
                continue;
            }
            SITES.remove(site);
            try
            {
                site.finishNow();
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Construction site failed while finished by an admin", e);
            }
            resync(site);
            return true;
        }
        return false;
    }

    /**
     * Sends the building's view again, so clients see the site start or end.
     */
    private static void resync(final Site site)
    {
        if (site.building() != null)
        {
            site.building().markDirty();
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (fr.kodistan.interregne.admin.Pause.active())
        {
            return;
        }
        for (final Site site : new ArrayList<>(SITES))
        {
            if (tickSite(site))
            {
                SITES.remove(site);
                resync(site);
            }
        }
    }

    /**
     * One tick of a site, true once it can leave the list. A site that throws is finished at once; if finishing throws
     * too (its completion callback failing again), the site is dropped anyway rather than taking the server down.
     */
    static boolean tickSite(final Site site)
    {
        try
        {
            return site.tick();
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Construction site failed, finishing it at once", e);
            try
            {
                site.finishNow();
            }
            catch (final RuntimeException again)
            {
                InterregneMod.LOGGER.error("Construction site failed again while finished at once, dropped", again);
            }
            return true;
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        for (final Site site : SITES)
        {
            try
            {
                site.finishNow();
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Construction site failed while finished at server stop", e);
            }
        }
        SITES.clear();
    }

    /** Drops the road sites under way, unfinished and unrecorded: a GameTest leaves none to the tests after it. */
    public static void abandonRoads()
    {
        SITES.removeIf(site -> {
            if (site instanceof RouteSite road)
            {
                road.abandon();
                return true;
            }
            return false;
        });
    }

    /**
     * A flying block saved to disk means the server died mid-flight: drop it, its block was already placed or is lost.
     */
    @SubscribeEvent
    public static void onEntityJoin(final EntityJoinLevelEvent event)
    {
        if (event.loadedFromDisk() && event.getEntity().getTags().contains(ConstructionSite.FLYING_TAG))
        {
            event.setCanceled(true);
        }
    }
}
