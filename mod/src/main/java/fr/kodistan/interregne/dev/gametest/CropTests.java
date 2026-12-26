package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.core.blocks.MinecoloniesCropBlock;
import com.minecolonies.core.items.ItemCrop;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** No MineColonies vegetable asks for a biome: a survival player plants it, and it holds when a neighbour changes. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CropTests
{
    private CropTests()
    {
    }

    @GameTest(template = "empty")
    public static void vegetablesArePlantedByHandInAnyBiome(final GameTestHelper helper)
    {
        // Nothing is planted under light 8, and a fresh test's light takes a few ticks to come
        helper.setBlock(new BlockPos(1, 2, 1).west(), Blocks.GLOWSTONE);
        helper.succeedWhen(() -> plantAll(helper));
    }

    private static void plantAll(final GameTestHelper helper)
    {
        final BlockPos soil = new BlockPos(1, 1, 1);
        final BlockPos plant = soil.above();
        final var biome = helper.getLevel().getBiome(helper.absolutePos(plant));
        final Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        final List<String> refused = new ArrayList<>();
        int foreign = 0;
        for (final Item item : BuiltInRegistries.ITEM)
        {
            if (!(item instanceof ItemCrop crop) || crop.canBePlantedIn(biome) || !(crop.getBlock() instanceof MinecoloniesCropBlock block))
            {
                continue;
            }
            foreign++;
            helper.setBlock(soil.below(), Blocks.STONE);
            helper.setBlock(soil, block.getPreferredFarmland());
            helper.setBlock(plant, Blocks.AIR);
            final ItemStack stack = new ItemStack(item);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            final BlockPos at = helper.absolutePos(soil);
            stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
              new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false)));
            helper.setBlock(plant.east(), Blocks.STONE);
            if (!helper.getBlockState(plant).is(block))
            {
                refused.add(BuiltInRegistries.ITEM.getKey(item).getPath());
            }
            helper.setBlock(plant.east(), Blocks.AIR);
            helper.setBlock(plant, Blocks.AIR);
        }
        if (foreign == 0 || !refused.isEmpty())
        {
            throw new GameTestAssertException(foreign + " vegetables foreign to this biome, refused or lost: " + refused
              + " (light " + helper.getLevel().getRawBrightness(helper.absolutePos(plant), 0) + ", sky " + helper.getLevel().canSeeSky(helper.absolutePos(plant))
              + ", above " + couvert(helper, plant) + ")");
        }
    }

    /** What stands over the plant: another test's leftovers there put it in the dark, where nothing is planted. */
    private static String couvert(final GameTestHelper helper, final BlockPos plant)
    {
        final BlockPos.MutableBlockPos at = helper.absolutePos(plant).mutable();
        for (int i = 1; i < 300; i++)
        {
            final var state = helper.getLevel().getBlockState(at.move(Direction.UP));
            if (!state.isAir())
            {
                return state + " +" + i;
            }
        }
        return "nothing";
    }
}
