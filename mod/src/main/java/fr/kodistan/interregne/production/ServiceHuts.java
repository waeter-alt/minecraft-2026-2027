package fr.kodistan.interregne.production;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.core.datalistener.model.Disease;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.deplacement.RemappageMod;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.tutorial.Doleance;
import fr.kodistan.interregne.warehouse.MagicNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The service huts work on their own, like the production huts ({@link HutProduction}), and never ask for anything:
 * <ul>
 * <li>the composter takes the warehouse's vegetal surplus, or makes a little compost from nothing, and hands it straight
 * to the farms and florists, whose next harvests it makes richer ({@link ServiceRules#withCompost});</li>
 * <li>the hospital cures the town's sick one after another, faster with its level, and at once with remedies the
 * warehouse holds in surplus;</li>
 * <li>the school and the library give every citizen an XP bonus by level, larger while the warehouse has paper (school)
 * or books (library) to spare.</li>
 * </ul>
 * Their MineColonies workers keep to their hut (mixins on their AI): no barrel filled, no patient file, no study item.
 * The figures are in {@link ServiceRules}; the state here is not saved (at most a cycle's compost or care is lost).
 */
public final class ServiceHuts
{
    public static final String COMPOSTER = "composter";
    public static final String HOSPITAL  = "hospital";
    public static final String SCHOOL    = "school";
    public static final String LIBRARY   = "library";

    /** A school or library fed this many cycles ago still gives its surplus bonus (a cycle skipped by a sick teacher). */
    private static final int FED_CYCLES = 3;

    /** Compost waiting in each farm's and florist's store. */
    private static final Map<String, Integer> COMPOST = new HashMap<>();
    /** Each composter's surplus items not yet made into compost, and its fraction of base compost. */
    private static final Map<String, Integer> LEFTOVER = new HashMap<>();
    private static final Map<String, Double> CARRIED = new HashMap<>();
    /** Each composter's last cycle, for its window: surplus taken, compost made. */
    private static final Map<String, int[]> LAST_COMPOST = new HashMap<>();
    /** Each hospital's care not yet spent. */
    private static final Map<String, Integer> CARE = new HashMap<>();
    /** Each hospital's cures of its last cycles, for its window: by care, by remedy. */
    private static final Map<String, int[]> CURED = new HashMap<>();
    /** When each school and library last used paper or books, in game ticks. */
    private static final Map<String, Long> FED = new HashMap<>();

    private ServiceHuts()
    {
    }

    public static boolean isService(final String id)
    {
        return COMPOSTER.equals(id) || HOSPITAL.equals(id) || SCHOOL.equals(id) || LIBRARY.equals(id);
    }

    /** A moved hut keeps its stock, its care and its bonus: {@code before} and {@code after} are its two positions. */
    public static void transferer(final int colony, final BlockPos before, final BlockPos after)
    {
        for (final Map<String, ?> map : List.of(COMPOST, LEFTOVER, CARRIED, LAST_COMPOST, CARE, CURED, FED))
        {
            RemappageMod.transferer(map, colony + ":" + before.asLong(), colony + ":" + after.asLong());
        }
    }

    static String key(final IBuilding building)
    {
        return building.getColony().getID() + ":" + building.getPosition().asLong();
    }

    /** A deleted colony's state is dropped. */
    public static void forget(final int colony)
    {
        final String prefix = colony + ":";
        for (final Map<String, ?> map : List.of(COMPOST, LEFTOVER, CARRIED, LAST_COMPOST, CARE, CURED, FED))
        {
            map.keySet().removeIf(key -> key.startsWith(prefix));
        }
    }

    /**
     * One production cycle of a staffed service hut.
     */
    static void cycle(final IColony colony, final ServerLevel level, final IBuilding building, final String id)
    {
        switch (id)
        {
            case COMPOSTER -> compost(colony, level, building);
            case HOSPITAL -> heal(colony, building);
            case SCHOOL -> study(level, building, Items.PAPER);
            case LIBRARY -> study(level, building, Items.BOOK);
            default -> {
            }
        }
    }

    // --- Composter ---

    /**
     * What a composter takes from the warehouse: seeds, saplings, leaves and rotten food.
     */
    public static boolean compostable(final ItemStack stack)
    {
        return !stack.isEmpty() && (stack.is(Tags.Items.SEEDS) || stack.is(ItemTags.SAPLINGS) || stack.is(ItemTags.LEAVES) || stack.is(Items.ROTTEN_FLESH)
                                      || stack.is(Items.POISONOUS_POTATO));
    }

    /**
     * The farms and florists of the town that take compost.
     */
    static List<IBuilding> compostUsers(final IColony colony)
    {
        final List<IBuilding> users = new ArrayList<>();
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            final String id = Huts.id(building);
            if ((Huts.FARMER.equals(id) || Huts.FLORIST.equals(id)) && building.getBuildingLevel() > 0)
            {
                users.add(building);
            }
        }
        return users;
    }

    public static int compostOf(final IBuilding user)
    {
        return COMPOST.getOrDefault(key(user), 0);
    }

    /**
     * A farm or florist uses one compost of its store for this harvest, if it has one.
     */
    public static boolean useCompost(final IBuilding user)
    {
        final String key = key(user);
        final int stock = COMPOST.getOrDefault(key, 0);
        if (stock <= 0)
        {
            return false;
        }
        COMPOST.put(key, stock - 1);
        return true;
    }

    private static void compost(final IColony colony, final ServerLevel level, final IBuilding composter)
    {
        final String key = key(composter);
        final List<IBuilding> users = compostUsers(colony);
        int room = 0;
        for (final IBuilding user : users)
        {
            room += Math.max(0, ServiceRules.COMPOST_STORE - compostOf(user));
        }
        final IBuilding warehouse = Huts.warehouse(colony);
        final IItemHandler racks = CrateStores.warehouseRacks(colony);
        final int warehouseRoom = racks == null ? 0 : Math.max(0, Config.CRAFT_TARGET.get() - InventoryUtils.getItemCountInItemHandler(racks, ModItems.compost));
        if (room + warehouseRoom <= 0)
        {
            LAST_COMPOST.put(key, new int[] {0, 0});
            return;
        }

        // The surplus first, never more than the compost can go somewhere
        final int leftover = LEFTOVER.getOrDefault(key, 0);
        final int allowance = Math.min(ServiceRules.compostIntake(composter.getBuildingLevel(), Config.CRAFT_SURPLUS_PER_LEVEL.get()),
          (room + warehouseRoom) * ServiceRules.ITEMS_PER_COMPOST - leftover);
        final List<ItemStack> brought = new ArrayList<>();
        final int taken = racks == null ? 0 : takeSurplus(racks, ServiceHuts::compostable, allowance, brought);
        int made;
        if (taken > 0)
        {
            final int[] result = ServiceRules.compostFrom(taken, leftover);
            made = result[0];
            LEFTOVER.put(key, result[1]);
            if (warehouse != null)
            {
                MagicNetwork.show(level, colony, warehouse.getPosition(), composter.getPosition(), warehouse.getPosition(), brought);
            }
        }
        else
        {
            final double[] result = ServiceRules.baseCompost(composter.getBuildingLevel(), CARRIED.getOrDefault(key, 0.0));
            made = (int) result[0];
            CARRIED.put(key, result[1]);
        }
        made = Math.min(made, room + warehouseRoom);
        LAST_COMPOST.put(key, new int[] {taken, made});

        // Straight to the farms and florists, the emptiest store first; the rest to the warehouse
        for (int i = 0; i < made; i++)
        {
            IBuilding emptiest = null;
            for (final IBuilding user : users)
            {
                if (compostOf(user) < ServiceRules.COMPOST_STORE && (emptiest == null || compostOf(user) < compostOf(emptiest)))
                {
                    emptiest = user;
                }
            }
            if (emptiest == null)
            {
                if (racks != null)
                {
                    ItemHandlerHelper.insertItemStacked(racks, new ItemStack(ModItems.compost, made - i), false);
                    if (warehouse != null)
                    {
                        MagicNetwork.show(level, colony, composter.getPosition(), warehouse.getPosition(), warehouse.getPosition(), List.of(new ItemStack(ModItems.compost, made - i)));
                    }
                }
                break;
            }
            COMPOST.merge(key(emptiest), 1, Integer::sum);
            if (warehouse != null)
            {
                MagicNetwork.show(level, colony, composter.getPosition(), emptiest.getPosition(), warehouse.getPosition(), List.of(new ItemStack(ModItems.compost)));
            }
        }
    }

    /**
     * Last cycle of a composter: {surplus taken, compost made}.
     */
    public static int[] lastCompost(final IBuilding composter)
    {
        return LAST_COMPOST.getOrDefault(key(composter), new int[] {0, 0});
    }

    // --- Hospital ---

    static List<ICitizenData> sick(final IColony colony)
    {
        return colony.getCitizenManager().getCitizens().stream().filter(citizen -> citizen.getCitizenDiseaseHandler().isSick()).toList();
    }

    private static void heal(final IColony colony, final IBuilding hospital)
    {
        // The tutorial's grievance keeps one sick citizen for the player to cure himself
        if (Doleance.sansContagion(colony))
        {
            return;
        }
        final String key = key(hospital);
        final List<ICitizenData> sick = new ArrayList<>(sick(colony));
        final IItemHandler racks = CrateStores.warehouseRacks(colony);
        int byRemedy = 0;
        if (racks != null)
        {
            for (final ICitizenData citizen : new ArrayList<>(sick))
            {
                if (byRemedy >= ServiceRules.remediesPerCycle(hospital.getBuildingLevel()))
                {
                    break;
                }
                if (useRemedy(racks, citizen.getCitizenDiseaseHandler().getDisease()))
                {
                    citizen.getCitizenDiseaseHandler().cure();
                    sick.remove(citizen);
                    byRemedy++;
                }
            }
        }
        final int[] cures = ServiceRules.cures(CARE.getOrDefault(key, 0) + ServiceRules.carePerCycle(hospital.getBuildingLevel()), sick.size());
        CARE.put(key, cures[1]);
        for (int i = 0; i < cures[0]; i++)
        {
            sick.get(i).getCitizenDiseaseHandler().cure();
        }
        if (byRemedy + cures[0] > 0)
        {
            colony.getCitizenManager().markDirty();
        }
        final int[] total = CURED.computeIfAbsent(key, k -> new int[2]);
        total[0] += cures[0];
        total[1] += byRemedy;
    }

    /**
     * Takes this sickness's remedies from the warehouse when all of them are there in surplus.
     */
    private static boolean useRemedy(final IItemHandler racks, @Nullable final Disease disease)
    {
        if (disease == null || disease.cureItems().isEmpty() || !remedyInSurplus(racks, disease))
        {
            return false;
        }
        for (final ItemStorage cure : disease.cureItems())
        {
            takeSurplus(racks, Disease.hasCureItem(cure), cure.getAmount(), new ArrayList<>());
        }
        return true;
    }

    static boolean remedyInSurplus(final IItemHandler racks, @Nullable final Disease disease)
    {
        if (disease == null || disease.cureItems().isEmpty())
        {
            return false;
        }
        for (final ItemStorage cure : disease.cureItems())
        {
            if (InventoryUtils.getItemCountInItemHandler(racks, Disease.hasCureItem(cure)) - cure.getAmount() < Config.CRAFT_RESERVE.get())
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Cures given by a hospital so far (since the server started): {by care, by remedy}.
     */
    public static int[] cured(final IBuilding hospital)
    {
        return CURED.getOrDefault(key(hospital), new int[2]);
    }

    // --- School and library ---

    private static void study(final ServerLevel level, final IBuilding building, final Item item)
    {
        final IItemHandler racks = CrateStores.warehouseRacks(building.getColony());
        if (racks == null)
        {
            return;
        }
        final List<ItemStack> brought = new ArrayList<>();
        if (takeSurplus(racks, stack -> stack.is(item), 1, brought) > 0)
        {
            FED.put(key(building), level.getGameTime());
            final IBuilding warehouse = Huts.warehouse(building.getColony());
            if (warehouse != null)
            {
                MagicNetwork.show(level, building.getColony(), warehouse.getPosition(), building.getPosition(), warehouse.getPosition(), brought);
            }
        }
    }

    /**
     * Whether a school or library used paper or books lately.
     */
    public static boolean fed(final IBuilding building)
    {
        final Long when = FED.get(key(building));
        return when != null && building.getColony().getWorld() != null
                 && building.getColony().getWorld().getGameTime() - when <= (long) FED_CYCLES * Config.PRODUCTION_SECONDS.get() * 20L;
    }

    /**
     * A school's or library's bonus now, in percent.
     */
    public static int xpPercent(final IBuilding building)
    {
        if (!Huts.staffed(building))
        {
            return 0;
        }
        return ServiceRules.xpPercent(building.getBuildingLevel()) + (fed(building) ? ServiceRules.xpSurplusPercent(building.getBuildingLevel()) : 0);
    }

    /**
     * The town's XP bonus, in percent: its schools' and libraries' together.
     */
    public static int xpPercent(final IColony colony)
    {
        int percent = 0;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            final String id = Huts.id(building);
            if (SCHOOL.equals(id) || LIBRARY.equals(id))
            {
                percent += xpPercent(building);
            }
        }
        return percent;
    }

    // --- Shared ---

    /**
     * Takes up to {@code max} items matching from the warehouse, never below its reserve of each kind.
     *
     * @return how many were taken; {@code brought} notes them for the circles.
     */
    static int takeSurplus(final IItemHandler racks, final Predicate<ItemStack> wanted, final int max, final List<ItemStack> brought)
    {
        final Map<Item, Integer> spare = new HashMap<>();
        for (int slot = 0; slot < racks.getSlots(); slot++)
        {
            final ItemStack stack = racks.getStackInSlot(slot);
            if (wanted.test(stack))
            {
                spare.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        spare.replaceAll((item, count) -> Math.max(0, count - Config.CRAFT_RESERVE.get()));
        int taken = 0;
        for (int slot = 0; slot < racks.getSlots() && taken < max; slot++)
        {
            final ItemStack stack = racks.getStackInSlot(slot);
            if (!wanted.test(stack))
            {
                continue;
            }
            final int allowed = Math.min(max - taken, spare.getOrDefault(stack.getItem(), 0));
            if (allowed <= 0)
            {
                continue;
            }
            final ItemStack out = racks.extractItem(slot, Math.min(allowed, stack.getCount()), false);
            if (!out.isEmpty())
            {
                taken += out.getCount();
                spare.merge(out.getItem(), -out.getCount(), Integer::sum);
                MagicNetwork.note(brought, out, out.getCount());
            }
        }
        return taken;
    }

    /**
     * Items of this kind the warehouse holds beyond its reserve.
     */
    static int spare(final IItemHandler racks, final Item item)
    {
        return Math.max(0, InventoryUtils.getItemCountInItemHandler(racks, item) - Config.CRAFT_RESERVE.get());
    }
}
