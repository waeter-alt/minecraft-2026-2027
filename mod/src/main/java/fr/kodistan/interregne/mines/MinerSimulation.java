package fr.kodistan.interregne.mines;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.core.entity.ai.workers.util.MinerLevel;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.Yields;
import fr.kodistan.interregne.production.HutProduction;
import fr.kodistan.interregne.production.Huts;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The mines' life outside their workers' AI. A mine whose hut is not loaded (nobody near) keeps producing, like the
 * hybrid producers of {@code production/}: ore by the depth it works at and the ore it looks for, its stone if kept,
 * multiplied by the level like what its worker really digs. What a hut produces while unloaded waits in
 * {@link MinesData} and goes to its racks once it is loaded again. Nether expeditions come back here, and the stone a hut
 * throws away is swept from its worker's pockets.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class MinerSimulation
{
    /** Ore blocks a simulated mine digs per production cycle and building level. */
    static final double ORE_PER_LEVEL = 0.25;
    /** Stone a simulated mine digs per production cycle and building level, when it keeps it. */
    static final int STONE_PER_LEVEL = 6;

    private static long now;

    private MinerSimulation()
    {
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (fr.kodistan.interregne.admin.Pause.active())
        {
            return;
        }
        now++;
        if (now % 20 != 0)
        {
            return;
        }
        final boolean cycle = now % (Config.PRODUCTION_SECONDS.get() * 20L) == 0;
        final long gameTime = event.getServer().overworld().getGameTime();
        for (final IColony colony : Huts.colonies())
        {
            if (!(colony.getWorld() instanceof ServerLevel level))
            {
                continue;
            }
            for (final IBuilding building : new ArrayList<>(colony.getBuildingManager().getBuildings().values()))
            {
                final String id = Huts.id(building);
                if (!MineWaste.isMine(id) && !MineWaste.isQuarry(id) && !MineWaste.NETHER.equals(id))
                {
                    continue;
                }
                try
                {
                    tick(colony, level, building, id, cycle, gameTime);
                }
                catch (final RuntimeException e)
                {
                    InterregneMod.LOGGER.error("Mine {} failed", building.getPosition(), e);
                }
            }
        }
    }

    private static void tick(final IColony colony, final ServerLevel level, final IBuilding building, final String id, final boolean cycle, final long gameTime)
    {
        if (MineWaste.NETHER.equals(id))
        {
            NetherExpeditions.tick(colony, building, gameTime);
        }
        final boolean loaded = level.isLoaded(building.getPosition());
        final MinesData.HutSettings settings = MinesData.peek(building);
        if (loaded && settings != null && !settings.pending.isEmpty())
        {
            final List<ItemStack> goods = new ArrayList<>(settings.pending);
            settings.pending.clear();
            MinesData.changed();
            for (final ItemStack stack : goods)
            {
                Huts.give(building, stack);
            }
        }
        if (!cycle || !Huts.staffed(building))
        {
            return;
        }
        if (loaded)
        {
            if (!MineWaste.NETHER.equals(id) && (settings != null || MineWaste.isMine(id)))
            {
                final MinesData.HutSettings used = settings == null ? MinesData.HutSettings.DEFAULT : settings;
                for (final ICitizenData worker : building.getAllAssignedCitizen())
                {
                    MineWaste.sweep(id, used, worker.getInventory());
                }
            }
            return;
        }
        if (MineWaste.isMine(id))
        {
            simulate(building, level.random);
        }
    }

    /**
     * One production cycle of a mine nobody is near.
     */
    static void simulate(final IBuilding building, final RandomSource random)
    {
        final double slowdown = HutProduction.slowdown(building);
        if (slowdown > 1.0 && random.nextDouble() * slowdown >= 1.0)
        {
            return;
        }
        final Integer depth = workingDepth(building);
        if (depth == null)
        {
            // No gallery dug yet: the miner is still sinking the shaft, which needs the real world
            return;
        }
        final MinesData.HutSettings settings = MinesData.get(building);
        final List<ItemStack> dug = dig(building.getBuildingLevel(), depth, settings.ore, settings.keepWaste, random);
        for (final ItemStack stack : Yields.boost(building, dug, random))
        {
            deliver(building, settings, stack);
        }
        MinesData.changed();
    }

    /**
     * What a mine of this level digs in one cycle at this height, before the level's bonus.
     */
    static List<ItemStack> dig(final int level, final int depth, final OreTarget wanted, final boolean keepStone, final RandomSource random)
    {
        final List<ItemStack> out = new ArrayList<>();
        final double exact = ORE_PER_LEVEL * level;
        int ores = (int) exact;
        if (random.nextDouble() < exact - ores)
        {
            ores++;
        }
        for (int i = 0; i < ores; i++)
        {
            final OreTarget ore = pick(depth, wanted, random);
            out.add(new ItemStack(ore.drop, ore.dropMin + random.nextInt(ore.dropMax - ore.dropMin + 1)));
        }
        if (keepStone)
        {
            out.add(new ItemStack(depth < 0 ? Items.COBBLED_DEEPSLATE : Items.COBBLESTONE, STONE_PER_LEVEL * level));
        }
        return out;
    }

    /**
     * An ore drawn by how common each is at this height, the wanted one four times more.
     */
    static OreTarget pick(final int depth, final OreTarget wanted, final RandomSource random)
    {
        double total = 0;
        for (final OreTarget ore : OreTarget.values())
        {
            total += ore.weightAt(depth, wanted);
        }
        double roll = random.nextDouble() * total;
        for (final OreTarget ore : OreTarget.values())
        {
            roll -= ore.weightAt(depth, wanted);
            if (ore != OreTarget.ALL && roll < 0)
            {
                return ore;
            }
        }
        return OreTarget.COAL;
    }

    /**
     * The height of the gallery level the miner works at, null before the first one is dug.
     */
    @Nullable
    public static Integer workingDepth(final IBuilding building)
    {
        final MinerLevelManagementModule module = building.getFirstModuleOccurance(MinerLevelManagementModule.class);
        if (module == null || module.getNumberOfLevels() == 0)
        {
            return null;
        }
        final MinerLevel current = module.getCurrentLevel();
        return current == null ? module.getLevels().get(module.getNumberOfLevels() - 1).getDepth() : current.getDepth();
    }

    /**
     * Goods for the hut: straight to its racks when loaded, kept for later otherwise.
     */
    static void deliver(final IBuilding building, final MinesData.HutSettings settings, final ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return;
        }
        if (building.getColony().getWorld() instanceof ServerLevel level && level.isLoaded(building.getPosition()))
        {
            while (!stack.isEmpty())
            {
                Huts.give(building, stack.split(stack.getMaxStackSize()));
            }
            return;
        }
        while (!stack.isEmpty())
        {
            settings.addPending(stack.split(stack.getMaxStackSize()));
        }
    }
}
