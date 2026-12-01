package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.operations.PlaceStructureOperation;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.storage.StructurePacks;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Commerce;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A Relais posed by Structurize on a hillside by the water keeps the terrain around its floor: before 2026-11-30 its
 * blueprints held air under the hut's level, which the placer set as air, so every custom building dug a ring around
 * itself. Placed through {@link PlaceStructureOperation} with a creative handler, as our construction sites do
 * ({@code ConstructionSite}), without a colony.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class BlueprintGroundTests
{
    /** The pack of our own buildings (CatalogueIndex.SHARED_PACK, a client class). */
    private static final String SHARED_PACK = "Couronne Vacante";

    private BlueprintGroundTests()
    {
    }

    @GameTest(template = "empty", batch = "blueprintGround")
    public static void relaisOnAHillsideByTheWaterKeepsTheGroundAroundItsFloor(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        // From its structure pack, as a construction site gets it: the placer looks the pack up for the hut's block entity
        StructurePacks.waitUntilFinishedLoading();
        final Blueprint blueprint = StructurePacks.getBlueprint(SHARED_PACK, "commerce/relais1.blueprint", true, level.registryAccess());
        if (blueprint == null)
        {
            helper.fail("commerce/relais1.blueprint not found in the pack " + SHARED_PACK);
            return;
        }
        final BlockPos offset = blueprint.getPrimaryBlockOffset();
        final int sx = blueprint.getSizeX();
        final int sy = blueprint.getSizeY();
        final int sz = blueprint.getSizeZ();
        // corner of the blueprint box in the world; its layer y=0 is the terrain's surface, the hut stands on it
        final BlockPos corner = helper.absolutePos(new BlockPos(1, 4, 1));
        final BlockPos hut = corner.offset(offset);

        // Terrain: dirt topped with grass, a hill (two blocks up) over the east half, a strip of water along the north side
        for (int x = -1; x <= sx; x++)
        {
            for (int z = -1; z <= sz; z++)
            {
                for (int y = -3; y < sy + 2; y++)
                {
                    final boolean water = z < 4 && y == 0;
                    final Block block = y < 0 ? Blocks.DIRT
                                          : water ? Blocks.WATER
                                          : y == 0 || (x >= sx / 2 && y <= 2) ? Blocks.GRASS_BLOCK
                                          : Blocks.AIR;
                    level.setBlock(corner.offset(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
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

        final String problem;
        try
        {
            problem = placeAndCheck(level, blueprint, corner, hut, before);
        }
        finally
        {
            // The terrain and the Relais reach past the test's box: take them away so no later test finds them
            for (int x = -1; x <= sx; x++)
            {
                for (int z = -1; z <= sz; z++)
                {
                    for (int y = -3; y < sy + 2; y++)
                    {
                        level.setBlock(corner.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        if (problem != null)
        {
            helper.fail(problem);
            return;
        }
        helper.succeed();
    }

    /**
     * @return what went wrong, or null.
     */
    private static String placeAndCheck(final ServerLevel level, final Blueprint blueprint, final BlockPos corner, final BlockPos hut, final BlockState[] before)
    {
        final int sx = blueprint.getSizeX();
        final int sz = blueprint.getSizeZ();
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
        if (level.getBlockState(hut).getBlock() != Commerce.RELAIS_BLOCK.get())
        {
            return "the Relais was not placed: " + level.getBlockState(hut) + " at its hut";
        }

        int kept = 0;
        int cleared = 0;
        for (int x = 0; x < sx; x++)
        {
            for (int z = 0; z < sz; z++)
            {
                final BlockPos at = corner.offset(x, 0, z);
                // every cell of the floor layer that is not a block of the building: substitution now, air before the fix
                final BlockState planned = blueprint.getBlockState(new BlockPos(x, 0, z));
                if (planned.isAir() || planned.getBlock() == ModBlocks.blockSubstitution.get())
                {
                    final BlockState now = level.getBlockState(at);
                    if (now.getBlock() != before[x * sz + z].getBlock())
                    {
                        return "the ground around the floor was changed at " + new BlockPos(x, 0, z) + ": "
                                 + before[x * sz + z].getBlock() + " became " + now.getBlock();
                    }
                    kept++;
                }
                // Above the floor, air is meant to clear the hill out of the box
                if (x >= sx / 2 && blueprint.getBlockState(new BlockPos(x, 1, z)).isAir())
                {
                    cleared += level.getBlockState(at.above()).isAir() ? 1 : 0;
                }
            }
        }
        return kept == 0 || cleared == 0 ? "nothing checked: " + kept + " ground cells kept, " + cleared + " hill cells cleared" : null;
    }
}
