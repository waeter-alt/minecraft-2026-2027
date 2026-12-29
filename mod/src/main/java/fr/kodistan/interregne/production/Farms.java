package fr.kodistan.interregne.production;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.blocks.MinecoloniesCropBlock;
import com.minecolonies.core.blocks.MinecoloniesFarmland;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.deplacement.RemappageMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * A farm is one crop, picked in a window right before each construction and upgrade: the farmer hut alone yields it,
 * by level, so a colony wanting several crops builds several farms. The farm's own plan carries a field that grows with
 * it; that field is decoration, planted ripe with the chosen crop, and never counts in production.
 */
public final class Farms
{
    public enum Crop
    {
        BLE("ble", "Blé", () -> Items.WHEAT_SEEDS, () -> Blocks.WHEAT, () -> Items.WHEAT),
        CAROTTE("carotte", "Carotte", () -> Items.CARROT, () -> Blocks.CARROTS, () -> Items.CARROT),
        PATATE("patate", "Pomme de terre", () -> Items.POTATO, () -> Blocks.POTATOES, () -> Items.POTATO),
        BETTERAVE("betterave", "Betterave", () -> Items.BEETROOT_SEEDS, () -> Blocks.BEETROOTS, () -> Items.BEETROOT),
        // MineColonies' own crops: the item is both what is sown and what is harvested
        TOMATE("tomate", "Tomate", () -> ModBlocks.blockTomato),
        OIGNON("oignon", "Oignon", () -> ModBlocks.blockOnion),
        AIL("ail", "Ail", () -> ModBlocks.blockGarlic),
        POIVRON("poivron", "Poivron", () -> ModBlocks.blockBellPepper),
        CHOU("chou", "Chou", () -> ModBlocks.blockCabbage),
        AUBERGINE("aubergine", "Aubergine", () -> ModBlocks.blockEggplant),
        MAIS("mais", "Maïs", () -> ModBlocks.blockCorn),
        RIZ("riz", "Riz", () -> ModBlocks.blockRice),
        BLE_DUR("ble_dur", "Blé dur", () -> ModBlocks.blockDurum),
        POIS_CHICHE("pois_chiche", "Pois chiche", () -> ModBlocks.blockChickpea),
        PETITS_POIS("petits_pois", "Petits pois", () -> ModBlocks.blockPeas),
        SOJA("soja", "Soja", () -> ModBlocks.blockSoyBean),
        COURGE("courge", "Courge butternut", () -> ModBlocks.blockButternutSquash),
        MENTHE("menthe", "Menthe", () -> ModBlocks.blockMint),
        PIMENT_NETHER("piment_nether", "Piment du Nether", () -> ModBlocks.blockNetherPepper);

        private final String          id;
        private final String          label;
        // Suppliers: MineColonies fills its block fields at registration, after this enum may be loaded
        private final Supplier<Item>  seed;
        private final Supplier<Block> plant;
        private final Supplier<Item>  produce;

        Crop(final String id, final String label, final Supplier<Item> seed, final Supplier<Block> plant, final Supplier<Item> produce)
        {
            this.id = id;
            this.label = label;
            this.seed = seed;
            this.plant = plant;
            this.produce = produce;
        }

        Crop(final String id, final String label, final Supplier<? extends Block> plant)
        {
            this(id, label, () -> plant.get().asItem(), plant::get, () -> plant.get().asItem());
        }

        public String id()
        {
            return id;
        }

        public String label()
        {
            return label;
        }

        public ItemStack seedStack()
        {
            return new ItemStack(seed.get());
        }

        public ItemStack produceStack()
        {
            return new ItemStack(produce.get());
        }

        /**
         * The plant fully grown, or null if this crop has no growing block we know.
         */
        @Nullable
        BlockState ripe()
        {
            final Block block = plant.get();
            if (block instanceof CropBlock crop)
            {
                return crop.getStateForAge(crop.getMaxAge());
            }
            if (block instanceof MinecoloniesCropBlock)
            {
                final int max = MinecoloniesCropBlock.AGE.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
                return block.defaultBlockState().setValue(MinecoloniesCropBlock.AGE, max);
            }
            return null;
        }

