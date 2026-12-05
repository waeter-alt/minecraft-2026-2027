package fr.kodistan.interregne.production;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildingextensions.IBuildingExtension;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.blocks.MinecoloniesCropBlock;
import com.minecolonies.core.blocks.MinecoloniesFarmland;
import com.minecolonies.core.colony.buildingextensions.FarmField;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * A farm is one crop, picked in a window right before it is built: the farmer hut alone yields it from the start, so a
 * colony wanting several crops builds several farms. Scarecrow fields are optional decoration that boosts the farms of
 * their crop: they can only be sown with a crop one of the colony's farms grows, are planted ripe at once, are never
 * harvested and cannot be broken or trampled.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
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
        private BlockState ripe()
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
        private BlockState farmland()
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
     * One production cycle of a staffed farm: its crop by level, plus its share of the fields sown with that crop.
     */
    public static void produce(final IColony colony, final IBuilding farm)
    {
        final MinecraftServer server = colony.getWorld().getServer();
        final Crop crop = cropOf(server, farm);
        int amount = farm.getBuildingLevel() * Config.PRODUCTION_PER_LEVEL.get();

        final int fields = fieldsOf(colony, crop).size();
        if (fields > 0)
        {
            final long farms = farmsOf(colony).stream().filter(other -> Huts.staffed(other) && cropOf(server, other) == crop).count();
            amount += (int) Math.ceil(fields * Config.FIELD_BONUS.get() / (double) Math.max(1, farms));
        }
        Huts.give(farm, new ItemStack(crop.produce.get(), amount));
        if (crop == Crop.BLE)
        {
            Huts.give(farm, new ItemStack(Items.WHEAT_SEEDS, Math.max(1, amount / 2)));
        }
    }

    /**
     * A field may only be sown with the crop of one of the colony's farms.
     *
     * @return true if the seed is allowed.
     */
    public static boolean allowSeed(final ServerPlayer player, final IColony colony, final ItemStack seed)
    {
        final Crop crop = Crop.bySeed(seed);
        final List<Crop> grown = cropsGrown(colony);
        if (crop != null && grown.contains(crop))
        {
            return true;
        }
        player.sendSystemMessage(Component.literal(grown.isEmpty()
                                                     ? "Construis d'abord une ferme : un champ renforce la ferme qui produit la même culture."
                                                     : "Ce champ ne peut porter que la culture d'une de tes fermes : "
                                                         + String.join(", ", grown.stream().map(Crop::label).toList()) + ".")
                                   .withStyle(ChatFormatting.RED));
        return false;
    }

    /**
     * Turn a freshly sown field into ripe crops on farmland, for show.
     */
    public static void plantField(final ServerLevel level, final FarmField field)
    {
        final Crop crop = Crop.bySeed(field.getSeed());
        final BlockState ripe = crop == null ? null : crop.ripe();
        if (ripe == null)
        {
            return;
        }
        final BlockPos center = field.getPosition();
        for (int x = center.getX() - field.getRadius(Direction.WEST); x <= center.getX() + field.getRadius(Direction.EAST); x++)
        {
            for (int z = center.getZ() - field.getRadius(Direction.NORTH); z <= center.getZ() + field.getRadius(Direction.SOUTH); z++)
            {
                final BlockPos ground = new BlockPos(x, center.getY() - 1, z);
                if ((x == center.getX() && z == center.getZ()) || !isSoil(level.getBlockState(ground)))
                {
                    continue;
                }
                final BlockPos above = ground.above();
                if (!level.getBlockState(above).isAir() && !isCrop(level.getBlockState(above)))
                {
                    continue;
                }
                // Clear the old plant first: the new farmland may not hold it
                level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlockAndUpdate(ground, crop.farmland());
                level.setBlockAndUpdate(above, ripe);
            }
        }
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5, 30, 2.0, 0.5, 2.0, 0.0);
    }

    /**
     * Crops and farmland of a sown field cannot be broken (except in creative).
     */
    @SubscribeEvent
    public static void onBreak(final BlockEvent.BreakEvent event)
    {
        if (event.getPlayer().isCreative())
        {
            return;
        }
        if ((isCrop(event.getState()) || isFarmland(event.getState())) && inSownField(event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTrample(final BlockEvent.FarmlandTrampleEvent event)
    {
        if (inSownField(event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
        }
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

    public static List<Crop> cropsGrown(final IColony colony)
    {
        final List<Crop> crops = new ArrayList<>();
        for (final IBuilding farm : farmsOf(colony))
        {
            final Crop crop = cropOf(colony.getWorld().getServer(), farm);
            if (farm.getBuildingLevel() > 0 && !crops.contains(crop))
            {
                crops.add(crop);
            }
        }
        return crops;
    }

    private static boolean isCrop(final BlockState state)
    {
        return state.getBlock() instanceof CropBlock || state.getBlock() instanceof MinecoloniesCropBlock;
    }

    private static boolean isFarmland(final BlockState state)
    {
        return state.is(Blocks.FARMLAND) || state.getBlock() instanceof MinecoloniesFarmland;
    }

    private static boolean isSoil(final BlockState state)
    {
        return state.is(BlockTags.DIRT) || isFarmland(state);
    }

    private static List<IBuilding> farmsOf(final IColony colony)
    {
        return colony.getBuildingManager().getBuildings().values().stream().filter(building -> Huts.FARMER.equals(Huts.id(building))).toList();
    }

    private static List<IBuildingExtension> fieldsOf(final IColony colony, final Crop crop)
    {
        return colony.getBuildingManager().getBuildingExtensions(extension -> extension instanceof FarmField field && field.getSeed().is(crop.seed.get()));
    }

    private static boolean inSownField(final LevelAccessor accessor, final BlockPos pos)
    {
        if (!(accessor instanceof Level level))
        {
            return false;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
        if (colony == null)
        {
            return false;
        }
        for (final IBuildingExtension extension : colony.getBuildingManager().getBuildingExtensions(extension -> extension instanceof FarmField))
        {
            final FarmField field = (FarmField) extension;
            final BlockPos center = field.getPosition();
            if (Crop.bySeed(field.getSeed()) != null
                  && pos.getX() >= center.getX() - field.getRadius(Direction.WEST) && pos.getX() <= center.getX() + field.getRadius(Direction.EAST)
                  && pos.getZ() >= center.getZ() - field.getRadius(Direction.NORTH) && pos.getZ() <= center.getZ() + field.getRadius(Direction.SOUTH)
                  && pos.getY() >= center.getY() - 1 && pos.getY() <= center.getY())
            {
                return true;
            }
        }
        return false;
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
