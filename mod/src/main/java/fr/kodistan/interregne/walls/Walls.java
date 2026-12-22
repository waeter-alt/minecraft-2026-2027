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
    private static final int MAX_POINTS = 64;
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
        return BUILDING.contains(RegionalTreasury.keyOf(colony));
    }

    /**
     * The wall stands as the assault found it, as the garrison does: no breach filled in under the troops' feet, no
     * demolition refunded in the middle of the fight.
     */
    private static final String FROZEN = "Impossible pendant un assaut : la muraille est figée jusqu'à la fin du combat.";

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
        final ServerLevel level = player.serverLevel();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), level);
        if (colony == null || !colony.getPermissions().isColonyMember(player))
        {
            return;
        }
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
        final List<WallTrace.Point> points = WallTrace.unflat(payload.points());
        final List<WallTrace.Point> gates = new ArrayList<>(WallTrace.unflat(payload.gates()));
        final int count = points.size();
        if (count < 2 || count > MAX_POINTS || (payload.closed() && count < 3) || gates.size() > WallLevels.MAX_GATES)
        {
            return;
        }
        // The planner already adds a gate where the trace crosses a trade road; a road built meanwhile gets one too
        gates.addAll(WallLayout.crossings(points, payload.closed(), gates, fr.kodistan.interregne.routes.RouteRegistry.get(player.server)::onRoad));
        if (gates.size() > WallLevels.MAX_GATES)
        {
            refuse(player, "Trop de portes : " + WallLevels.MAX_GATES + " au plus, routes commerciales comprises.");
            return;
        }
        if (gates.isEmpty())
        {
            refuse(player, "Une muraille a besoin d'au moins une porte.");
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
        final WallRegistry registry = WallRegistry.get(player.server);
        final WallRegistry.Wall old = registry.of(colony);
        if (old != null && registry.unfinished(key) && payload.level() <= old.level() && payload.closed() == old.closed() && points.equals(old.points())
            && new java.util.HashSet<>(gates).equals(new java.util.HashSet<>(old.gates())))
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
            apply(player, colony, null, points, gates, payload.closed(), 1, false, false);
            return;
        }
        if (payload.level() <= old.level())
        {
            apply(player, colony, old, points, gates, payload.closed(), old.level(), true, false);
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
            refuse(player, "Il faut un hôtel de ville de niveau " + next + " pour une muraille de niveau " + next + ".");
            return;
        }
        apply(player, colony, old, points, gates, payload.closed(), next, false, true);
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
      final List<WallTrace.Point> gates, final boolean closed, final int wallLevel, final boolean difference, final boolean upgrade)
    {
        final ServerLevel level = player.serverLevel();
        final String key = RegionalTreasury.keyOf(colony);
        final Map<Long, Terrain.Probe> remembered = old == null ? Map.of() : old.ground();
        final Map<Long, Terrain.Probe> ground = new HashMap<>(remembered);
        // A repair (the standing wall's own trace, unchanged) is as forgiving as an upgrade
        final boolean forgiving = upgrade || old != null && old.points().equals(points) && old.closed() == closed;
        final WallLayout.Claim claim = (x, z) -> colony.isCoordInColony(level, new BlockPos(x, 64, z));
        final WallLayout.Keep keep = forgiving ? huts(colony) : null;
        final WallLayout.Ground reader = forgiving ? forgivingReader(level, ground) : strictReader(level, ground, old, points, closed);
        final WallLevels.Level look = WallLevels.of(wallLevel);
        final WallLayout layout = WallLayout.of(points, closed, gates, look, reader, claim, keep);
        if (layout.blocked() > 0 && !forgiving)
        {
            refuse(player, "La muraille touche un bâtiment, se pose sur une route, sort de la ville ou une porte ne tient pas : retire les parties rouges.");
            return;
        }
        long cost = layout.cost(look);
        if (difference && old != null)
        {
            // Any retouch is paid: what the new trace adds, and never less than the retouch price
            final WallLayout before = WallLayout.of(old.points(), old.closed(), old.gates(), look, reader, claim, keep);
            cost = WallLevels.editCost(cost, before.cost(look), look);
        }
        if (player.isCreative())
        {
            cost = 0;
        }
        final TreasuryPayment payment = TreasuryPayment.pay(player, colony, cost);
        if (payment == null)
        {
            refuse(player, "Il te faut " + Wallet.couronnes(cost, null) + " pour ce chantier (trésor régional compris).");
            return;
        }
        if (cost > 0)
        {
            player.sendSystemMessage(Component.literal("Payé : " + payment.describe() + ".").withStyle(ChatFormatting.GRAY));
        }
        buildSite(player, colony, level, old, points, gates, closed, wallLevel, ground, reader, claim, layout, cost);
    }

    /**
     * The ground as a new or retraced wall reads it: through the colony's own wall blocks only, every other
     * non-natural block an obstacle.
     */
    private static WallLayout.Ground strictReader(final ServerLevel level, final Map<Long, Terrain.Probe> ground, @Nullable final WallRegistry.Wall old,
      final List<WallTrace.Point> points, final boolean closed)
    {
        // A new wall looks through wall blocks on its own trace too: those of a site cut short by a server stop
        // before this was saved would otherwise block the very wall that resumes them
        final java.util.Set<Long> own = old == null ? WallLayout.ownCells(points, closed) : WallLayout.ownCells(old.points(), old.closed());
        final java.util.function.LongPredicate roads = fr.kodistan.interregne.routes.RouteRegistry.get(level.getServer())::onRoad;
        return (x, z) -> {
            final long cell = WallRegistry.cell(x, z);
            final Terrain.Probe known = ground.get(cell);
            if (known != null)
            {
                return known;
            }
            final Terrain.Probe probe = WallLayout.overRoad(Terrain.probe(level, x, z, own.contains(cell) ? WallBlocks::isWallBlock : null), x, z, roads);
            if (probe.loaded() && !probe.blocked())
            {
                ground.put(cell, probe);
            }
            return probe;
        };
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
        for (final com.minecolonies.api.colony.buildings.IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            boxes.add(net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(building.getCorners().getA(), building.getCorners().getB()));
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
      final List<WallTrace.Point> points, final List<WallTrace.Point> gates, final boolean closed, final int wallLevel,
      final Map<Long, Terrain.Probe> ground, final WallLayout.Ground reader, final WallLayout.Claim claim, final WallLayout layout, final long cost)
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

        // A retouch that changes a stretch takes the time of that stretch
        final int seconds = fr.kodistan.interregne.tutorial.TutorialSpeed.seconds(colony, fr.kodistan.interregne.tutorial.Parcours.MURAILLES, old == null || planned == 0 ? seconds(layout)
                              : Math.max(5, (int) Math.ceil(seconds(layout) * Math.min(1.0, steps.size() / (double) planned))));
        final long before = old == null ? 0 : old.spent() >= 0 ? old.spent() : valueOf(old, reader, claim);
        final WallRegistry.Wall wall = new WallRegistry.Wall(List.copyOf(points), List.copyOf(gates), closed, wallLevel, ground,
          placed.stream().mapToLong(Long::longValue).toArray(), before + cost);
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
          wall.spent()));
        registry.unfinished(colony, true);
        BUILDING.add(key);
        sync(player.server, key, wall, true);
        WallSite.launch(level, steps, seconds, wallLevel, bannerOf(colony), colony.getCenter(), player, () -> {
            BUILDING.remove(key);
            registry.put(colony, wall);
            registry.unfinished(colony, false);
            sync(player.server, key, wall, false);
            fr.kodistan.interregne.routes.RouteHooks.onWallBuilt(level, colony, layout);
            fr.kodistan.interregne.war.WarAssaults.onWallRepaired(level, colony);
        });
        final String what = old == null ? "Chantier de la muraille lancé" : wallLevel > old.level() ? "Muraille en route vers le niveau " + wallLevel
                              : "Retouche de la muraille lancée";
        player.sendSystemMessage(Component.literal(what + " : " + seconds + " s.").withStyle(ChatFormatting.GOLD));
        fr.kodistan.interregne.tutorial.Tutorial.onMuraille(colony, player);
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
        buildSite(player, colony, level, wall, wall.points(), wall.gates(), wall.closed(), wall.level(), ground, reader, claim, layout, spent);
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
                player.sendSystemMessage(Component.literal("Remboursé : " + Wallet.couronnes(refund, null) + " au trésor régional.").withStyle(ChatFormatting.GRAY));
            }
            // An empty wall tells the clients it is gone
            PacketDistributor.sendToAllPlayers(new WallSyncPayload(key, List.of(), List.of(), false, 0, false, 0, false));
        });
        player.sendSystemMessage(Component.literal("La muraille tombe.").withStyle(ChatFormatting.GOLD));
    }

    private static void refuse(final ServerPlayer player, final String message)
    {
        player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.RED));
    }

    private static WallSyncPayload payloadOf(final MinecraftServer server, final String key, final WallRegistry.Wall wall, final boolean building)
    {
        return new WallSyncPayload(key, WallTrace.flat(wall.points()), WallTrace.flat(wall.gates()), wall.closed(), wall.level(), building,
          Math.max(0, wall.spent()), !building && WallRegistry.get(server).unfinished(key));
    }

    private static void sync(final MinecraftServer server, final String key, final WallRegistry.Wall wall, final boolean building)
    {
        PacketDistributor.sendToAllPlayers(payloadOf(server, key, wall, building));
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
            PacketDistributor.sendToPlayer(player, payloadOf(player.server, entry.getKey(), entry.getValue(), false));
        }
        fr.kodistan.interregne.routes.RouteRegistry.get(player.server).send(player);
    }
}
