package fr.kodistan.interregne.colony;

import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHall;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent;
import com.minecolonies.api.util.ColonyUtils;
import com.minecolonies.api.util.Utils;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.core.colony.workorders.AbstractWorkOrder;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderDecoration;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.production.FarmFields;
import fr.kodistan.interregne.production.Farms;
import fr.kodistan.interregne.production.HutProduction;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.production.WaterSeal;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateRequirements;
import fr.kodistan.interregne.routes.RouteRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE.TAG_BLUEPRINTDATA;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_NAME;

/**
 * Replaces the builder workflow: a build, upgrade, repair or decoration order is paid by the requesting player
 * and placed directly, without ever entering the colony's work manager.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class InstantBuilder
{
    /**
     * Building orders paid and waiting for their blueprint, by dimension and position, with the game time they were
     * paid at. The site only exists once the blueprint is loaded: without this, a second "Améliorer" in that moment
     * (two members, or a window reopened at once) was paid again and laid the same plan twice.
     */
    private static final java.util.Map<String, Long> PREPARING = new java.util.HashMap<>();

    /** A blueprint that never answers does not lock its building for good: one minute at most. */
    private static final long PREPARING_TICKS = 20L * 60;

    private InstantBuilder()
    {
    }

    /**
     * Orders still waiting for their plan die with the server; their time, read in the next world (younger in single
     * player), would hold their spot for as long as the gap.
     */
    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        PREPARING.clear();
    }

    private static String preparingKey(final ServerLevel level, final BlockPos pos)
    {
        return level.dimension().location() + "|" + pos.asLong();
    }

    /**
     * Whether an order at this position would be turned away right now: a site runs there, or one is paid and waiting
     * for its blueprint. What pays for several orders at once ("Tout reconstruire") leaves those out of its bill.
     */
    public static boolean busy(final ServerLevel level, final BlockPos pos)
    {
        final Long since = PREPARING.get(preparingKey(level, pos));
        return ConstructionManager.siteAt(pos) || since != null && level.getGameTime() - since < PREPARING_TICKS;
    }

    /** Whether an order paid and still waiting for its blueprint has its anchor in this box. */
    public static boolean enPreparation(final ServerLevel level, final net.minecraft.world.level.levelgen.structure.BoundingBox boite,
      final java.util.function.Predicate<BlockPos> sauf)
    {
        final String monde = level.dimension().location() + "|";
        return PREPARING.entrySet().stream()
                 .filter(e -> e.getKey().startsWith(monde) && level.getGameTime() - e.getValue() < PREPARING_TICKS)
                 .map(e -> BlockPos.of(Long.parseLong(e.getKey().substring(monde.length()))))
                 .anyMatch(pos -> boite.isInside(pos) && !sauf.test(pos));
    }

    /**
     * Try to take over a new work order.
     *
     * @return true if the order was handled here and must not reach the builders.
     */
    public static boolean tryTakeOver(final IColony colony, final IServerWorkOrder order)
    {
        if (!Config.INSTANT_BUILD.get()
              || !(order instanceof WorkOrderBuilding || order instanceof WorkOrderDecoration)
              || !(colony.getWorld() instanceof ServerLevel level))
        {
            return false;
        }

        final ServerPlayer player = BuildContext.requester();
        final String barracksRefusal = order instanceof WorkOrderBuilding ? fr.kodistan.interregne.garrison.CaserneRules.refusal(colony,
          colony.getBuildingManager().getBuilding(order.getLocation())) : null;
        if (barracksRefusal != null)
        {
            if (player != null)
            {
                player.sendSystemMessage(Component.literal(barracksRefusal).withStyle(ChatFormatting.RED));
            }
            return true;
        }
        if (order instanceof WorkOrderBuilding && order.getWorkOrderType() == WorkOrderType.REMOVE)
        {
            final String refusal = refusDemolition(colony, colony.getBuildingManager().getBuilding(order.getLocation()));
            if (refusal != null)
            {
                if (player != null)
                {
                    player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
                }
                return true;
            }
        }
        if (order instanceof WorkOrderBuilding && order.getWorkOrderType() != WorkOrderType.REPAIR && order.getWorkOrderType() != WorkOrderType.REMOVE)
        {
            final IBuilding building = colony.getBuildingManager().getBuilding(order.getLocation());
            final ITownHall townHall = colony.getBuildingManager().getTownHall();
            final String refusal = !(building instanceof ITownHall) && !colony.isCoordInColony(level, order.getLocation()) ? TownHallCap.OUTSIDE
                                     : TownHallCap.refusal(building instanceof ITownHall, order.getTargetLevel(), townHall == null ? 0 : townHall.getBuildingLevel());
            if (refusal != null)
            {
                if (player != null)
                {
                    player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
                }
                return true;
            }
        }
        if (player != null && FarmChoice.ask(player, colony, order))
        {
            // Resumed by proceed() once the player has picked the farm's crop
            return true;
        }
        return proceed(colony, order, player);
    }

    /**
     * Pay for and start a work order.
     */
    public static boolean proceed(final IColony colony, final IServerWorkOrder order, @Nullable final ServerPlayer player)
    {
        final ServerLevel level = (ServerLevel) colony.getWorld();
        final String preparing = preparingKey(level, order.getLocation());
        if (busy(level, order.getLocation()))
        {
            if (player != null)
            {
                player.sendSystemMessage(Component.literal("Un chantier est déjà en cours ici : attends qu'il soit fini.").withStyle(ChatFormatting.RED));
            }
            return true;
        }
        if (order instanceof WorkOrderDecoration)
        {
            // A decoration's price depends on its size, known once its blueprint is loaded: its spot is held meanwhile
            PREPARING.put(preparing, level.getGameTime());
            takeOverDecoration(colony, level, order, player, preparing);
            return true;
        }
        // Regional crates (from level 2): checked before any Couronne is charged
        final CrateRequirements.Plan crates = CrateRequirements.plan(colony, order, player);
        if (crates.refused())
        {
            return true;
        }
        // Free because nobody pays (creative, or no player), not because "Tout reconstruire" already paid: no colony XP then
        final boolean free = !BuildContext.prepaid() && (player == null || player.isCreative());
        final int cost = free || BuildContext.prepaid() ? 0 : costOf(colony, order);
        // Regional treasury: the colony's treasury pays first, the coins carried make up the rest
        final TreasuryPayment payment = TreasuryPayment.pay(player, colony, cost);
        if (payment == null)
        {
            player.sendSystemMessage(Component.literal("Il te faut " + Wallet.couronnes(cost, null) + " pour ce chantier (Trésor : "
                                                         + Wallet.format(RegionalTreasury.get(level.getServer()).balance(colony)) + ", sur toi : "
                                                         + Wallet.format(Wallet.value(purse(player))) + ").")
                                       .withStyle(ChatFormatting.RED));
            return true;
        }
        crates.take();
        PREPARING.put(preparing, level.getGameTime());

        final IBuilding building = order instanceof WorkOrderBuilding ? colony.getBuildingManager().getBuilding(order.getLocation()) : null;
        order.loadBlueprint(level, blueprint -> level.getServer().execute(() -> {
            PREPARING.remove(preparing);
            if (blueprint == null)
            {
                InterregneMod.LOGGER.warn("Instant build: no blueprint for {} at {}", order.getStructurePath(), order.getLocation());
                if (player != null)
                {
                    payment.refund(player, colony);
                    crates.refund();
                    player.sendSystemMessage(Component.literal("Plan introuvable, chantier annulé et remboursé.").withStyle(ChatFormatting.RED));
                }
                return;
            }

            final Component encroached = order.getWorkOrderType() == WorkOrderType.REMOVE ? null : farmEncroachment(level, colony, order, building, blueprint);
            if (encroached != null)
            {
                if (player != null)
                {
                    payment.refund(player, colony);
                    crates.refund();
                    player.sendSystemMessage(encroached);
                }
                InterregneMod.LOGGER.info("Instant build refused at {}: {}", order.getLocation(), encroached.getString());
                return;
            }

            if (order.getWorkOrderType() == WorkOrderType.REMOVE)
            {
                ConstructionManager.start(new DemolitionSite(level, colony, order, building, blueprint));
                if (player != null)
                {
                    player.sendSystemMessage(Component.literal("Démolition lancée : ")
                                               .append(DecoNames.of(order))
                                               .withStyle(ChatFormatting.GOLD));
                }
                return;
            }

            if (free && (order.getWorkOrderType() == WorkOrderType.BUILD || order.getWorkOrderType() == WorkOrderType.UPGRADE))
            {
                fr.kodistan.interregne.rpg.xp.ChantiersGratuits.marquer(colony, order.getLocation());
            }
            ConstructionManager.start(new ConstructionSite(level, colony, order, building, blueprint, player));
            if (player != null)
            {
                player.sendSystemMessage(Component.literal("Chantier lancé : ")
                                           .append(DecoNames.of(order))
                                           .withStyle(ChatFormatting.GOLD));
            }
            fr.kodistan.interregne.tutorial.Tutorial.onChantier(colony, player);
        }));
        return true;
    }

    /**
     * Finish an order once its blueprint is fully placed, mirroring what a builder does on completion.
     */
    static void complete(final IColony colony, final IServerWorkOrder order, @Nullable final IBuilding building, final Blueprint blueprint)
    {
        final ServerLevel level = (ServerLevel) colony.getWorld();
        syncBlueprintData(level, order.getLocation(), blueprint);

        if (order instanceof WorkOrderBuilding workOrderBuilding && building != null)
        {
            // Levels normally come from the hut's schematic data; fall back like the builder does if it was missing
            if (building.getBuildingLevel() < order.getTargetLevel())
            {
                building.onUpgradeComplete(order.getTargetLevel());
                building.setBuildingLevel(order.getTargetLevel());
            }
            IMinecoloniesAPI.getInstance().getEventBus().post(new BuildingConstructionModEvent(building, workOrderBuilding));
            building.markDirty();
        }
        if (order instanceof AbstractWorkOrder abstractOrder)
        {
            abstractOrder.onCompleted(colony, null);
        }
        // A build or an upgrade lays the whole plan as a repair does: the building stands again, whichever the player chose
        if (building != null && order instanceof WorkOrderBuilding && order.getWorkOrderType() != WorkOrderType.REMOVE)
        {
            fr.kodistan.interregne.war.WarAssaults.onRepairCompleted(level, colony, building.getID());
        }
        if (building != null && order instanceof WorkOrderBuilding)
        {
            try
            {
                if (order.getWorkOrderType() != WorkOrderType.REPAIR)
                {
                    if (Huts.FISHERMAN.equals(Huts.id(building)))
                    {
                        WaterSeal.seal(level, building);
                    }
                    HutProduction.afterConstruction(level, colony, building);
                }
                else if (Huts.FARMER.equals(Huts.id(building)))
                {
                    // A repair lays the plan again, air included on the field: plant it anew
                    FarmFields.plant(level, building.getPosition(), Farms.cropOf(level.getServer(), building));
                }
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Setting up {} after construction failed", building.getPosition(), e);
            }
        }

        final BlockPos pos = order.getLocation();
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 40, 2.0, 1.5, 2.0, 0.1);
        colony.getMessagePlayerEntities().forEach(p -> p.sendSystemMessage(
          Component.literal("Chantier terminé : ").append(DecoNames.of(order)).withStyle(ChatFormatting.GREEN)));
    }

    /**
     * Why this building may not be torn down, or null: the town hall is the town itself, and an assault's target must not
     * vanish under the attacker.
     */
    @Nullable
    public static String refusDemolition(final IColony colony, @Nullable final IBuilding building)
    {
        if (building instanceof ITownHall)
        {
            return "L'hôtel de ville ne se démolit pas.";
        }
        return fr.kodistan.interregne.war.WarAssaults.hasAssault(colony) ? "Impossible de démolir pendant une bataille." : null;
    }

    /**
     * Finish a demolition: the building leaves the town, with its hut block and those of the buildings its plan held.
     * MineColonies only flags it as torn down and keeps its level, so everything that reads the town's buildings
     * (tutorial, catalogue, recruiting) went on taking bare ground for a finished building.
     */
    public static void completeDemolition(final IColony colony, final IServerWorkOrder order, @Nullable final IBuilding building)
    {
        if (building != null)
        {
            if (Huts.FARMER.equals(Huts.id(building)))
            {
                FarmFields.forget((ServerLevel) colony.getWorld(), building.getPosition());
            }
            if (order instanceof WorkOrderBuilding workOrderBuilding)
            {
                IMinecoloniesAPI.getInstance().getEventBus().post(new BuildingConstructionModEvent(building, workOrderBuilding));
            }
        }
        if (order instanceof AbstractWorkOrder abstractOrder)
        {
            abstractOrder.onCompleted(colony, null);
        }
        if (building != null)
        {
            retirer((ServerLevel) colony.getWorld(), colony, building);
        }
    }

    private static void retirer(final ServerLevel level, final IColony colony, final IBuilding building)
    {
        final List<BlockPos> huts = new ArrayList<>();
        huts.add(building.getPosition());
        for (int i = 0; i < huts.size(); i++)
        {
            final IBuilding each = colony.getBuildingManager().getBuilding(huts.get(i));
            if (each != null)
            {
                each.getChildren().stream().filter(child -> !huts.contains(child)).forEach(huts::add);
            }
        }
        // Takes the children along, frees the residents and workers, drops what the hut block held
        building.destroy();
        for (final BlockPos hut : huts)
        {
            if (level.getBlockState(hut).getBlock() instanceof AbstractBlockHut<?>)
            {
                level.destroyBlock(hut, false);
            }
        }
    }

    /**
     * Decorations pay by size: one Couronne per so many blocks (at least the flat decoration cost), and regional
     * crates (wood and stone in turn) for the big ones.
     */
    private static void takeOverDecoration(final IColony colony, final ServerLevel level, final IServerWorkOrder order, @Nullable final ServerPlayer player,
      final String preparing)
    {
        order.loadBlueprint(level, blueprint -> level.getServer().execute(() -> {
            PREPARING.remove(preparing);
            if (blueprint == null)
            {
                InterregneMod.LOGGER.warn("Instant build: no blueprint for {} at {}", order.getStructurePath(), order.getLocation());
                if (player != null)
                {
                    player.sendSystemMessage(Component.literal("Plan introuvable, chantier annulé.").withStyle(ChatFormatting.RED));
                }
                return;
            }
            final long blocks = blueprint.getBlockInfoAsList().stream().filter(info -> !info.getState().isAir()).count();
            final boolean free = player == null || player.isCreative();
            final int cost = free ? 0 : BuildCosts.forDecoration(blocks);
            final CrateRequirements.Plan crates = free ? CrateRequirements.Plan.NONE : CrateRequirements.plan(colony, player, CrateRequirements.forDecoration(blocks));
            if (crates.refused())
            {
                return;
            }
            final TreasuryPayment payment = TreasuryPayment.pay(player, colony, cost);
            if (payment == null)
            {
                player.sendSystemMessage(Component.literal("Il te faut " + Wallet.couronnes(cost, null) + " pour cette décoration (Trésor : "
                                                             + Wallet.format(RegionalTreasury.get(level.getServer()).balance(colony)) + ", sur toi : "
                                                             + Wallet.format(Wallet.value(purse(player))) + ").")
                                           .withStyle(ChatFormatting.RED));
                return;
            }
            crates.take();
            ConstructionManager.start(new ConstructionSite(level, colony, order, null, blueprint, player));
            if (player != null)
            {
                player.sendSystemMessage(Component.literal("Chantier lancé : ")
                                           .append(DecoNames.of(order))
                                           .withStyle(ChatFormatting.GOLD));
            }
            fr.kodistan.interregne.tutorial.Tutorial.onDecoration(colony, player);
        }));
    }

    /**
     * A farm of an old world was built from MineColonies' plan; upgrading or repairing it now lays our plan, wider by its
     * field, and Structurize would flatten whatever stands there (neighbouring hut, road, a player's building) without a
     * word. Only the cells our plan actually changes outside the farm's current footprint are looked at: natural ground,
     * plants and trees may go, anything else stops the order.
     *
     * @return why the order cannot go on, or null.
     */
    @Nullable
    private static Component farmEncroachment(final ServerLevel level, final IColony colony, final IServerWorkOrder order,
      @Nullable final IBuilding building, final Blueprint blueprint)
    {
        if (building == null || building.getBuildingLevel() < 1 || !Huts.FARMER.equals(Huts.id(building)))
        {
            return null;
        }
        // The plan as it was really built is what the hut block remembers; the building's own corners may have been
        // worked out again from the plan served today, which is already ours
        final Tuple<BlockPos, BlockPos> built = level.getBlockEntity(building.getPosition()) instanceof IBlueprintDataProviderBE provider
                                                  && !provider.getSchematicName().isEmpty() ? provider.getInWorldCorners() : building.getCorners();
        final BoundingBox current = BoundingBox.fromCorners(built.getA(), built.getB());
        if (current.getXSpan() <= 1 && current.getZSpan() <= 1)
        {
            // Corners unknown (MineColonies falls back on the hut's own position): nothing to compare with
            return null;
        }
        // Rotates the plan the way the placer will (a no-op once rotated), so the cells read here are the cells it writes
        final Tuple<BlockPos, BlockPos> corners = ColonyUtils.calculateCorners(order.getLocation(), level, blueprint, order.getRotationMirror());
        final BlockPos origin = corners.getA();
        final BoundingBox planned = BoundingBox.fromCorners(corners.getA(), corners.getB());
        if (current.minX() <= planned.minX() && current.minY() <= planned.minY() && current.minZ() <= planned.minZ()
              && current.maxX() >= planned.maxX() && current.maxY() >= planned.maxY() && current.maxZ() >= planned.maxZ())
        {
            return null;
        }

        final List<IBuilding> neighbours = new ArrayList<>();
        for (final IBuilding other : colony.getBuildingManager().getBuildings().values())
        {
            if (other != building && BoundingBox.fromCorners(other.getCorners().getA(), other.getCorners().getB()).intersects(planned))
            {
                neighbours.add(other);
            }
        }
        final RouteRegistry roads = RouteRegistry.get(level.getServer());
        final BlockState[] palette = blueprint.getPalette();
        final short[][][] structure = blueprint.getStructure();
        int count = 0;
        Component first = null;
        BlockPos firstAt = null;
        for (int y = 0; y < blueprint.getSizeY(); y++)
        {
            for (int z = 0; z < blueprint.getSizeZ(); z++)
            {
                for (int x = 0; x < blueprint.getSizeX(); x++)
                {
                    final BlockPos pos = origin.offset(x, y, z);
                    if (current.isInside(pos))
                    {
                        continue;
                    }
                    final BlockState wanted = palette[structure[y][z][x] & 0xFFFF];
                    // Structurize's substitution blocks keep whatever is there
                    if ("structurize".equals(BuiltInRegistries.BLOCK.getKey(wanted.getBlock()).getNamespace()))
                    {
                        continue;
                    }
                    final BlockState there = level.getBlockState(pos);
                    if (there.equals(wanted))
                    {
                        continue;
                    }
                    Component what = null;
                    for (final IBuilding other : neighbours)
                    {
                        if (BoundingBox.fromCorners(other.getCorners().getA(), other.getCorners().getB()).isInside(pos))
                        {
                            what = Component.translatable(other.getBuildingDisplayName());
                            break;
                        }
                    }
                    if (what == null && roads.inBand(pos.getX(), pos.getZ()) && !there.isAir())
                    {
                        what = Component.literal("une route");
                    }
                    if (what == null && !natural(level, pos, there))
                    {
                        what = there.getBlock().getName();
                    }
                    if (what != null)
                    {
                        count++;
                        if (first == null)
                        {
                            first = what;
                            firstAt = pos;
                        }
                    }
                }
            }
        }
        InterregneMod.LOGGER.info("Farm {} grows past the footprint it was built with ({} to {}): {} cell(s) in the way", building.getPosition(), current, planned, count);
        if (first == null)
        {
            return null;
        }
        return Component.literal(order.getWorkOrderType() == WorkOrderType.REPAIR ? "Réparation impossible" : "Amélioration impossible")
          .append(" : le plan de la ferme, agrandi pour son champ, empiète sur ")
          .append(first)
          .append(" (" + firstAt.toShortString() + ")" + (count > 1 ? " et " + (count - 1) + " autre(s) bloc(s)" : "")
                    + ". Libère la place autour de la ferme : chantier annulé et remboursé.")
          .withStyle(ChatFormatting.RED);
    }

    /**
     * Ground, water, plants and trees that a plan may overwrite without destroying anything a player built.
     */
    private static boolean natural(final ServerLevel level, final BlockPos pos, final BlockState state)
    {
        return state.isAir() || state.canBeReplaced()
                 || level.getBlockEntity(pos) == null && (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                                                            || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.SNOW)
                                                            || state.is(BlockTags.ICE) || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)
                                                            || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS) || state.is(Blocks.GRAVEL)
                                                            || state.is(Blocks.CLAY) || state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES)
                                                            || state.is(BlockTags.COPPER_ORES));
    }

    private static int costOf(final IColony colony, final IServerWorkOrder order)
    {
        if (order.getWorkOrderType() == WorkOrderType.REMOVE)
        {
            return Config.DEMOLITION_COST.get();
        }
        if (order instanceof WorkOrderDecoration)
        {
            return BuildCosts.forDecoration();
        }
        if (order.getWorkOrderType() == WorkOrderType.REPAIR)
        {
            return BuildCosts.forRepair();
        }
        final IBuilding building = colony.getBuildingManager().getBuilding(order.getLocation());
        return building == null ? BuildCosts.forLevel(order.getTargetLevel())
          : BuildCosts.forLevel(building.getBuildingType().getRegistryName().getPath(), order.getTargetLevel());
    }

    /**
     * Push the blueprint data (schematic name and pack) into every placed hut and decoration controller,
     * which is how MineColonies learns the new building level. Public for the GameTests, which place plans by hand.
     */
    public static void syncBlueprintData(final ServerLevel level, final BlockPos anchor, final Blueprint blueprint)
    {
        final CompoundTag[][][] tileEntityData = blueprint.getTileEntities();
        for (short x = 0; x < blueprint.getSizeX(); x++)
        {
            for (short y = 0; y < blueprint.getSizeY(); y++)
            {
                for (short z = 0; z < blueprint.getSizeZ(); z++)
                {
                    final CompoundTag compound = tileEntityData[y][z][x];
                    if (compound == null || !compound.contains(TAG_BLUEPRINTDATA))
                    {
                        continue;
                    }
                    final BlockPos tePos = anchor.subtract(blueprint.getPrimaryBlockOffset()).offset(x, y, z);
                    final BlockEntity te = level.getBlockEntity(tePos);
                    if (te instanceof IBlueprintDataProviderBE provider)
                    {
                        final CompoundTag tagData = compound.getCompound(TAG_BLUEPRINTDATA);
                        final String location = StructurePacks.getStructurePack(blueprint.getPackName())
                                                  .getSubPath(Utils.resolvePath(blueprint.getFilePath(), tagData.getString(TAG_NAME)));
                        tagData.putString(TAG_NAME, location);
                        tagData.putString(NbtTagConstants.TAG_PACK, blueprint.getPackName());
                        try
                        {
                            provider.readSchematicDataFromNBT(compound);
                        }
                        catch (final Exception e)
                        {
                            InterregneMod.LOGGER.warn("Instant build: broken blueprint data at {}", tePos, e);
                        }
                        level.getChunkSource().blockChanged(tePos);
                        te.setChanged();
                    }
                }
            }
        }
    }

    private static IItemHandler purse(final ServerPlayer player)
    {
        return new PlayerMainInvWrapper(player.getInventory());
    }
}
