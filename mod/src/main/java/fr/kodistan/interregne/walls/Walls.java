package fr.kodistan.interregne.walls;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.colony.WallSite;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.WallBuildPayload;
import fr.kodistan.interregne.network.WallSyncPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The server side of colony walls: checks a traced wall again, charges it and starts its site; keeps clients told.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Walls
{
    private static final int MAX_REACH = 160;

    /**
     * Colonies whose wall is being built right now (not saved: a stopping server finishes every site).
     */
    private static final Set<String> BUILDING = new HashSet<>();

    private Walls()
    {
    }

    /**
     * Site duration: half a minute, plus a little per block of wall and per tower, at most two and a half minutes.
     */
    public static int seconds(final WallLayout layout)
    {
        return Math.min(150, 30 + layout.length() / 8 + layout.towers().size() * 2 + layout.gates().size() * 4);
    }

    /**
     * Whether this colony's wall is under construction: caravans wait at its gates until it is done.
     */
    public static boolean building(final IColony colony)
    {
        return building(RegionalTreasury.keyOf(colony));
    }

    static boolean building(final String key)
    {
        return BUILDING.contains(key);
    }

    /**
     * The wall stands as the assault found it, as the garrison does: no breach filled in under the troops' feet, no
     * demolition refunded in the middle of the fight.
     */
    private static final String FROZEN = "Impossible pendant une bataille : la muraille est figée jusqu'à la fin du combat.";

    public static void onBuild(final WallBuildPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            build(player, payload);
        }
    }

    /**
     * The planner's « Bâtir / Modifier / Réparer / Améliorer », as the payload carries it (also driven by GameTests).
     */
    public static void build(final ServerPlayer player, final WallBuildPayload payload)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.serverLevel());
        if (colony == null || !colony.getPermissions().isColonyMember(player))
        {
            return;
        }
        build(player, colony, payload);
    }

    /**
     * What {@link #onBuild} does once the town is known and the player is one of its members: the entry point GameTests
     * call with a stand-in town.
     */
    public static void build(final ServerPlayer player, final IColony colony, final WallBuildPayload payload)
    {
        if (fr.kodistan.interregne.war.WarAssaults.hasAssault(colony))
        {
            refuse(player, FROZEN);
            return;
        }
        final String key = RegionalTreasury.keyOf(colony);
        if (BUILDING.contains(key))
        {
            refuse(player, "La muraille est déjà en chantier.");
            return;
        }
        // The player's own drawing and gates: the planner never sends the roads' gates, the server works them out
        final List<WallTrace.Point> trace = List.copyOf(WallTrace.unflat(payload.points()));
        final List<WallTrace.Point> userGates = List.copyOf(WallTrace.unflat(payload.gates()));
        // Only the drawing is counted: the points added to let a road through never count against the player
        final String taille = WallLayout.tailleRefusee(trace.size(), payload.closed(), userGates.size());
        if (taille != null)
        {
            refuse(player, taille);
            return;
        }
        // Every road the trace meets gets its gate, a tower moved or a straight stretch added if need be: the very
        // function the planner's preview runs, so what is built is what was shown (a road built meanwhile included)
        final WallRegistry registry = WallRegistry.get(player.server);
        final WallRegistry.Wall old = registry.of(colony);
        final WallLayout.Accommodement accommodement = old != null && payload.closed() == old.closed() && trace.equals(old.trace())
            && new HashSet<>(userGates).equals(new HashSet<>(old.userGates())) ? accommoder(player.server, old) : accommoder(player.server, trace, payload.closed(), userGates);
        final List<WallTrace.Point> points = accommodement.points();
        final List<WallTrace.Point> gates = accommodement.gates();
        // An open wall is walked round: only one that closes the town in needs a way through
        if (gates.isEmpty() && payload.closed())
        {
            refuse(player, "Une muraille fermée a besoin d'au moins une porte.");
            return;
        }
        final BlockPos center = colony.getCenter();
        for (final WallTrace.Point point : points)
        {
            if (Math.abs(point.x() - center.getX()) > MAX_REACH || Math.abs(point.z() - center.getZ()) > MAX_REACH)
            {
                refuse(player, "La muraille s'éloigne trop de l'hôtel de ville.");
                return;
            }
        }
        // A new wall is paid in full; a retraced one pays only what it adds
        if (old != null && registry.unfinished(key) && payload.level() <= old.level() && payload.closed() == old.closed() && trace.equals(old.trace())
            && new java.util.HashSet<>(userGates).equals(new java.util.HashSet<>(old.userGates())))
        {
            // A site the server stopped in the middle of: already paid, it picks up where it was left
            replay(player, colony, 0);
            return;
        }
        if (old == null)
        {
            // Only the first wall is locked: one already standing may always be retraced
            final String locked = BuildingUnlocks.wallRefusal(BuildingUnlocks.townHallLevel(colony));
            if (locked != null)
            {
                refuse(player, locked);
                return;
            }
            apply(player, colony, null, points, gates, trace, userGates, payload.closed(), 1, false, false);
            return;
        }
        if (payload.level() <= old.level())
        {
            // The wall's own drawing sent again is a repair: with nothing to put back, there is nothing to pay for
            if (trace.equals(old.trace()) && payload.closed() == old.closed() && new HashSet<>(userGates).equals(new HashSet<>(old.userGates()))
                  && manque(player.serverLevel(), colony) == 0)
            {
                etat(player, colony);
                refuse(player, RIEN_A_REPARER);
                return;
            }
            apply(player, colony, old, points, gates, trace, userGates, payload.closed(), old.level(), true, false);
            return;
        }
        // An upgrade: the whole wall at the next level, on the trace as it stands in the planner
        final int next = old.level() + 1;
        if (next > WallLevels.MAX)
        {
            refuse(player, "La muraille est déjà au niveau maximal.");
            return;
        }
        final int townHall = colony.getBuildingManager().getTownHall() == null ? 0 : colony.getBuildingManager().getTownHall().getBuildingLevel();
        if (townHall < next)
        {
            refuse(player, "Hôtel de ville niveau " + next + " requis.");
            return;
        }
        apply(player, colony, old, points, gates, trace, userGates, payload.closed(), next, false, true);
    }

    /**
     * The trace as it is built: the player's, with every trade road it meets let through by a gate
     * ({@link WallLayout#accommoder}, the planner's preview runs it too).
     */
    public static WallLayout.Accommodement accommoder(final MinecraftServer server, final List<WallTrace.Point> trace, final boolean closed,
      final List<WallTrace.Point> userGates)
    {
        return WallLayout.accommoder(trace, closed, userGates, fr.kodistan.interregne.routes.RouteRegistry.get(server)::onRoad);
    }

    /** Same, for a standing wall whose drawing has not changed. */
    private static WallLayout.Accommodement accommoder(final MinecraftServer server, final WallRegistry.Wall wall)
    {
        return WallLayout.passent(wall.points(), wall.closed(), wall.gates(), fr.kodistan.interregne.routes.RouteRegistry.get(server)::onRoad)
                 ? new WallLayout.Accommodement(wall.points(), wall.gates(), List.of()) : accommoder(server, wall.trace(), wall.closed(), wall.userGates());
    }

    /**
     * Lays the wall out on the ground remembered under the old one (live terrain elsewhere), charges it and starts
     * the site: the old blocks the new wall no longer covers come down first, then the new wall rises.
     *
     * @param difference charge only the difference with the old wall at the same level (a retrace), not the full price
     * @param upgrade    an upgrade of an already-built wall: a wall once placed is improvable whatever happens, so
     *                   the layout is forgiving (see {@link #forgivingReader}) and nothing is ever refused as an obstacle
     */
    private static void apply(final ServerPlayer player, final IColony colony, @Nullable final WallRegistry.Wall old, final List<WallTrace.Point> points,
      final List<WallTrace.Point> gates, final List<WallTrace.Point> trace, final List<WallTrace.Point> userGates, final boolean closed, final int wallLevel,
      final boolean difference, final boolean upgrade)
    {
        final ServerLevel level = player.serverLevel();
        final String key = RegionalTreasury.keyOf(colony);
        final Map<Long, Terrain.Probe> remembered = old == null ? Map.of() : old.ground();
        final Map<Long, Terrain.Probe> ground = new HashMap<>(remembered);
        // A repair (the standing wall's own drawing, unchanged) is as forgiving as an upgrade
        final boolean forgiving = upgrade || old != null && old.trace().equals(trace) && old.closed() == closed;
        // A new wall reads the natural ground as it is: whatever is not natural is seen through anyway, and seeing
        // through "its own" blocks there took natural stone, gravel or andesite (all wall materials) for a wall, sinking
        // the ground on a stony shore. A retraced wall still sees through its own blocks on its old trace.
        final java.util.Set<Long> own = old == null ? Set.of() : WallLayout.ownCells(old.points(), old.closed());
        // The whole trace is read here, wherever the player stands: what his client had not loaded is no reason to refuse
        charger(level, WallLayout.ownCells(points, closed));
        final WallLayout.Claim claim = (x, z) -> colony.isCoordInColony(level, new BlockPos(x, 64, z));
        final WallLayout.Keep keep = forgiving ? huts(colony) : null;
        final WallLayout.Ground reader = forgiving ? forgivingReader(level, ground) : reader(level, colony, ground, own);
        final WallLevels.Level look = WallLevels.of(wallLevel);
        final WallLayout layout = WallLayout.of(points, closed, gates, look, reader, claim, keep);
        if (layout.blocked() > 0 && !forgiving)
        {
            InterregneMod.LOGGER.info("Muraille refusée : causes {}, tracé {} → {}, portes {} → {}", java.util.Arrays.toString(layout.causes()), trace, points, userGates,
              layout.gates());
            refuse(player, raison(layout.causes()));
            return;
        }
        long cost = layout.cost(look);
        if (difference && old != null)
        {
            // Any retouch is paid: what the new trace adds, and never less than the retouch price
            final WallLayout before = WallLayout.of(old.points(), old.closed(), old.gates(), look, reader, claim, keep);
            cost = WallLevels.editCost(cost, before.cost(look), look);
        }
        // The town's first wall is a gift, whatever its length: a player who cannot afford the wall he traced builds
        // none and never finishes the course. Only its gates beyond the first are paid (and given back at its demolition).
        final boolean offered = old == null && WallRegistry.get(player.server).firstWallOffered(key);
        if (player.isCreative())
        {
            cost = 0;
        }
        else if (offered)
        {
            // The wall, its towers and its first gate (free anyway); the further gates keep their price
            cost = layout.gatesCost(look);
        }
        final TreasuryPayment payment = TreasuryPayment.pay(player, colony, cost);
        if (payment == null)
        {
            refuse(player, offered ? "Il te faut " + Wallet.couronnes(cost, null) + " pour les portes en plus (le mur et la première porte sont offerts)."
                             : "Il te faut " + Wallet.couronnes(cost, null) + " pour ce chantier (Trésor compris).");
            return;
        }
        buildSite(player, colony, level, old, points, gates, trace, userGates, closed, wallLevel, ground, reader, claim, layout, cost);
    }

    /**
     * The ground as a standing wall's upgrade or repair reads it: the chunk is loaded if it is not, and every block
     * that is not natural ground (the wall's own, a player's crate, a fence) is read through, so the wall goes down to
     * the real ground and builds over it. Water under the old wall's piles still reads as water (see Terrain).
     */
    public static WallLayout.Ground forgivingReader(final ServerLevel level, final Map<Long, Terrain.Probe> ground)
    {
        final java.util.function.LongPredicate roads = fr.kodistan.interregne.routes.RouteRegistry.get(level.getServer())::onRoad;
        return (x, z) -> {
            final long cell = WallRegistry.cell(x, z);
            final Terrain.Probe known = ground.get(cell);
            if (known != null)
            {
                return known;
            }
            level.getChunk(x >> 4, z >> 4);
            final Terrain.Probe probe = WallLayout.overRoad(Terrain.probe(level, x, z, state -> WallBlocks.isWallBlock(state) || !Terrain.natural(state)), x, z, roads);
            if (probe.loaded())
            {
                ground.put(cell, probe);
            }
            return probe;
        };
    }

    /**
     * The cells of the colony's huts: a forgiving wall leaves them open instead of building over a building.
     */
    public static WallLayout.Keep huts(final IColony colony)
    {
        final List<net.minecraft.world.level.levelgen.structure.BoundingBox> boxes = new ArrayList<>();
        // A stand-in town (GameTests) has no building manager
        if (colony.getBuildingManager() != null && colony.getBuildingManager().getBuildings() != null)
        {
            for (final com.minecolonies.api.colony.buildings.IBuilding building : colony.getBuildingManager().getBuildings().values())
            {
                if (building.getCorners() != null && building.getCorners().getA() != null && building.getCorners().getB() != null)
                {
                    boxes.add(net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(building.getCorners().getA(), building.getCorners().getB()));
                }
            }
        }
        return (x, z) -> {
            for (final net.minecraft.world.level.levelgen.structure.BoundingBox box : boxes)
            {
                if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ())
                {
                    return true;
                }
            }
            return false;
        };
    }

    /**
     * Lays the wall out and starts its construction site — the part {@code apply} runs once payment clears, and
     * {@link #repair} also runs, with no payment of its own (its caller, "Tout reconstruire", already charged the
     * flat retouch price as part of one combined total — see {@link #repairPrice}).
     */
    private static void buildSite(final ServerPlayer player, final IColony colony, final ServerLevel level, @Nullable final WallRegistry.Wall old,
      final List<WallTrace.Point> points, final List<WallTrace.Point> gates, final List<WallTrace.Point> trace, final List<WallTrace.Point> userGates,
      final boolean closed, final int wallLevel, final Map<Long, Terrain.Probe> ground, final WallLayout.Ground reader, final WallLayout.Claim claim, final WallLayout layout, final long cost)
    {
        final String key = RegionalTreasury.keyOf(colony);
        final List<WallBlocks.Step> steps = new ArrayList<>(WallBlocks.of(level, layout, wallLevel, reader, colony.getCenter()));
        final Set<Long> placed = new HashSet<>();
        for (final WallBlocks.Step step : steps)
        {
            if (!step.state().isAir())
            {
                placed.add(step.pos().asLong());
            }
        }
        // Only what changes is rebuilt: a block already standing as it should is left alone
        final int planned = steps.size();
        steps.removeIf(step -> already(level, step));
        if (old != null)
        {
            // What the new wall no longer covers comes down first, never below the ground it stood on
            final List<WallBlocks.Step> removals = new ArrayList<>();
            for (final long packed : old.placed())
            {
                final BlockPos pos = BlockPos.of(packed);
                final Terrain.Probe under = ground.get(WallRegistry.cell(pos.getX(), pos.getZ()));
                if (!placed.contains(packed) && (under == null || pos.getY() > under.ground()))
                {
                    removals.add(new WallBlocks.Step(pos, Blocks.AIR.defaultBlockState(), -1));
                }
            }
            // What hangs on the old wall (ladders, lanterns, banners) goes first: taken down after its support, it
            // would pop off as a loose item on the ground
            removals.sort(Comparator.comparingInt((WallBlocks.Step step) -> level.getBlockState(step.pos()).isCollisionShapeFullBlock(level, step.pos()) ? 1 : 0)
                            .thenComparing(Comparator.comparingInt((WallBlocks.Step step) -> step.pos().getY()).reversed()));
            steps.addAll(0, removals);
        }
        // The way in and out of the gates, once the wall stands. Kept out of the blocks the wall owns: the ground stays opened
        // when the wall comes down, and what was remembered of it no longer holds
        final Set<Long> mur = new HashSet<>();
        for (final Set<Long> blocs : List.of(placed, old == null ? Set.<Long>of() : java.util.Arrays.stream(old.placed()).boxed().collect(java.util.stream.Collectors.toSet())))
        {
            blocs.forEach(packed -> mur.add(WallRegistry.cell(BlockPos.getX(packed), BlockPos.getZ(packed))));
        }
        final fr.kodistan.interregne.terrain.SondeSol.Intouchable emprises = emprises(level, colony);
        final java.util.function.LongPredicate roads = fr.kodistan.interregne.routes.RouteRegistry.get(level.getServer())::onRoad;
        // The town's land and nobody's, as for the terrain brush: never another town's, never the imperial city's
        final fr.kodistan.interregne.terrain.RegleBrosse.Terres terres = fr.kodistan.interregne.terrain.RegleBrosse.terres(level, colony.getID(),
          (x, z) -> fr.kodistan.interregne.cite.CiteGarde.chunkProtege(level, x >> 4, z >> 4) ? fr.kodistan.interregne.terrain.Brosse.Raison.CITE
                      : fr.kodistan.interregne.terrain.Brosse.Raison.AUCUNE);
        final Set<Long> abords = new HashSet<>();
        for (final WallLayout.Gate gate : layout.gates())
        {
            for (int d = -20; d <= 20; d += 10)
            {
                abords.add(WallRegistry.cell(gate.x() + d, gate.z()));
                abords.add(WallRegistry.cell(gate.x(), gate.z() + d));
            }
        }
        charger(level, abords);
        for (final WallBlocks.Step step : WallApproach.steps(level, layout, (x, z) -> !mur.contains(WallRegistry.cell(x, z)) && !emprises.test(x, z)
                                                                                      && !WallLayout.nearRoad(x, z, roads)
                                                                                      && terres.de(x, z) == fr.kodistan.interregne.terrain.Brosse.Raison.AUCUNE))
        {
            ground.remove(WallRegistry.cell(step.pos().getX(), step.pos().getZ()));
            steps.add(step);
        }

        // A retouch that changes a stretch takes the time of that stretch
        final int seconds = fr.kodistan.interregne.tutorial.TutorialSpeed.seconds(colony, fr.kodistan.interregne.tutorial.Parcours.MURAILLES, old == null || planned == 0 ? seconds(layout)
                              : Math.max(5, (int) Math.ceil(seconds(layout) * Math.min(1.0, steps.size() / (double) planned))));
        final long before = old == null ? 0 : old.spent() >= 0 ? old.spent() : valueOf(old, reader, claim);
        final WallRegistry.Wall wall = new WallRegistry.Wall(List.copyOf(points), List.copyOf(gates), closed, wallLevel, ground,
          placed.stream().mapToLong(Long::longValue).toArray(), before + cost, List.copyOf(trace), List.copyOf(userGates));
        final WallRegistry registry = WallRegistry.get(player.server);
        // Saved now, not only once done: a server stopped mid-build must leave a wall that can be resumed or torn
        // down. Until then it owns the old blocks too, so a demolition clears whatever the site had not removed yet.
        final Set<Long> owned = new HashSet<>(placed);
        if (old != null)
        {
            for (final long packed : old.placed())
            {
                owned.add(packed);
            }
        }
        registry.put(colony, new WallRegistry.Wall(wall.points(), wall.gates(), closed, wallLevel, ground, owned.stream().mapToLong(Long::longValue).toArray(),
          wall.spent(), wall.trace(), wall.userGates()));
        registry.unfinished(colony, true);
        // The gift is used up only here, once the first site is really under way: a refusal leaves it whole
        if (old == null && registry.useOffer(key))
        {
            syncOffers(registry);
        }
        BUILDING.add(key);
        Herses.chantier(level, colony, layout, wallLevel);
        sync(player.server, key, wall, true);
        WallSite.launch(level, steps, seconds, wallLevel, bannerOf(colony), colony.getCenter(), player, () -> {
            BUILDING.remove(key);
            registry.put(colony, wall);
            registry.unfinished(colony, false);
            Herses.batie(level, colony, layout, wallLevel);
            sync(player.server, key, wall, false);
            fr.kodistan.interregne.routes.RouteHooks.onWallBuilt(level, colony, layout);
            fr.kodistan.interregne.war.WarAssaults.onWallRepaired(level, colony);
        });
        fr.kodistan.interregne.tutorial.Tutorial.onMuraille(colony, player);
    }

    public static final String RIEN_A_REPARER = "Rien à réparer.";

    /**
     * How many blocks of the town's wall are gone: what « Réparer » would put back. 0 when it stands whole, or there is none.
     * <p>
     * The repair's plan is a little wider than what was built: it goes through a building's margin and past the town's limit,
     * where a new wall's towers stopped. Those cells, and a column the wall already has, count only for the blocks it set.
     * At least 1 while an assault's breach is on the books, or when a road drawn since still waits for its gate.
     */
    public static int manque(final ServerLevel level, final IColony colony)
    {
        final WallRegistry.Wall wall = WallRegistry.get(level.getServer()).of(colony);
        if (wall == null)
        {
            return 0;
        }
        final WallLayout.Accommodement voulu = accommoder(level.getServer(), wall);
        final boolean autre = !voulu.points().equals(wall.points()) || !new HashSet<>(voulu.gates()).equals(new HashSet<>(wall.gates()));
        if (autre || fr.kodistan.interregne.war.WarRuinsData.marked(level.getServer(), RegionalTreasury.keyOf(colony)))
        {
            return 1;
        }
        final WallLayout.Ground reader = forgivingReader(level, new HashMap<>(wall.ground()));
        final WallLayout layout = WallLayout.of(wall.points(), wall.closed(), wall.gates(), WallLevels.of(wall.level()), reader,
          (x, z) -> colony.isCoordInColony(level, new BlockPos(x, 64, z)), huts(colony));
        final Set<Long> placed = new HashSet<>();
        final Set<Long> cells = new HashSet<>();
        for (final long packed : wall.placed())
        {
            placed.add(packed);
            cells.add(WallRegistry.cell(BlockPos.getX(packed), BlockPos.getZ(packed)));
        }
        // Two steps on one block: the last one set is the one that stands
        final Map<BlockPos, WallBlocks.Step> last = new HashMap<>();
        for (final WallBlocks.Step step : WallBlocks.of(level, layout, wall.level(), reader, colony.getCenter()))
        {
            last.put(step.pos(), step);
        }
        final fr.kodistan.interregne.terrain.SondeSol.Intouchable emprises = emprises(level, colony);
        final java.util.function.LongPredicate roads = fr.kodistan.interregne.routes.RouteRegistry.get(level.getServer())::onRoad;
        int manque = 0;
        for (final WallBlocks.Step step : last.values())
        {
            // Snow on the crest, a plant, a player's block on top: in the way of nothing, not a missing block
            if (step.state().isAir() || already(level, step))
            {
                continue;
            }
            final int x = step.pos().getX();
            final int z = step.pos().getZ();
            if (placed.contains(step.pos().asLong())
                  || !cells.contains(WallRegistry.cell(x, z)) && !emprises.test(x, z) && !WallLayout.nearRoad(x, z, roads)
                       && colony.isCoordInColony(level, new BlockPos(x, 64, z)))
            {
                manque++;
            }
        }
        return manque;
    }

    /** Blocks the wall set whose place is empty, among the loaded chunks: cheap, it only tells that something changed. */
    public static int trous(final ServerLevel level, final IColony colony)
    {
        final WallRegistry.Wall wall = WallRegistry.get(level.getServer()).of(colony);
        if (wall == null)
        {
            return 0;
        }
        int trous = 0;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (final long packed : wall.placed())
        {
            pos.set(packed);
            if (level.hasChunkAt(pos) && level.getBlockState(pos).isAir())
            {
                trous++;
            }
        }
        return trous;
    }

    /** The planner opens on a standing wall, or is still open on it: is there anything to repair? */
    public static void onEtat(final WallsNetwork.EtatDemandePayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.serverLevel());
        if (colony != null && colony.getPermissions().isColonyMember(player) && !building(colony)
              && (payload.trous() < 0 || payload.trous() != trous(player.serverLevel(), colony)))
        {
            etat(player, colony);
        }
    }

    private static void etat(final ServerPlayer player, final IColony colony)
    {
        if (player.connection != null)
        {
            PacketDistributor.sendToPlayer(player, new WallsNetwork.EtatPayload(RegionalTreasury.keyOf(colony), manque(player.serverLevel(), colony),
              trous(player.serverLevel(), colony)));
        }
    }

    /** The flat price of fixing whatever a colony's wall is missing against its own saved trace — a pure repair
      * (same trace, same level) always costs exactly a level's retouch price, never more: see {@code editCost} in
      * {@link #apply}. Zero when the colony has no wall. */
    public static long repairPrice(final ServerLevel level, final IColony colony)
    {
        final WallRegistry.Wall wall = WallRegistry.get(level.getServer()).of(colony);
        return wall == null ? 0 : WallLevels.of(wall.level()).retouchPrice();
    }

    /**
     * Replays a colony's own saved wall trace, unchanged: whatever the live world is missing against it — a war
     * breach, a knocked-off ladder, gravel that slid away — gets rebuilt. Unlike {@link #apply}, this never charges
     * the player: it's meant for "Tout reconstruire" ({@link fr.kodistan.interregne.war.WarAssaults#onRebuildAll}),
     * which already folded {@link #repairPrice} into one combined payment alongside any ruined buildings. A no-op
     * only if the colony has no wall at all; an obstacle that has since appeared is never a reason to refuse
     * repairing an already-built wall — that section is simply left out (see WallBlocks).
     */
    public static void repair(final ServerPlayer player, final IColony colony)
    {
        final WallRegistry.Wall wall = WallRegistry.get(player.server).of(colony);
        replay(player, colony, wall == null ? 0 : WallLevels.of(wall.level()).retouchPrice());
    }

    /**
     * Replays the saved wall as {@link #repair} does; {@code spent} is what this adds to the wall's total paid.
     */
    private static void replay(final ServerPlayer player, final IColony colony, final long spent)
    {
        final WallRegistry.Wall wall = WallRegistry.get(player.server).of(colony);
        if (wall == null)
        {
            return;
        }
        final ServerLevel level = player.serverLevel();
        final Map<Long, Terrain.Probe> ground = new HashMap<>(wall.ground());
        final WallLayout.Ground reader = forgivingReader(level, ground);
        final WallLayout.Claim claim = (x, z) -> colony.isCoordInColony(level, new BlockPos(x, 64, z));
        final WallLevels.Level look = WallLevels.of(wall.level());
        final WallLayout layout = WallLayout.of(wall.points(), wall.closed(), wall.gates(), look, reader, claim, huts(colony));
        buildSite(player, colony, level, wall, wall.points(), wall.gates(), wall.trace(), wall.userGates(), wall.closed(), wall.level(), ground, reader, claim, layout,
          spent);
    }

    /**
     * The ground under a wall of this town: what is remembered under its own wall first, then the live terrain as
     * {@link WallGround} reads it (only a building of the town blocks), remembered in turn where a wall may stand.
     */
    private static WallLayout.Ground reader(final ServerLevel level, final IColony colony, final Map<Long, Terrain.Probe> ground, final Set<Long> own)
    {
        final java.util.function.LongPredicate roads = fr.kodistan.interregne.routes.RouteRegistry.get(level.getServer())::onRoad;
        final fr.kodistan.interregne.terrain.SondeSol.Intouchable emprises = emprises(level, colony);
        return (x, z) -> {
            final long cell = WallRegistry.cell(x, z);
            final Terrain.Probe known = ground.get(cell);
            if (known != null)
            {
                return known;
            }
            final Terrain.Probe probe = WallGround.probe(level, x, z, emprises, own.contains(cell), roads);
            if (probe.loaded() && !probe.blocked())
            {
                ground.put(cell, probe);
            }
            return probe;
        };
    }

    /**
     * The footprints of the town's buildings, each at its highest level: the same boxes the terraforming keeps off.
     */
    private static fr.kodistan.interregne.terrain.SondeSol.Intouchable emprises(final ServerLevel level, final IColony colony)
    {
        final List<net.minecraft.world.level.levelgen.structure.BoundingBox> boxes = new ArrayList<>();
        final net.minecraft.world.level.levelgen.structure.BoundingBox everywhere =
          new net.minecraft.world.level.levelgen.structure.BoundingBox(-30_000_000, level.getMinBuildHeight(), -30_000_000, 30_000_000, level.getMaxBuildHeight(), 30_000_000);
        if (colony.getBuildingManager() != null && colony.getBuildingManager().getBuildings() != null)
        {
            for (final com.minecolonies.api.colony.buildings.IBuilding building : colony.getBuildingManager().getBuildings().values())
            {
                if (building.getCorners() != null && building.getCorners().getA() != null && building.getCorners().getB() != null)
                {
                    boxes.add(fr.kodistan.interregne.colony.PlacementOverlap.existingBox(level, building, everywhere));
                }
            }
        }
        return WallGround.emprises(boxes);
    }

    /**
     * Loads the chunks under these cells.
     */
    private static void charger(final ServerLevel level, final Set<Long> cells)
    {
        final Set<Long> chunks = new HashSet<>();
        for (final long cell : cells)
        {
            chunks.add(net.minecraft.world.level.ChunkPos.asLong((int) (cell >> 32) >> 4, (int) cell >> 4));
        }
        for (final long chunk : chunks)
        {
            level.getChunk(net.minecraft.world.level.ChunkPos.getX(chunk), net.minecraft.world.level.ChunkPos.getZ(chunk));
        }
    }

    /**
     * Why the wall is refused, in the player's words, from what its layout counted (see {@link WallLayout#causes}).
     */
    static String raison(final int[] causes)
    {
        return causes[WallLayout.BATIMENT] > 0 ? "La muraille traverse un bâtiment de ta ville : écarte le tracé du bâtiment."
                 : causes[WallLayout.ROUTE] > 0 ? "Un mur ou une tour coupe une route commerciale : une route ne se franchit que par une porte."
                 : causes[WallLayout.HORS_VILLE] > 0 ? "Le tracé sort du territoire de ta ville : ramène les tours à l'intérieur."
                 : causes[WallLayout.RAVIN] > 0 ? "Un ravin est trop profond sous la muraille (plus de " + WallLayout.PLAFOND + " blocs) : contourne-le."
                 : causes[WallLayout.TROP_DE_PORTES] > 0 ? "Trop de portes : " + WallLevels.MAX_GATES + " au plus (celles des routes ne comptent pas)."
                 : "Une porte ne tient pas à sa place : il lui faut un pan droit, nord-sud ou est-ouest.";
    }

    /**
     * Whether this block already stands as the step wants it (same block, same facing): it need not be set again.
     */
    private static boolean already(final ServerLevel level, final WallBlocks.Step step)
    {
        final net.minecraft.world.level.block.state.BlockState current = level.getBlockState(step.pos());
        final net.minecraft.world.level.block.state.BlockState wanted = step.state();
        if (wanted.isAir())
        {
            return current.isAir();
        }
        if (!current.is(wanted.getBlock()))
        {
            return false;
        }
        for (final net.minecraft.world.level.block.state.properties.Property<?> property : wanted.getProperties())
        {
            if (property.getName().equals("facing") && current.hasProperty(property) && !current.getValue(property).equals(wanted.getValue(property)))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * What a wall saved before its spending was kept is worth: its price at its level today.
     */
    private static long valueOf(final WallRegistry.Wall wall, final WallLayout.Ground reader, final WallLayout.Claim claim)
    {
        final WallLevels.Level look = WallLevels.of(wall.level());
        return WallLayout.of(wall.points(), wall.closed(), wall.gates(), look, reader, claim).cost(look);
    }

    /**
     * What tearing this wall down gives back: everything paid for it.
     */
    private static long refundOf(final ServerLevel level, final IColony colony, final WallRegistry.Wall wall)
    {
        if (wall.spent() >= 0)
        {
            return wall.spent();
        }
        final WallLayout.Ground reader = (x, z) -> {
            final Terrain.Probe known = wall.ground().get(WallRegistry.cell(x, z));
            return known != null ? known : WallLayout.overRoad(Terrain.probe(level, x, z), x, z, fr.kodistan.interregne.routes.RouteRegistry.get(level.getServer())::onRoad);
        };
        return valueOf(wall, reader, (x, z) -> true);
    }

    /**
     * The colony's banner, for the gates.
     */
    private static ItemStack bannerOf(final IColony colony)
    {
        final ItemStack banner = new ItemStack(Items.WHITE_BANNER);
        if (colony.getColonyFlag() != null)
        {
            banner.set(DataComponents.BANNER_PATTERNS, colony.getColonyFlag());
        }
        return banner;
    }

    /**
     * Tears the colony's whole wall down, gates and all, in a few seconds: every block it placed above the ground it
     * stood on is broken, the highest first; piles in water become water again. Everything paid for it goes back to the
     * regional treasury.
     */
    public static void onDemolish(final fr.kodistan.interregne.network.WallDemolishPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.serverLevel());
        if (colony == null || !colony.getPermissions().isColonyMember(player))
        {
            return;
        }
        demolish(player, colony);
    }

    /**
     * What {@link #onDemolish} does once the town is known and the player is one of its members (GameTests' entry point).
     */
    public static void demolish(final ServerPlayer player, final IColony colony)
    {
        if (fr.kodistan.interregne.war.WarAssaults.hasAssault(colony))
        {
            refuse(player, FROZEN);
            return;
        }
        final String key = RegionalTreasury.keyOf(colony);
        final WallRegistry registry = WallRegistry.get(player.server);
        final WallRegistry.Wall old = registry.of(colony);
        if (old == null || BUILDING.contains(key))
        {
            return;
        }
        final List<WallBlocks.Step> steps = new ArrayList<>();
        for (final long packed : old.placed())
        {
            final BlockPos pos = BlockPos.of(packed);
            final Terrain.Probe under = old.ground().get(WallRegistry.cell(pos.getX(), pos.getZ()));
            if (under == null || pos.getY() > under.ground())
            {
                steps.add(new WallBlocks.Step(pos, Blocks.AIR.defaultBlockState(), 0));
            }
            else if (under.water())
            {
                steps.add(new WallBlocks.Step(pos, Blocks.WATER.defaultBlockState(), 0));
            }
        }
        // Grass grows back where the wall stood: the soil it smothered and the gate floors
        final java.util.Set<Long> placed = new java.util.HashSet<>();
        for (final long packed : old.placed())
        {
            placed.add(packed);
        }
        final java.util.Set<Long> done = new java.util.HashSet<>();
        for (final long packed : old.placed())
        {
            final BlockPos at = BlockPos.of(packed);
            final long cell = WallRegistry.cell(at.getX(), at.getZ());
            final Terrain.Probe under = old.ground().get(cell);
            if (under == null || under.water() || !done.add(cell))
            {
                continue;
            }
            final BlockPos soil = new BlockPos(at.getX(), under.ground(), at.getZ());
            final net.minecraft.world.level.block.state.BlockState state = player.serverLevel().getBlockState(soil);
            if (state.is(Blocks.DIRT) || placed.contains(soil.asLong()))
            {
                steps.add(new WallBlocks.Step(soil, Blocks.GRASS_BLOCK.defaultBlockState(), 0));
            }
        }
        steps.sort(Comparator.comparingInt((WallBlocks.Step step) -> step.pos().getY()).reversed());
        final int seconds = Math.max(2, Math.min(6, steps.size() / 1500 + 2));
        final long refund = player.isCreative() ? 0 : refundOf(player.serverLevel(), colony, old);
        BUILDING.add(key);
        sync(player.server, key, old, true);
        WallSite.demolish(player.serverLevel(), steps, seconds, player, () -> {
            BUILDING.remove(key);
            registry.remove(colony);
            if (refund > 0)
            {
                RegionalTreasury.get(player.server).credit(colony, refund);
            }
            // An empty wall tells the clients it is gone
            PacketDistributor.sendToAllPlayers(new WallsNetwork.DessinPayload(key, List.of(), List.of()));
            PacketDistributor.sendToAllPlayers(new WallSyncPayload(key, List.of(), List.of(), false, 0, false, 0, false));
        });
    }

    private static String dernierRefus = "";

    /**
     * The last refusal sent to a player, for the GameTests (a stand-in player receives no packet).
     */
    public static String dernierRefus()
    {
        return dernierRefus;
    }

    /**
     * The planner hides the chat: the refusal goes to the client, which writes it above the planner's main button when
     * the planner is open, and in the chat otherwise.
     */
    private static void refuse(final ServerPlayer player, final String message)
    {
        dernierRefus = message;
        if (player.connection == null)
        {
            player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.RED));
            return;
        }
        PacketDistributor.sendToPlayer(player, new fr.kodistan.interregne.network.WallRefusPayload(message));
    }

    private static WallSyncPayload payloadOf(final MinecraftServer server, final String key, final WallRegistry.Wall wall, final boolean building)
    {
        return new WallSyncPayload(key, WallTrace.flat(wall.points()), WallTrace.flat(wall.gates()), wall.closed(), wall.level(), building,
          Math.max(0, wall.spent()), !building && WallRegistry.get(server).unfinished(key));
    }

    /**
     * The player's drawing goes first: the planner, opened again on the wall the next packet brings, loads it back.
     */
    private static WallsNetwork.DessinPayload dessinOf(final String key, final WallRegistry.Wall wall)
    {
        return new WallsNetwork.DessinPayload(key, WallTrace.flat(wall.trace()), WallTrace.flat(wall.userGates()));
    }

    private static void sync(final MinecraftServer server, final String key, final WallRegistry.Wall wall, final boolean building)
    {
        PacketDistributor.sendToAllPlayers(dessinOf(key, wall));
        PacketDistributor.sendToAllPlayers(payloadOf(server, key, wall, building));
    }

    /**
     * Tells every client which towns have had their free first wall: all the others, founded or yet to be, still have
     * it. Sent whole each time it changes (one short key per town).
     */
    static void syncOffers(final WallRegistry registry)
    {
        if (net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null)
        {
            PacketDistributor.sendToAllPlayers(offersOf(registry));
        }
    }

    private static fr.kodistan.interregne.network.WallOfferPayload offersOf(final WallRegistry registry)
    {
        return new fr.kodistan.interregne.network.WallOfferPayload(List.copyOf(registry.offersUsed()));
    }

    /**
     * Chunks claimed around a town hall: MineColonies' 4, 30 % further, so a wall has room inside the colony.
     */
    public static final int COLONY_RADIUS = 5;

    /**
     * Chunks added on top of every building's MineColonies claim (1 at levels 1-3, 2 at 4-5): the border
     * leaves room to trace a wall between the houses and the limit. Applied by AbstractBuildingMixin.
     */
    public static final int BUILDING_CLAIM_BONUS = 2;

    /**
     * New colonies claim COLONY_RADIUS chunks around their town hall; existing ones are widened to it.
     */
    @SubscribeEvent
    public static void onServerStarted(final net.neoforged.neoforge.event.server.ServerStartedEvent event)
    {
        final com.minecolonies.api.configuration.ServerConfiguration config =
          (com.minecolonies.api.configuration.ServerConfiguration) com.minecolonies.core.MineColonies.getConfig().getServer();
        if (config.initialColonySize.get() < COLONY_RADIUS)
        {
            config.initialColonySize.set(COLONY_RADIUS);
        }
        for (final IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            final ServerLevel level = event.getServer().getLevel(colony.getDimension());
            if (level == null || !(colony instanceof com.minecolonies.core.colony.Colony real))
            {
                continue;
            }
            final BlockPos center = colony.getCenter();
            if (!(colony.isCoordInColony(level, center.offset(COLONY_RADIUS * 16, 0, 0)) && colony.isCoordInColony(level, center.offset(-COLONY_RADIUS * 16, 0, 0))))
            {
                com.minecolonies.core.util.ChunkDataHelper.staticClaimInRange(real, true, center, COLONY_RADIUS, level, false);
                InterregneMod.LOGGER.info("Colony {} widened to {} chunks around its town hall", colony.getID(), COLONY_RADIUS);
            }
            // The border hugged the buildings (MineColonies claims 1-2 chunks around each): re-apply the roomier
            // claims of AbstractBuildingMixin so an existing colony gains its wall room without a level-up.
            com.minecolonies.core.util.BackUpHelper.reclaimChunks(real);
        }
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player))
        {
            return;
        }
        for (final Map.Entry<String, WallRegistry.Wall> entry : WallRegistry.get(player.server).all().entrySet())
        {
            PacketDistributor.sendToPlayer(player, dessinOf(entry.getKey(), entry.getValue()));
            PacketDistributor.sendToPlayer(player, payloadOf(player.server, entry.getKey(), entry.getValue(), false));
        }
        // Even with no wall anywhere: the planner of a town without a wall must know its first one is free
        PacketDistributor.sendToPlayer(player, offersOf(WallRegistry.get(player.server)));
        fr.kodistan.interregne.routes.RouteRegistry.get(player.server).send(player);
    }
}
