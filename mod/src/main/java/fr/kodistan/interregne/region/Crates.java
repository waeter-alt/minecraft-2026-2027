package fr.kodistan.interregne.region;

import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.items.ItemBlockHut;
import com.minecolonies.api.tileentities.MinecoloniesTileEntities;
import com.minecolonies.apiimp.CommonMinecoloniesAPIImpl;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.kit.KitBlocks;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;

/**
 * Registry of the regional crates, the Dépôt Régional and the Entrepôts de la Couronne (the dock block and the city's counter).
 */
public final class Crates
{
    public static final DeferredRegister.Items  ITEMS  = DeferredRegister.createItems(InterregneMod.MODID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, InterregneMod.MODID);

    /**
     * Crates stack to this many: bulky goods.
     */
    public static final int STACK_SIZE = 16;

    private static final Map<Crate, DeferredItem<CrateItem>> CRATE_ITEMS = new EnumMap<>(Crate.class);

    static
    {
        for (final Crate crate : Crate.values())
        {
            final DeferredBlock<Block> block = BLOCKS.register("caisse_" + crate.id(),
              () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F, 3.0F).sound(SoundType.WOOD).noOcclusion()));
            CRATE_ITEMS.put(crate, ITEMS.register("caisse_" + crate.id(), () -> new CrateItem(crate, block.get(), new Item.Properties().stacksTo(STACK_SIZE))));
        }
    }

    public static final String DEPOT_ID = "depot_regional";

    public static final DeferredRegister<BuildingEntry> BUILDINGS = DeferredRegister.create(CommonMinecoloniesAPIImpl.BUILDINGS, InterregneMod.MODID);

    /**
     * The Dépôt Régional, a colony building: produces the colony's crate, faster as its level rises.
     */
    public static final DeferredBlock<DepotRegionalBlock> DEPOT = BLOCKS.register(DEPOT_ID, DepotRegionalBlock::new);
    public static final DeferredItem<Item> DEPOT_ITEM = ITEMS.register(DEPOT_ID, () -> new ItemBlockHut(DEPOT.get(), new Item.Properties()));

    public static final DeferredHolder<BuildingEntry, BuildingEntry> DEPOT_ENTRY = BUILDINGS.register(DEPOT_ID, () -> new BuildingEntry.Builder()
      .setBuildingBlock(DEPOT.get())
      .setBuildingProducer(BuildingDepotRegional::new)
      .setBuildingViewProducer(() -> BuildingDepotRegional.View::new)
      .setRegistryName(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, DEPOT_ID))
      .createBuildingEntry());

    /**
     * The Entrepôts de la Couronne where caravans arrive (set on each new world, or by the Intendants); unbreakable,
     * like the bank counter.
     */
    public static final DeferredBlock<MarketBlock> MARCHE = BLOCKS.register("marche_imperial",
      () -> new MarketBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(-1.0F, 3_600_000.0F).sound(SoundType.WOOD).noLootTable(), true));
    public static final DeferredItem<BlockItem> MARCHE_ITEM = ITEMS.registerSimpleBlockItem("marche_imperial", MARCHE);

    /**
     * The counter inside the city's Entrepôts de la Couronne: same window and stock, but never a dock for the caravans.
     */
    public static final DeferredBlock<MarketBlock> COMPTOIR = BLOCKS.register("comptoir_entrepots",
      () -> new MarketBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(-1.0F, 3_600_000.0F).sound(SoundType.WOOD).noLootTable(), false));
    public static final DeferredItem<BlockItem> COMPTOIR_ITEM = ITEMS.registerSimpleBlockItem("comptoir_entrepots", COMPTOIR);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("regions", () -> CreativeModeTab.builder()
      .title(Component.literal("La Couronne Vacante : régions"))
      .icon(() -> CRATE_ITEMS.get(Crate.BOIS).get().getDefaultInstance())
      .displayItems((parameters, output) -> {
          CRATE_ITEMS.values().forEach(item -> output.accept(item.get()));
          output.accept(DEPOT_ITEM.get());
          output.accept(MARCHE_ITEM.get());
      })
      .build());

    private Crates()
    {
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        BUILDINGS.register(modBus);
        modBus.addListener(Crates::addHutToBuildingEntity);
        modBus.addListener(Crates::addToCityTab);
    }

    /**
     * The counter is built into the imperial city: it goes in its tab, with the other blocks of the city. Once a city
     * structure places it, {@code CiteItems} lists it and the tab already holds it (a second one would be refused).
     */
    private static void addToCityTab(final BuildCreativeModeTabContentsEvent event)
    {
        if (event.getTabKey() == KitBlocks.TAB.getKey() && !fr.kodistan.interregne.cite.CiteItems.all().contains(COMPTOIR_ITEM.get()))
        {
            event.accept(COMPTOIR_ITEM.get());
        }
    }

    /**
     * MineColonies builds the hut block entity type from its own list of huts: ours must be declared valid, or its
     * block entity is dropped on load.
     */
    private static void addHutToBuildingEntity(final BlockEntityTypeAddBlocksEvent event)
    {
        event.modify(MinecoloniesTileEntities.BUILDING.get(), DEPOT.get());
    }

    public static Item item(final Crate crate)
    {
        return CRATE_ITEMS.get(crate).get();
    }
}
