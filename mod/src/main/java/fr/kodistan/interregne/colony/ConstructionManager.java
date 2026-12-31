package fr.kodistan.interregne.colony;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.managers.interfaces.IColonyPackageManager;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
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

    /** The site laying or taking blocks right now, on the server's thread; null between two. */
    @Nullable
    private static Site enCours;

    private ConstructionManager()
    {
    }

    /** Finishes a site at once, its loose blocks kept from falling as items ({@link #onDrops}). */
    private static void finir(final Site site)
    {
        enCours = site;
        try
        {
            site.finishNow();
        }
        finally
        {
            enCours = null;
        }
    }

    static void start(final Site site)
    {
        site.start();
        SITES.add(site);
        resync(site);
    }

    /**
     * Whether a site works over these columns, whatever its height. One that only knows its anchor counts when that is within
     * {@code portee} blocks.
     *
     * @param sauf the anchors left out
     */
    public static boolean siteSur(final net.minecraft.world.level.levelgen.structure.BoundingBox boite, final int portee,
      final java.util.function.Predicate<BlockPos> sauf)
    {
        for (final Site site : SITES)
        {
            if (sauf.test(site.anchor()))
            {
                continue;
            }
            final var emprise = site.emprise();
            if (emprise == null ? boite.inflatedBy(portee).isInside(site.anchor()) : PlacementOverlap.memesColonnes(boite, emprise))
            {
                return true;
            }
        }
        return false;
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
                finir(site);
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
            syncAbsents(site.building().getColony());
        }
    }

    /**
     * The town's managers standing outside it get its whole view again. MineColonies sends changes only to the players on
     * the town's land, then forgets them: whoever was away (dead and back at the city, on the road) kept a copy where the
     * site was still running, until he walked back in.
     */
    private static void syncAbsents(final IColony colony)
    {
        if (colony == null || colony.getWorld() == null || colony.getWorld().getServer() == null)
        {
            return;
        }
        final IColonyPackageManager views = colony.getPackageManager();
        boolean absent = false;
        for (final ServerPlayer player : colony.getWorld().getServer().getPlayerList().getPlayers())
        {
            final boolean present = player.isAlive() && player.level() == colony.getWorld() && colony.isCoordInColony(colony.getWorld(), player.blockPosition())
                                      && views.getCloseSubscribers().contains(player);
            if (!present && colony.getPermissions().hasPermission(player, Action.RECEIVE_MESSAGES_FAR_AWAY))
            {
                // Taken off first: after a death the set still holds the player's former body
                views.removeImportantColonyPlayer(player);
                views.addImportantColonyPlayer(player);
                absent = true;
            }
        }
        if (absent)
        {
            views.updateSubscribers();
        }
    }

    /**
     * Whether this building is being torn down: it takes no more orders.
     */
    public static boolean enDemolition(final IBuilding building)
    {
        for (final Site site : SITES)
        {
            if (site.building() == building && site instanceof DemolitionSite)
            {
                return true;
            }
        }
        return false;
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
            enCours = site;
            return site.tick();
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Construction site failed, finishing it at once", e);
            try
            {
                finir(site);
            }
            catch (final RuntimeException again)
            {
                InterregneMod.LOGGER.error("Construction site failed again while finished at once, dropped", again);
            }
            return true;
        }
        finally
        {
            enCours = null;
        }
    }

    /**
     * Torches, doors and ladders of the former level came loose as their wall was replaced, and fell as items: some forty for
     * one barracks, free for all. A block with an inventory keeps its own rules.
     */
    @SubscribeEvent
    public static void onDrops(final BlockDropsEvent event)
    {
        if (enCours != null && event.getBreaker() == null && enCours.sien(event.getPos()) && !(event.getBlockEntity() instanceof net.minecraft.world.Container))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        for (final Site site : SITES)
        {
            try
            {
                finir(site);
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
