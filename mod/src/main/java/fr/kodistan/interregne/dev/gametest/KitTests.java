package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteItems;
import fr.kodistan.interregne.cite.kit.KitBlocks;
import fr.kodistan.interregne.cite.kit.KitCatalog;
import fr.kodistan.interregne.cite.kit.KitFacingBlock;
import fr.kodistan.interregne.cite.kit.KitSeatBlock;
import fr.kodistan.interregne.cite.kit.Siege;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    /**
     * A right click seats the player on a kit bench, at seat height; sneaking stands it up and the seat goes; a bench
     * broken under a sitting player takes its seat with it.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void sitOnBenchThenStandUp(final GameTestHelper helper)
    {
        final BlockPos bench = new BlockPos(1, 1, 1);
        helper.setBlock(bench, KitBlocks.get("banc").defaultBlockState().setValue(KitFacingBlock.FACING, Direction.NORTH));
        if (!(KitBlocks.get("banc") instanceof KitSeatBlock))
        {
            helper.fail("the kit bench is not a seat (\"assise\" missing in kit.json)");
            return;
        }
        final Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(helper.absoluteVec(new Vec3(1.5, 1, 0.5)));
        final AABB around = new AABB(helper.absolutePos(bench)).inflate(2);
        final double seatedEyes = helper.absolutePos(bench).getY() + Siege.SEAT_HEIGHT - Player.DEFAULT_VEHICLE_ATTACHMENT.y + player.getEyeHeight();
        helper.startSequence()
          .thenExecute(() -> helper.useBlock(bench, player))
          .thenIdle(2)
          .thenExecute(() -> {
              if (!(player.getVehicle() instanceof Siege))
              {
                  throw new GameTestAssertException("a right click on the bench should seat the player");
              }
              if (Math.abs(player.getEyeY() - seatedEyes) > 0.1)
              {
                  throw new GameTestAssertException("seated eyes at " + player.getEyeY() + ", expected " + seatedEyes);
              }
              final Player other = helper.makeMockPlayer(GameType.SURVIVAL);
              helper.useBlock(bench, other);
              if (other.isPassenger())
              {
                  throw new GameTestAssertException("a bench already taken seats nobody else");
              }
              player.setShiftKeyDown(true);
          })
          .thenWaitUntil(() -> {
              if (player.isPassenger() || !helper.getLevel().getEntitiesOfClass(Siege.class, around).isEmpty())
              {
                  throw new GameTestAssertException("sneaking should stand the player up and remove the seat");
              }
          })
          .thenExecute(() -> {
              player.setShiftKeyDown(false);
              helper.useBlock(bench, player);
              if (!(player.getVehicle() instanceof Siege))
              {
                  throw new GameTestAssertException("the bench seats again once free");
              }
              helper.setBlock(bench, Blocks.AIR.defaultBlockState());
          })
          .thenWaitUntil(() -> {
              if (player.isPassenger() || !helper.getLevel().getEntitiesOfClass(Siege.class, around).isEmpty())
              {
                  throw new GameTestAssertException("a broken bench should take its seat and stand the player up");
              }
          })
          .thenSucceed();
    }

    /**
     * One creative tab for the whole city: every city item is in « Cité impériale » and in no other tab of the mod or of
     * the game; the old church tab is gone. The mod's tabs are read from the registry, not listed by hand.
     */
    @GameTest(template = "empty")
    public static void citeTabHoldsEveryCiteItem(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final CreativeModeTab.ItemDisplayParameters parameters = new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess());
        final Map<ResourceLocation, Set<Item>> tabs = new LinkedHashMap<>();
        for (final Map.Entry<ResourceKey<CreativeModeTab>, CreativeModeTab> e : BuiltInRegistries.CREATIVE_MODE_TAB.entrySet())
        {
            final ResourceLocation id = e.getKey().location();
            final CreativeModeTab tab = e.getValue();
            if (tab.getType() != CreativeModeTab.Type.CATEGORY || !(id.getNamespace().equals(InterregneMod.MODID) || id.getNamespace().equals("minecraft")))
            {
                continue;
            }
            tab.buildContents(parameters);
            final Set<Item> items = new HashSet<>();
            tab.getDisplayItems().forEach(stack -> items.add(stack.getItem()));
            tabs.put(id, items);
        }
        final ResourceLocation cite = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_kit");
        if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_eglise")))
        {
            helper.fail("the church tab cite_eglise should be merged into cite_kit");
            return;
        }
        if (!tabs.containsKey(cite))
        {
            helper.fail("no « Cité impériale » tab (interregne:cite_kit)");
            return;
        }
        final List<String> problems = new ArrayList<>();
        for (final Item item : CiteItems.all())
        {
            final ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(item);
            if (!tabs.get(cite).contains(item))
            {
                problems.add(itemId + " missing from cite_kit");
            }
            tabs.forEach((tab, items) -> {
                if (!tab.equals(cite) && items.contains(item))
                {
                    problems.add(itemId + " also in " + tab);
                }
            });
        }
        if (!problems.isEmpty())
        {
            helper.fail(String.join("; ", problems));
            return;
        }
        helper.succeed();
    }
}
