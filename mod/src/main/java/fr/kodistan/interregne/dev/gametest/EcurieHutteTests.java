package fr.kodistan.interregne.dev.gametest;

import com.google.common.reflect.TypeToken;
import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.operations.PlaceStructureOperation;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.constant.TypeConstants;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.colony.UniqueHuts;
import fr.kodistan.interregne.ecurie.hutte.BuildingEcurie;
import fr.kodistan.interregne.ecurie.hutte.EcurieHutte;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

/**
 * The town's Écurie as a MineColonies hut: (a) its entry makes a five-level building drawn from {@code ecurie1..5};
 * (b) each level, posed by Structurize as our construction sites do, stands on flat ground and on a hillside without
 * digging the terrain around its floor; (c) a town that already has one is refused a second, with the message in the
 * feminine. The GameTest server has no colony: (a) and (c) use a stand-in.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcurieHutteTests
{
    /** The pack of our own buildings (CatalogueIndex.SHARED_PACK, a client class). */
    private static final String SHARED_PACK = "Couronne Vacante";
    private static final int COLONIE = 9471;
    private static final String NOM = "colonie-test-ecurie";

    private EcurieHutteTests()
    {
    }

    /** Any interface, every call answered with nothing; the colony's building manager answers with these buildings. */
    @SuppressWarnings("unchecked")
    private static <T> T stub(final Class<T> type, final Map<BlockPos, IBuilding> buildings)
    {
        return (T) Proxy.newProxyInstance(EcurieHutteTests.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            final Class<?> returned = method.getReturnType();
            return switch (method.getName())
            {
                case "getID" -> COLONIE;
                case "getDimension" -> Level.OVERWORLD;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString", "getName" -> NOM;
                case "getBuildingManager" -> stub(IRegisteredStructureManager.class, buildings);
                case "getBuildings" -> buildings;
                default -> returned == boolean.class ? false
                  : returned == int.class ? 0 : returned == long.class ? 0L : returned == double.class ? 0.0 : returned == float.class ? 0f
                  : returned == List.class ? List.of()
                  : returned == Map.class ? Map.of()
                  : returned == IToken.class ? StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN)
                  : args != null && args.length > 1 && args[args.length - 1] instanceof TypeToken<?> token && token.getRawType().isInterface()
                    ? stub(token.getRawType(), buildings)
                  : returned.isInterface() && returned.getName().startsWith("com.minecolonies") ? stub(returned, buildings) : null;
            };
        });
    }

    /** (a) The entry makes the Écurie: five levels, blueprints ecurie1..ecurie5, unlocked in the fundamentals at level 1, unique. */
    @GameTest(template = "empty")
    public static void entryMakesTheEcurie(final GameTestHelper helper)
    {
        final IBuilding building = EcurieHutte.ENTRY.get().produceBuilding(new BlockPos(100, 64, 100), stub(IColony.class, Map.of()));
        helper.assertTrue(building instanceof BuildingEcurie, "the entry must make a BuildingEcurie, got " + building.getClass().getName());
        helper.assertTrue(building.getMaxBuildingLevel() == 5, "five levels, got " + building.getMaxBuildingLevel());
        helper.assertTrue("ecurie".equals(building.getSchematicName()), "blueprints ecurie1..ecurie5, got " + building.getSchematicName());
        helper.assertTrue(building.getBuildingType() == EcurieHutte.ENTRY.get(), "the building's type is the Écurie's entry");
        helper.assertTrue(EcurieHutte.BLOCK.get().getBuildingEntry() == EcurieHutte.ENTRY.get(), "the hut block makes the Écurie");
        helper.assertTrue(EcurieHutte.ENTRY.getId().getNamespace().equals(InterregneMod.MODID) && EcurieHutte.ENTRY.getId().getPath().equals("ecurie"),
          "registered as interregne:ecurie, got " + EcurieHutte.ENTRY.getId());
        helper.assertTrue(BuildingUnlocks.known("ecurie") && BuildingUnlocks.groupOf("ecurie") == BuildingUnlocks.Group.FUNDAMENTALS
                            && BuildingUnlocks.levelOf("ecurie") == 1,
          "unlocked in the fundamentals at town hall level 1, got " + BuildingUnlocks.groupOf("ecurie") + " " + BuildingUnlocks.levelOf("ecurie"));
        helper.assertTrue(UniqueHuts.isUnique("ecurie"), "one Écurie per town");
        helper.succeed();
    }

    /** (b) Each level, posed by Structurize on flat ground, keeps the ground around its floor and puts its hut block. */
    @GameTest(template = "empty", batch = "ecurieHuttePlat")
    public static void eachLevelStandsOnFlatGround(final GameTestHelper helper)
    {
        placeEveryLevel(helper, false);
    }

    /** (b) The same on a hillside: the hill is cleared inside the plan, the ground around the floor stays. */
    @GameTest(template = "empty", batch = "ecurieHuttePente")
    public static void eachLevelStandsOnAHillside(final GameTestHelper helper)
    {
        placeEveryLevel(helper, true);
    }

    private static void placeEveryLevel(final GameTestHelper helper, final boolean hill)
    {
        final ServerLevel level = helper.getLevel();
        StructurePacks.waitUntilFinishedLoading();
        // Each test in its own batch: the plan reaches past the test's box, no other test may stand beside it
        final BlockPos corner = helper.absolutePos(new BlockPos(1, 4, 1));
        for (int n = 1; n <= 5; n++)
        {
            final Blueprint blueprint = StructurePacks.getBlueprint(SHARED_PACK, "ecurie/ecurie" + n + ".blueprint", true, level.registryAccess());
            if (blueprint == null)
            {
                helper.fail("ecurie/ecurie" + n + ".blueprint not found in the pack " + SHARED_PACK);
                return;
            }
            final String problem;
            try
            {
                problem = placeAndCheck(level, blueprint, corner, hill);
            }
            finally
            {
                clear(level, blueprint, corner);
            }
            if (problem != null)
            {
                helper.fail("ecurie" + n + (hill ? " on a hillside: " : " on flat ground: ") + problem);
                return;
            }
        }
        helper.succeed();
    }

    /**
     * Lays the terrain (dirt topped with grass, a hill two blocks up over the east half if asked), poses the plan with its ground
     * layer on the surface and checks it.
     *
     * @return what went wrong, or null.
     */
    private static String placeAndCheck(final ServerLevel level, final Blueprint blueprint, final BlockPos corner, final boolean hill)
    {
        final int sx = blueprint.getSizeX();
        final int sy = blueprint.getSizeY();
        final int sz = blueprint.getSizeZ();
        final BlockPos hut = corner.offset(blueprint.getPrimaryBlockOffset());
        for (int x = -1; x <= sx; x++)
        {
            for (int z = -1; z <= sz; z++)
            {
                for (int y = -3; y < sy + 2; y++)
                {
                    final Block block = y < 0 ? Blocks.DIRT : y == 0 || (hill && x >= sx / 2 && y <= 2) ? Blocks.GRASS_BLOCK : Blocks.AIR;
                    level.setBlock(corner.offset(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
        final BlockState[] before = new BlockState[sx * sz];
        for (int x = 0; x < sx; x++)
        {
            for (int z = 0; z < sz; z++)
            {
                before[x * sz + z] = level.getBlockState(corner.offset(x, 0, z));
            }
        }

        final PlaceStructureOperation operation = new PlaceStructureOperation(
          new StructurePlacer(new CreativeStructureHandler(level, hut, blueprint, RotationMirror.NONE, true)), null);
        int calls = 0;
        while (!operation.apply(level))
        {
            if (++calls > 1_000_000)
            {
                return "the placement never finished";
            }
        }
        if (level.getBlockState(hut).getBlock() != EcurieHutte.BLOCK.get())
        {
            return "the Écurie's hut was not placed: " + level.getBlockState(hut) + " at its hut";
        }
        // A block of the plan that does not hold where it is put pops as an item
        final List<ItemEntity> popped = level.getEntitiesOfClass(ItemEntity.class, area(blueprint, corner));
        if (!popped.isEmpty())
        {
            return popped.size() + " blocks popped as items while posing, e.g. " + popped.get(0).getItem();
        }

        int kept = 0;
        int cleared = 0;
        for (int x = 0; x < sx; x++)
        {
            for (int z = 0; z < sz; z++)
            {
                final BlockPos at = corner.offset(x, 0, z);
                final BlockState planned = blueprint.getBlockState(new BlockPos(x, 0, z));
                if (planned.isAir() || planned.getBlock() == ModBlocks.blockSubstitution.get())
                {
                    final BlockState now = level.getBlockState(at);
                    if (now.getBlock() != before[x * sz + z].getBlock())
                    {
                        return "the ground around the floor was changed at " + new BlockPos(x, 0, z) + ": " + before[x * sz + z].getBlock() + " became "
                                 + now.getBlock();
                    }
                    kept++;
                }
                if (hill && x >= sx / 2 && blueprint.getBlockState(new BlockPos(x, 1, z)).isAir())
                {
                    cleared += level.getBlockState(at.above()).isAir() ? 1 : 0;
                }
            }
        }
        if (kept == 0)
        {
            return "nothing checked: no ground cell around the floor";
        }
        return hill && cleared == 0 ? "the hill was not cleared inside the plan" : null;
    }

    /**
     * The terrain and the Écurie reach past the test's box: take them away so no later placement or test finds them. From the
     * top down, without shape updates or drops: a carpet, a door or a lantern losing its support would otherwise pop as an item
     * and fall into the next test.
     */
    private static void clear(final ServerLevel level, final Blueprint blueprint, final BlockPos corner)
    {
        final int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        for (int y = blueprint.getSizeY() + 1; y >= -3; y--)
        {
            for (int x = -1; x <= blueprint.getSizeX(); x++)
            {
                for (int z = -1; z <= blueprint.getSizeZ(); z++)
                {
                    level.setBlock(corner.offset(x, y, z), Blocks.AIR.defaultBlockState(), flags);
                }
            }
        }
        level.getEntitiesOfClass(ItemEntity.class, area(blueprint, corner)).forEach(ItemEntity::discard);
    }

    private static AABB area(final Blueprint blueprint, final BlockPos corner)
    {
        return new AABB(corner.offset(-2, -4, -2).getCenter(), corner.offset(blueprint.getSizeX() + 2, blueprint.getSizeY() + 3, blueprint.getSizeZ() + 2).getCenter());
    }

    /** (c) A town that already has an Écurie, whatever its level, is refused a second; the message names it in the feminine. */
    @GameTest(template = "empty")
    public static void aSecondEcurieIsRefused(final GameTestHelper helper)
    {
        final BlockPos first = new BlockPos(120, 64, -40);
        helper.assertTrue(UniqueHuts.refusal(stub(IColony.class, Map.of()), EcurieHutte.BLOCK.get()) == null, "a town without an Écurie may place one");

        final java.util.HashMap<BlockPos, IBuilding> buildings = new java.util.HashMap<>();
        final IColony colony = stub(IColony.class, buildings);
        final IBuilding existing = EcurieHutte.ENTRY.get().produceBuilding(first, colony);
        buildings.put(first, existing);
        final String refusal = UniqueHuts.refusal(colony, EcurieHutte.BLOCK.get());
        helper.assertTrue(refusal != null, "a second Écurie must be refused");
        final String expected = "Une ville n'a qu'une écurie : celle de " + NOM + " est déjà en " + first.toShortString() + ".";
        helper.assertTrue(expected.equals(refusal), "message: expected « " + expected + " », got « " + refusal + " »");
        // Refused at level 0 (still being built) as at level 5
        existing.setBuildingLevel(5);
        helper.assertTrue(UniqueHuts.refusal(colony, EcurieHutte.BLOCK.get()) != null, "refused next to a level 5 Écurie too");
        helper.succeed();
    }
}
