package fr.kodistan.interregne.economy.mine;

import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.items.ItemBlockHut;
import com.minecolonies.api.sounds.ModSoundEvents;
import com.minecolonies.api.tileentities.MinecoloniesTileEntities;
import com.minecolonies.apiimp.CommonMinecoloniesAPIImpl;
import com.minecolonies.core.colony.jobs.views.DefaultJobView;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers the Mine à couronnes: its hut block and item, its building, and the first job of our own, the gold miner.
 */
public final class MineCouronnes
{
    public static final String ID = "mine_couronnes";

    /**
     * The job's id; also the key of its name in job_names.json and of its voice in MineColonies' sound table. Not
     * "miner": MineColonies' own miner has it.
     */
    public static final String JOB_ID = "mineur_or";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);
    public static final DeferredRegister<BuildingEntry> BUILDINGS = DeferredRegister.create(CommonMinecoloniesAPIImpl.BUILDINGS, InterregneMod.MODID);
    public static final DeferredRegister<JobEntry> JOBS = DeferredRegister.create(CommonMinecoloniesAPIImpl.JOBS, InterregneMod.MODID);

    public static final DeferredBlock<MineHutBlock> BLOCK = BLOCKS.register(ID, MineHutBlock::new);
    public static final DeferredItem<Item> ITEM = ITEMS.register(ID, () -> new ItemBlockHut(BLOCK.get(), new Item.Properties()));

    public static final DeferredHolder<JobEntry, JobEntry> JOB = JOBS.register(JOB_ID, () -> new JobEntry.Builder()
      .setJobProducer(JobMineCouronnes::new)
      .setJobViewProducer(() -> DefaultJobView::new)
      .setRegistryName(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, JOB_ID))
      .createJobEntry());

    public static final DeferredHolder<BuildingEntry, BuildingEntry> ENTRY = BUILDINGS.register(ID, () -> new BuildingEntry.Builder()
      .setBuildingBlock(BLOCK.get())
      .setBuildingProducer(BuildingMineCouronnes::new)
      .setBuildingViewProducer(() -> BuildingMineCouronnes.View::new)
      .setRegistryName(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, ID))
      .addBuildingModuleProducer(MineModules.WORK)
      .createBuildingEntry());

    private MineCouronnes()
    {
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        JOBS.register(modBus);
        BUILDINGS.register(modBus);
        modBus.addListener(MineCouronnes::addHutToBuildingEntity);
        modBus.addListener(MineCouronnes::onCommonSetup);
    }

    /**
     * MineColonies builds the hut block entity type from its own list of huts: ours must be declared valid, or its
     * block entity is dropped on load.
     */
    private static void addHutToBuildingEntity(final BlockEntityTypeAddBlocksEvent event)
    {
        event.modify(MinecoloniesTileEntities.BUILDING.get(), BLOCK.get());
    }

    /**
     * MineColonies' citizens speak with their job's voices, looked up by the job's id with no fallback: a job it does not
     * know crashes the first time its worker speaks. Ours speaks like MineColonies' miner.
     */
    private static void onCommonSetup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> {
            try
            {
                final var miner = ModSoundEvents.CITIZEN_SOUND_EVENTS.get("miner");
                if (miner != null)
                {
                    ModSoundEvents.CITIZEN_SOUND_EVENTS.putIfAbsent(JOB_ID, miner);
                }
                else
                {
                    InterregneMod.LOGGER.error("Mine à couronnes: no voice for MineColonies' miner, the gold miner would crash when speaking");
                }
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Mine à couronnes: could not give the gold miner a voice", e);
            }
        });
    }
}