        /**
         * The wet farmland this crop stands on: MineColonies' crops only survive on MineColonies' own farmland.
         */
        BlockState farmland()
        {
            if (plant.get() instanceof MinecoloniesCropBlock crop)
            {
                final BlockState land = crop.getPreferredFarmland().defaultBlockState();
                return land.hasProperty(MinecoloniesFarmland.MOISTURE) ? land.setValue(MinecoloniesFarmland.MOISTURE, FarmBlock.MAX_MOISTURE) : land;
            }
            return Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE);
        }

        @Nullable
        public static Crop byId(final String id)
        {
            for (final Crop crop : values())
            {
                if (crop.id.equals(id.toLowerCase(Locale.ROOT)))
                {
                    return crop;
                }
            }
            return null;
        }

        @Nullable
        public static Crop bySeed(final ItemStack seed)
        {
            for (final Crop crop : values())
            {
                if (seed.is(crop.seed.get()))
                {
                    return crop;
                }
            }
            return null;
        }
    }

    private Farms()
    {
    }

    /**
     * One production cycle of a staffed farm: its crop, by level.
     */
    public static void produce(final IColony colony, final IBuilding farm)
    {
        final Crop crop = cropOf(colony.getWorld().getServer(), farm);
        final int base = baseAmount(farm.getBuildingLevel(), Config.PRODUCTION_PER_LEVEL.get());
        final int amount = ServiceHuts.useCompost(farm) ? ServiceRules.withCompost(base) : base;
        Huts.give(farm, new ItemStack(crop.produce.get(), amount));
        if (crop == Crop.BLE)
        {
            Huts.give(farm, new ItemStack(Items.WHEAT_SEEDS, Math.max(1, amount / 2)));
        }
    }

    /**
     * Goods of one production cycle for a farm of this level.
     */
    static int baseAmount(final int level, final int perLevel)
    {
        return level * perLevel;
    }

    /**
     * Record the crop a farm grows.
     */
    public static void setCrop(final MinecraftServer server, final IBuilding farm, final Crop crop)
    {
        Data.get(server).crops.put(key(farm), crop.id());
        Data.get(server).setDirty();
    }

    public static Crop cropOf(final MinecraftServer server, final IBuilding farm)
    {
        final Crop crop = Crop.byId(Data.get(server).crops.getOrDefault(key(farm), Crop.BLE.id()));
        return crop == null ? Crop.BLE : crop;
    }

    /** A deleted colony's farm crops are dropped. */
    public static void forget(final MinecraftServer server, final int colony)
    {
        final Data data = Data.get(server);
        final String prefix = colony + ":";
        if (data.crops.keySet().removeIf(key -> key.startsWith(prefix)))
        {
            data.setDirty();
        }
    }

    /** A moved farm keeps its crop. */
    public static void transferer(final MinecraftServer server, final int colony, final BlockPos before, final BlockPos after)
    {
        final Data data = Data.get(server);
        if (RemappageMod.transferer(data.crops, colony + ":" + before.asLong(), colony + ":" + after.asLong()))
        {
            data.setDirty();
        }
    }

    /** À réécrire au prochain enregistrement, même inchangé. */
    public static void salir(final MinecraftServer server)
    {
        Data.get(server).setDirty();
    }

    private static String key(final IBuilding farm)
    {
        return farm.getColony().getID() + ":" + farm.getPosition().asLong();
    }

    /**
     * The crop chosen for each farm, saved with the world.
     */
    private static final class Data extends SavedData
    {
        private static final String NAME = "interregne_farms";

        private final Map<String, String> crops = new HashMap<>();

        private static Data get(final MinecraftServer server)
        {
            return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Data::new, Data::load, null), NAME);
        }

        @Override
        public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
        {
            final CompoundTag crops = new CompoundTag();
            this.crops.forEach(crops::putString);
            tag.put("crops", crops);
            return tag;
        }

        private static Data load(final CompoundTag tag, final HolderLookup.Provider provider)
        {
            final Data data = new Data();
            final CompoundTag crops = tag.getCompound("crops");
            for (final String key : crops.getAllKeys())
            {
                data.crops.put(key, crops.getString(key));
            }
            return data;
        }
    }
}
