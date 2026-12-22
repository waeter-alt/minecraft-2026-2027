package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.production.ArtisanNetwork;
import fr.kodistan.interregne.production.ArtisanRecipes;
import fr.kodistan.interregne.production.RecipeLevels;
import fr.kodistan.interregne.production.Workshops;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Crafters know their trade from the start (chantier « Recettes des artisans »): a new hut makes things with nothing
 * taught, its level unlocks more recipes, and a recipe switched off is no longer made. Each test founds its own colony
 * in its own batch and removes it at the end.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArtisanRecipesTests
{
    private static final String PACK = "Medieval Spruce";
    private static final String HALL = "fundamentals/townhall1.blueprint";

    private ArtisanRecipesTests()
    {
    }

    private interface Body
    {
        void run(ServerLevel level, IColony colony, BlockPos o);
    }

    private static void scene(final GameTestHelper helper, final String name, final Body body)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos o = helper.absolutePos(new BlockPos(1, 2, 1));
        StructurePacks.waitUntilFinishedLoading();
        IColony colony = null;
        ServerPlayer player = null;
        final List<BlockPos> placed = new ArrayList<>();
        try
        {
            player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name));
            colony = colony(level, player, o, name, placed);
            fr.kodistan.interregne.tutorial.Tutorial.exempt(colony);
            body.run(level, colony, o);
            helper.succeed();
        }
        finally
        {
            if (colony != null)
            {
                IColonyManager.getInstance().deleteColonyByWorld(colony.getID(), false, level);
            }
            if (player != null)
            {
                ArenaSessionTests.leave(player);
            }
            for (final BlockPos pos : placed)
            {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    private static IColony colony(final ServerLevel level, final ServerPlayer owner, final BlockPos hall, final String name, final List<BlockPos> placed)
    {
        final BlockState state = ModBlocks.blockHutTownHall.defaultBlockState();
        level.setBlock(hall, state, Block.UPDATE_ALL);
        placed.add(hall);
        ModBlocks.blockHutTownHall.setPlacedBy(level, hall, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(hall) instanceof AbstractTileEntityColonyBuilding hut))
        {
            throw new GameTestAssertException("no town hall block entity");
        }
        hut.setStructurePack(StructurePacks.getStructurePack(PACK));
        hut.setBlueprintPath(HALL);
        final IColony colony = IColonyManager.getInstance().createColony(level, hall, owner, name, PACK);
        if (colony == null)
        {
            throw new GameTestAssertException("the colony could not be founded");
        }
        colony.getBuildingManager().addNewBuilding(hut, level);
        return colony;
    }

    /** A crafter's hut set down by hand, at this level. */
    private static IBuilding hut(final ServerLevel level, final IColony colony, final BlockPos pos, final Block block, final String blueprint, final int buildingLevel)
    {
        final BlockState state = block.defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        block.setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut))
        {
            throw new GameTestAssertException("no hut block entity at " + pos.toShortString());
        }
        hut.setStructurePack(StructurePacks.getStructurePack(PACK));
        hut.setBlueprintPath(blueprint);
        IBuilding building = colony.getBuildingManager().getBuilding(pos);
        if (building == null)
        {
            building = colony.getBuildingManager().addNewBuilding(hut, level);
        }
        if (building == null)
        {
            throw new GameTestAssertException("the hut was not registered");
        }
        building.setBuildingLevel(buildingLevel);
        return building;
    }

    private static AbstractCraftingBuildingModule module(final IBuilding building, final String id)
    {
        final AbstractCraftingBuildingModule module = ArtisanNetwork.module(building, id);
        if (module == null)
        {
            throw new GameTestAssertException(building.getBuildingType().getRegistryName() + " has no « " + id + " » module");
        }
        return module;
    }

    private static ArtisanRecipes.Entry entry(final ServerLevel level, final AbstractCraftingBuildingModule module, final String key)
    {
        for (final ArtisanRecipes.Entry entry : ArtisanRecipes.catalogue(level, module))
        {
            if (entry.key().equals(key))
            {
                return entry;
            }
        }
        throw new GameTestAssertException(key + " is not in the trade of " + module.getCustomRecipeKey());
    }

    private static int count(final IItemHandler racks, final Item item)
    {
        int count = 0;
        for (int slot = 0; slot < racks.getSlots(); slot++)
        {
            if (racks.getStackInSlot(slot).is(item))
            {
                count += racks.getStackInSlot(slot).getCount();
            }
        }
        return count;
    }

    private static ItemStackHandler racks(final ItemStack... stacks)
    {
        final ItemStackHandler racks = new ItemStackHandler(27);
        for (int i = 0; i < stacks.length; i++)
        {
            racks.setStackInSlot(i, stacks[i]);
        }
        return racks;
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }

    /**
     * A glassblower just built, taught nothing, smelts the warehouse's spare sand into glass in its first cycle.
     */
    @GameTest(template = "empty", batch = "artisans_neuve", timeoutTicks = 200)
    public static void aNewGlassblowerMakesGlassWithoutBeingTaught(final GameTestHelper helper)
    {
        scene(helper, "Verrier", (level, colony, o) -> {
            final IBuilding glassblower = hut(level, colony, o.offset(6, 0, 0), ModBlocks.blockHutGlassblower, "craftsmanship/luxury/glassblower1.blueprint", 1);
            check(Workshops.activeRecipes(glassblower).isEmpty(), "set-up: a hut set down by hand knows nothing yet");
            ArtisanRecipes.resync(glassblower);
            ArtisanRecipes.sync(level, glassblower);
            check(!Workshops.activeRecipes(glassblower).isEmpty(), "a new glassblower must know its furnace recipes, switched on, with nothing taught");
            final ItemStackHandler racks = racks(new ItemStack(Items.SAND, 64), new ItemStack(Items.COAL, 32));
            final boolean made = Workshops.craft(level, glassblower, racks, new ArrayList<>(), new ArrayList<>());
            check(made && count(racks, Items.GLASS) > 0, "the glassblower must turn spare sand into glass in its first cycle (glass: " + count(racks, Items.GLASS) + ")");
        });
    }

    /**
     * A blacksmith at level 1 holds its level 1 recipes but not the iron tools, shown locked; at level 2 it holds them,
     * switched off at first (a recipe on a crafting grid starts off). Switched on, it makes an iron pickaxe from the spare
     * iron; switched off again, it makes none.
     */
    @GameTest(template = "empty", batch = "artisans_niveaux", timeoutTicks = 200)
    public static void levelsUnlockRecipesAndACutRecipeIsNoLongerMade(final GameTestHelper helper)
    {
        scene(helper, "Forgeron", (level, colony, o) -> {
            final IBuilding smith = hut(level, colony, o.offset(6, 0, 0), ModBlocks.blockHutBlacksmith, "craftsmanship/metallurgy/blacksmith1.blueprint", 1);
            final AbstractCraftingBuildingModule crafting = module(smith, "crafting");
            final ArtisanRecipes.Entry basic = ArtisanRecipes.catalogue(level, crafting).stream()
              .filter(e -> e.level() == 1 && !e.custom()).findFirst().orElseThrow(() -> new GameTestAssertException("the blacksmith has no level 1 recipe"));
            final ArtisanRecipes.Entry iron = entry(level, crafting, "minecraft:iron_pickaxe");
            check(iron.level() == 2, "an iron pickaxe needs level 2, not " + iron.level());

            ArtisanRecipes.resync(smith);
            ArtisanRecipes.sync(level, smith);
            check(ArtisanRecipes.state(smith, crafting, basic) == RecipeLevels.State.OFF, "level 1: " + basic.key() + " is known, switched off at first");
            check(ArtisanRecipes.state(smith, crafting, iron) == RecipeLevels.State.LOCKED, "level 1: the iron pickaxe must stay locked");
            check(ArtisanRecipes.held(crafting, iron).isEmpty(), "level 1: the blacksmith must not hold the iron pickaxe");

            smith.setBuildingLevel(2);
            ArtisanRecipes.sync(level, smith);
            check(ArtisanRecipes.state(smith, crafting, iron) == RecipeLevels.State.OFF, "level 2: the iron pickaxe is unlocked, switched off at first");

            check(ArtisanRecipes.set(crafting, iron, true), "switching the iron pickaxe on");
            check(ArtisanRecipes.state(smith, crafting, iron) == RecipeLevels.State.ON, "the iron pickaxe is on");
            final ItemStackHandler on = racks(new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.STICK, 64));
            Workshops.craft(level, smith, on, new ArrayList<>(), new ArrayList<>());
            check(count(on, Items.IRON_PICKAXE) > 0, "switched on, the blacksmith makes iron pickaxes from the spare iron");

            check(ArtisanRecipes.set(crafting, iron, false), "switching the iron pickaxe off");
            check(ArtisanRecipes.state(smith, crafting, iron) == RecipeLevels.State.OFF, "the iron pickaxe is off");
            final ItemStackHandler off = racks(new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.STICK, 64));
            Workshops.craft(level, smith, off, new ArrayList<>(), new ArrayList<>());
            check(count(off, Items.IRON_PICKAXE) == 0, "switched off, the blacksmith must make no iron pickaxe");
            check(count(off, Items.IRON_INGOT) == 64, "switched off, the iron stays in the warehouse");
        });
    }

    /**
     * Every crafter of the chantier has a trade, and the state sent to the hut window lists it (the size of each trade
     * goes in the log, for the report).
     */
    @GameTest(template = "empty", batch = "artisans_metiers", timeoutTicks = 200)
    public static void everyCrafterHasATrade(final GameTestHelper helper)
    {
        scene(helper, "Metiers", (level, colony, o) -> {
            final Object[][] huts = {
              {ModBlocks.blockHutSawmill, "craftsmanship/carpentry/sawmill1.blueprint"},
              {ModBlocks.blockHutBlacksmith, "craftsmanship/metallurgy/blacksmith1.blueprint"},
              {ModBlocks.blockHutGlassblower, "craftsmanship/luxury/glassblower1.blueprint"},
              {ModBlocks.blockHutStoneSmeltery, "craftsmanship/masonry/stonesmeltery1.blueprint"}};
            int dx = 6;
            for (final Object[] hut : huts)
            {
                final IBuilding building = hut(level, colony, o.offset(dx, 0, 0), (Block) hut[0], (String) hut[1], 1);
                dx += 3;
                int total = 0;
                final StringBuilder sizes = new StringBuilder();
                for (final AbstractCraftingBuildingModule module : ArtisanRecipes.modules(building))
                {
                    final int size = ArtisanRecipes.catalogue(level, module).size();
                    total += size;
                    sizes.append(' ').append(module.getId()).append('=').append(size);
                    final var state = ArtisanNetwork.state(level, building, module, level.registryAccess());
                    check(state.getList("entries", 10).size() == size, "the hut window's state lists the whole trade of " + module.getCustomRecipeKey());
                }
                InterregneMod.LOGGER.info("Recettes des artisans : {} →{}", building.getBuildingType().getRegistryName().getPath(), sizes);
                check(total > 0, building.getBuildingType().getRegistryName() + " has no recipe at all");
            }
        });
    }
}
