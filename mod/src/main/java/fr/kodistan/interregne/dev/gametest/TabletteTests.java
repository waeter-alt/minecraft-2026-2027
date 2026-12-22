package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Admin;
import fr.kodistan.interregne.admin.tablette.Estrade;
import fr.kodistan.interregne.admin.tablette.PublicAssis;
import fr.kodistan.interregne.admin.tablette.Tablette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The admin tablet's guards (mod/docs/admin.md, « Tablette »): gone from a non-operator, gone at the deop, never left in a
 * container, never thrown, kept through a death; and « Public assis », whose spectators cannot stand up by themselves.
 * Own batch: « Public assis » and its release are global.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class TabletteTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();

    private TabletteTests()
    {
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name, final BlockPos rel)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static ServerPlayer op(final GameTestHelper helper, final BlockPos rel)
    {
        final ServerPlayer op = player(helper, "tab_op", rel);
        op.server.getPlayerList().getOps().add(new ServerOpListEntry(op.getGameProfile(), 4, false));
        op.server.getPlayerList().sendPlayerPermissionLevel(op);
        if (!Admin.isAdmin(op))
        {
            throw new GameTestAssertException("le joueur n'est pas devenu opérateur");
        }
        return op;
    }

    private static void quit(final ServerPlayer player)
    {
        player.server.getPlayerList().deop(player.getGameProfile());
        ArenaSessionTests.leave(player);
    }

    private static void floor(final GameTestHelper helper)
    {
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(6, 1, 6))))
        {
            helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static boolean tabletOnGround(final GameTestHelper helper, final Entity near)
    {
        return !helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(near.blockPosition()).inflate(8), e -> Tablette.is(e.getItem())).isEmpty();
    }

    @GameTest(template = "empty", batch = "tablette", timeoutTicks = 100)
    public static void aPlayerWhoIsNotAnOperatorLosesTheTablet(final GameTestHelper helper)
    {
        floor(helper);
        final ServerPlayer passant = player(helper, "tab_passant", new BlockPos(1, 2, 1));
        try
        {
            passant.getInventory().add(Tablette.create(passant));
            helper.assertTrue(Tablette.carries(passant), "la tablette n'a pas été posée dans l'inventaire");
            helper.assertTrue(Tablette.sweep(passant) == 1 && !Tablette.carries(passant), "la tablette est restée chez un non-opérateur");
            helper.assertFalse(Tablette.give(passant).startsWith("Tablette"), "/admin a donné une tablette à un non-opérateur");
            helper.assertFalse(Tablette.carries(passant), "un non-opérateur a reçu une tablette");
            helper.succeed();
        }
        finally
        {
            quit(passant);
        }
    }

    @GameTest(template = "empty", batch = "tablette", timeoutTicks = 100)
    public static void theAdminCommandGivesTheTabletAndTheDeopTakesItBack(final GameTestHelper helper)
    {
        floor(helper);
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        final ServerPlayer autre = op(helper, new BlockPos(3, 2, 1));
        try
        {
            helper.getLevel().getServer().getCommands().performPrefixedCommand(op.createCommandSourceStack(), "admin");
            helper.assertTrue(Tablette.carries(op), "/admin n'a pas donné la tablette");
            Tablette.give(op);
            int count = 0;
            for (int i = 0; i < op.getInventory().getContainerSize(); i++)
            {
                count += Tablette.is(op.getInventory().getItem(i)) ? 1 : 0;
            }
            helper.assertTrue(count == 1, "deux tablettes données au même opérateur");
            helper.assertTrue(Tablette.sweep(op) == 0, "la tablette de son propre opérateur a été retirée");

            // Someone else's tablet, even in the hands of an operator
            autre.getInventory().add(Tablette.create(op));
            helper.assertTrue(Tablette.sweep(autre) == 1, "la tablette d'un autre opérateur est restée");

            op.server.getPlayerList().deop(op.getGameProfile());
            helper.assertTrue(Tablette.sweep(op) == 1 && !Tablette.carries(op), "la tablette est restée après le déop");
            helper.succeed();
        }
        finally
        {
            quit(op);
            quit(autre);
        }
    }

    @GameTest(template = "empty", batch = "tablette", timeoutTicks = 100)
    public static void theTabletNeverStaysInAContainer(final GameTestHelper helper)
    {
        floor(helper);
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        final ServerPlayer passant = player(helper, "tab_coffre", new BlockPos(3, 2, 1));
        final BlockPos at = helper.absolutePos(new BlockPos(2, 2, 3));
        helper.getLevel().setBlock(at, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        try
        {
            if (!(helper.getLevel().getBlockEntity(at) instanceof ChestBlockEntity chest))
            {
                throw new GameTestAssertException("pas de coffre");
            }
            op.openMenu(chest);
            chest.setItem(0, Tablette.create(op));
            helper.assertTrue(Tablette.sweepMenu(op) == 1, "la tablette rangée dans le coffre n'a pas été vue");
            helper.assertTrue(chest.getItem(0).isEmpty() && Tablette.carries(op), "la tablette n'est pas revenue dans l'inventaire de l'opérateur");
            op.closeContainer();

            chest.setItem(5, Tablette.create(op));
            passant.openMenu(chest);
            helper.assertTrue(Tablette.sweepMenu(passant) == 1 && chest.getItem(5).isEmpty(), "la tablette est restée dans le coffre");
            helper.assertFalse(Tablette.carries(passant), "un non-opérateur a récupéré la tablette d'un coffre");
            passant.closeContainer();
            helper.succeed();
        }
        finally
        {
            quit(op);
            quit(passant);
        }
    }

    @GameTest(template = "empty", batch = "tablette", timeoutTicks = 100)
    public static void theTabletIsNeverThrownNorLostAtDeath(final GameTestHelper helper)
    {
        floor(helper);
        final ServerPlayer op = op(helper, new BlockPos(1, 2, 1));
        ServerPlayer back = null;
        try
        {
            Tablette.give(op);
            for (int i = 0; i < 9; i++)
            {
                if (Tablette.is(op.getInventory().getItem(i)))
                {
                    op.getInventory().selected = i;
                }
            }
            helper.assertTrue(Tablette.is(op.getMainHandItem()), "la tablette n'est pas dans la barre");
            op.drop(true);
            helper.assertTrue(Tablette.carries(op), "la tablette a été jetée");
            helper.assertFalse(tabletOnGround(helper, op), "une tablette est au sol après un lancer");

            op.hurt(op.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
            helper.assertTrue(op.isDeadOrDying(), "l'opérateur n'est pas mort");
            helper.assertFalse(tabletOnGround(helper, op), "la tablette est tombée à la mort");
            back = op.server.getPlayerList().respawn(op, false, Entity.RemovalReason.KILLED);
            helper.assertTrue(Tablette.carries(back), "la tablette n'est pas revenue après la mort");
            helper.succeed();
        }
        finally
        {
            quit(back != null ? back : op);
        }
    }

    @GameTest(template = "empty", batch = "tablette", timeoutTicks = 100)
    public static void theSeatedAudienceCannotStandUpUntilFreed(final GameTestHelper helper)
    {
        floor(helper);
        final List<ServerPlayer> audience = new ArrayList<>();
        try
        {
            final List<Estrade.Seat> seats = new ArrayList<>();
            for (final int x : new int[] {1, 3})
            {
                final BlockPos pos = helper.absolutePos(new BlockPos(x, 2, 4));
                helper.getLevel().setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
                seats.add(Estrade.seatAt(helper.getLevel(), pos));
            }
            final BlockPos top = helper.absolutePos(new BlockPos(5, 2, 4));
            helper.getLevel().setBlock(top, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP), Block.UPDATE_ALL);
            helper.assertTrue(Estrade.seatAt(helper.getLevel(), top) == null, "un escalier à l'envers compte comme un siège");
            helper.assertTrue(seats.stream().allMatch(s -> s != null && s.front() == Direction.SOUTH), "sièges mal lus : " + seats);

            for (int i = 0; i < 3; i++)
            {
                audience.add(player(helper, "tab_public", new BlockPos(1 + i, 2, 1)));
            }
            final PublicAssis.Placement placement = PublicAssis.seat(helper.getLevel(), audience, seats);
            helper.assertTrue(placement.seated() == 2 && placement.standing() == 1, "placement inattendu : " + placement);
            final ServerPlayer seated = audience.getFirst();
            helper.assertTrue(PublicAssis.isSeated(seated) && seated.blockPosition().closerThan(seats.getFirst().pos(), 1.5),
              "le premier joueur n'est pas sur le premier siège : " + seated.blockPosition());

            seated.setShiftKeyDown(true);
            seated.stopRiding();
            helper.assertTrue(PublicAssis.isSeated(seated), "le joueur s'est levé tout seul");
            seated.setShiftKeyDown(false);
            final Boat boat = new Boat(helper.getLevel(), seated.getX() + 2, seated.getY(), seated.getZ());
            helper.getLevel().addFreshEntity(boat);
            helper.assertFalse(seated.startRiding(boat), "le joueur assis est monté dans une barque");
            boat.discard();

            helper.assertTrue(PublicAssis.release(helper.getLevel().getServer()) >= 2, "le public n'a pas été libéré");
            helper.assertFalse(seated.isPassenger() || PublicAssis.active(), "un joueur est resté assis après la libération");
            helper.succeed();
        }
        finally
        {
            PublicAssis.release(helper.getLevel().getServer());
            audience.forEach(TabletteTests::quit);
        }
    }
}
