package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.kit.KitBlocks;
import fr.kodistan.interregne.cite.kit.KitCatalog;
import fr.kodistan.interregne.cite.kit.KitFacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Cité impériale kit in a running game: every block is registered, can be placed in every orientation, and its
 * hitbox follows the model.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class KitTests
{
    private KitTests()
    {
    }

    @GameTest(template = "empty")
    public static void everyKitBlockIsRegisteredAndPlaceable(final GameTestHelper helper)
    {
        final BlockPos pos = new BlockPos(1, 1, 1);
        for (final KitCatalog.Entry e : KitCatalog.load())
        {
            final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, e.id());
            if (!BuiltInRegistries.BLOCK.containsKey(id) || !BuiltInRegistries.ITEM.containsKey(id))
            {
                helper.fail("kit block not registered with its item: " + e.id());
                return;
            }
            final Block block = KitBlocks.get(e.id());
            for (final BlockState state : block.getStateDefinition().getPossibleStates())
            {
                helper.setBlock(pos, state);
                final BlockState placed = helper.getBlockState(pos);
                if (placed != state)
                {
                    helper.fail(e.id() + " could not be placed as " + state);
                    return;
                }
                final var shape = state.getShape(helper.getLevel(), helper.absolutePos(pos), CollisionContext.empty());
                if (shape.isEmpty())
                {
                    helper.fail(e.id() + " has an empty hitbox in state " + state);
                    return;
                }
            }
            if (e.light() > 0 && block.defaultBlockState().getLightEmission() != e.light())
            {
                helper.fail(e.id() + " should give light " + e.light());
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void facingHitboxTurnsWithTheBlock(final GameTestHelper helper)
    {
        // the awning is a thin roof at the back (south side) when facing north, so it must follow the facing
        final Block awning = KitBlocks.get("auvent_raye_rouge");
        final BlockPos pos = new BlockPos(1, 1, 1);
        final BlockState north = awning.defaultBlockState().setValue(KitFacingBlock.FACING, Direction.NORTH);
        final BlockState south = awning.defaultBlockState().setValue(KitFacingBlock.FACING, Direction.SOUTH);
        final var shapeNorth = north.getShape(helper.getLevel(), helper.absolutePos(pos), CollisionContext.empty());
        final var shapeSouth = south.getShape(helper.getLevel(), helper.absolutePos(pos), CollisionContext.empty());
        if (shapeNorth.equals(shapeSouth) || shapeNorth.max(Direction.Axis.Y) != shapeSouth.max(Direction.Axis.Y))
        {
            helper.fail("facing north and south should be mirror images");
            return;
        }
        if (Shapes.joinIsNotEmpty(shapeNorth, Shapes.box(0, 0.9, 0.9, 1, 1, 1), net.minecraft.world.phys.shapes.BooleanOp.AND) == false)
        {
            helper.fail("awning facing north is anchored at the south edge");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void roofStairsFaceTheRidge(final GameTestHelper helper)
    {
        final BlockPos pos = new BlockPos(1, 1, 1);
        final BlockState stair = KitBlocks.get("tuile_rouge_escalier").defaultBlockState()
          .setValue(net.minecraft.world.level.block.StairBlock.FACING, Direction.EAST);
        helper.setBlock(pos, stair);
        final var shape = helper.getBlockState(pos).getShape(helper.getLevel(), helper.absolutePos(pos), CollisionContext.empty());
        // facing east: the tall step is on the east half (x from 0.5 to 1)
        if (!Shapes.joinIsNotEmpty(shape, Shapes.box(0.6, 0.6, 0.1, 0.9, 0.9, 0.9), net.minecraft.world.phys.shapes.BooleanOp.AND))
        {
            helper.fail("the tall side of a stair facing east is on the east");
            return;
        }
        if (Shapes.joinIsNotEmpty(shape, Shapes.box(0.1, 0.6, 0.1, 0.4, 0.9, 0.9), net.minecraft.world.phys.shapes.BooleanOp.AND))
        {
            helper.fail("the west half of a stair facing east is low");
            return;
        }
        helper.succeed();
    }
}
