package fr.kodistan.interregne.ecurie.hutte;

import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.items.ItemBlockHut;
import com.minecolonies.api.tileentities.MinecoloniesTileEntities;
import com.minecolonies.apiimp.CommonMinecoloniesAPIImpl;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers the town's Écurie: its hut block and item and its building. No citizen works there: its level sets the places and
 * the rest of the player's horses ({@code Ecuries}).
 */
public final class EcurieHutte
{
    public static final String ID = "ecurie";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);
    public static final DeferredRegister<BuildingEntry> BUILDINGS = DeferredRegister.create(CommonMinecoloniesAPIImpl.BUILDINGS, InterregneMod.MODID);

    public static final DeferredBlock<EcurieHutBlock> BLOCK = BLOCKS.register(ID, EcurieHutBlock::new);
    public static final DeferredItem<Item> ITEM = ITEMS.register(ID, () -> new ItemBlockHut(BLOCK.get(), new Item.Properties()));

    public static final DeferredHolder<BuildingEntry, BuildingEntry> ENTRY = BUILDINGS.register(ID, () -> new BuildingEntry.Builder()
      .setBuildingBlock(BLOCK.get())
      .setBuildingProducer(BuildingEcurie::new)
      .setBuildingViewProducer(() -> BuildingEcurie.View::new)
      .setRegistryName(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, ID))
      .createBuildingEntry());

    private EcurieHutte()
    {
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BUILDINGS.register(modBus);
        modBus.addListener(EcurieHutte::addHutToBuildingEntity);
    }

    /**
     * MineColonies builds the hut block entity type from its own list of huts: ours must be declared valid, or its
     * block entity is dropped on load.
     */
    private static void addHutToBuildingEntity(final BlockEntityTypeAddBlocksEvent event)
    {
        event.modify(MinecoloniesTileEntities.BUILDING.get(), BLOCK.get());
    }
}
