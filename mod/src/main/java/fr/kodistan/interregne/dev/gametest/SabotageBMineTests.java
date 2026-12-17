package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalBanks;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.economy.mine.MineCouronnes;
import fr.kodistan.interregne.economy.mine.MineTuning;
import fr.kodistan.interregne.network.MineActionPayload;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.region.DepotCollect;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lot B of the pretest sabotage: collecting the Mine à couronnes and the Dépôt's game at the worst moment, through the
 * real packet handler, in a real town (town hall, level 1 bank, level 1 mine) with real players. The packet sent twice in
 * a tick and a tick apart, two members collecting at once, a disconnection between the game and the collect, the mine
 * saved and loaded back. The invariant: what the treasury gains is what left the mine plus one bonus at most per game.
 * <p>
 * A game of Les filons lasts {@link MineTuning#GAME_MIN_MS} at least by the wall clock: the tests start it through the
 * handler, then age it by reflection rather than wait ten real seconds.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageBMineTests
{
    private static final int HITS = 30;

    private SabotageBMineTests()
    {
    }

    /** A real town with a level 1 bank and a level 1 mine, owned by a real player, its treasury emptied. */
    private record Town(IColony colony, BuildingMineCouronnes mine, ServerPlayer owner, List<ServerPlayer> players)
    {
        long treasury()
        {
            return RegionalTreasury.get(owner.server).balance(colony);
        }
    }

    private static Town town(final GameTestHelper helper, final String name)
    {
        final ServerPlayer owner = ArenaSessionTests.player(helper);
        final List<ServerPlayer> players = new ArrayList<>(List.of(owner));
        IColony colony = null;
        try
        {
            for (int x = 0; x < 16; x++)
            {
                for (int z = 0; z < 8; z++)
                {
                    helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                }
            }
            colony = AdminTests.town(helper, owner, name, new BlockPos(2, 2, 2));
            Tutorial.exempt(colony);
            hut(helper, colony, RegionalBanks.BANK.get(), new BlockPos(6, 2, 2));
            final IBuilding mine = hut(helper, colony, MineCouronnes.BLOCK.get(), new BlockPos(11, 2, 2));
            if (!(mine instanceof BuildingMineCouronnes gold))
            {
                throw new GameTestAssertException("la mine posée n'est pas une Mine à couronnes : " + mine);
            }
            EcoTests.drain(RegionalTreasury.get(helper.getLevel().getServer()), colony);
            return new Town(colony, gold, owner, players);
        }
        catch (final RuntimeException e)
        {
            drop(helper, new Town(colony, null, owner, players));
            throw e;
        }
    }

    private static IBuilding hut(final GameTestHelper helper, final IColony colony, final Block block, final BlockPos rel)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(rel);
        final BlockState state = block.defaultBlockState();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        block.setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
        IBuilding building = colony.getBuildingManager().getBuilding(pos);
        if (building == null && level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding entity)
        {
            building = colony.getBuildingManager().addNewBuilding(entity, level);
        }
        if (building == null)
        {
            throw new GameTestAssertException("hutte " + block + " non enregistrée en " + pos.toShortString());
        }
        building.setBuildingLevel(1);
        return building;
    }

    private static void drop(final GameTestHelper helper, final Town town)
    {
        for (final ServerPlayer player : town.players())
        {
            forgetGame(player.getUUID());
            if (player.server.getPlayerList().getPlayer(player.getUUID()) == player)
            {
                ArenaSessionTests.leave(player);
            }
        }
        if (town.colony() != null)
        {
            EcoTests.drain(RegionalTreasury.get(helper.getLevel().getServer()), town.colony());
            Wars.get(helper.getLevel().getServer()).removeColony(town.colony().getID());
            IColonyManager.getInstance().deleteColonyByWorld(town.colony().getID(), false, helper.getLevel());
        }
    }

    private static void send(final Town town, final ServerPlayer player, final int action)
    {
        MineCollect.onAction(new MineActionPayload(town.mine().getPosition(), action, HITS, HITS), player);
    }

    // --- the games in progress, MineCollect.STARTS --------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private static Map<UUID, Object> starts()
    {
        try
        {
            final Field field = MineCollect.class.getDeclaredField("STARTS");
            field.setAccessible(true);
            return (Map<UUID, Object>) field.get(null);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("MineCollect.STARTS not reachable", e);
        }
    }

    /** Makes the player's game started a quarter of a minute ago, as if played to the end. False when none is recorded. */
    private static boolean age(final UUID player)
    {
        final Object start = starts().get(player);
        if (start == null)
        {
            return false;
        }
        try
        {
            final Class<?> type = start.getClass();
            final Method read = type.getDeclaredMethod("mine");
            read.setAccessible(true);
            final BlockPos mine = (BlockPos) read.invoke(start);
            final Constructor<?> make = type.getDeclaredConstructor(BlockPos.class, long.class);
            make.setAccessible(true);
            starts().put(player, make.newInstance(mine, Util.getMillis() - MineTuning.GAME_MIN_MS - 5_000));
            return true;
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("MineCollect.Start not reachable", e);
        }
    }

    private static void forgetGame(final UUID player)
    {
        starts().remove(player);
    }

    private static long withBonus(final long base)
    {
        return base + base * MineTuning.bonusPercent(HITS) / 100;
    }

    /**
     * The bonus collect sent twice in the same tick, then once more a tick later: one game, one bonus. The mine's 1000 and
     * 30 % on top reach the treasury once; a plain collect afterwards still works.
     */
    @GameTest(template = "empty", batch = "sabotage_b_mine_double", timeoutTicks = 200)
    public static void encaissementDesFilonsEnvoyeDeuxFois(final GameTestHelper helper)
    {
        final Town town = town(helper, "Sab-B mine double");
        ArenaPickupTests.step(() -> drop(helper, town), () -> {
            town.mine().setStockMilli(1000 * MineTuning.MILLI);
            send(town, town.owner(), MineActionPayload.GAME_START);
            EcoTests.check(helper, age(town.owner().getUUID()), "the game is recorded");
            send(town, town.owner(), MineActionPayload.COLLECT_BONUS);
            send(town, town.owner(), MineActionPayload.COLLECT_BONUS);
            EcoTests.expect(helper, withBonus(1000), town.treasury(), "treasury after two packets in one tick");
            EcoTests.expect(helper, 0, town.mine().stock(), "the mine is empty");
            helper.runAfterDelay(1, () -> ArenaPickupTests.step(() -> drop(helper, town), () -> {
                town.mine().setStockMilli(400 * MineTuning.MILLI);
                send(town, town.owner(), MineActionPayload.COLLECT_BONUS);
                EcoTests.expect(helper, withBonus(1000), town.treasury(), "a third packet a tick later gives no second bonus");
                EcoTests.expect(helper, 400, town.mine().stock(), "the refused collect leaves the gold in the mine");
                send(town, town.owner(), MineActionPayload.COLLECT);
                EcoTests.expect(helper, withBonus(1000) + 400, town.treasury(), "a plain collect still works");
                EcoTests.expect(helper, 0, town.mine().stock(), "and empties the mine");
                drop(helper, town);
                helper.succeed();
            }));
        });
    }

    /**
     * Two members each finish a game and collect in the same tick: the first takes the mine and its bonus, the second
     * finds it empty and keeps his game for later, which then pays only on what the mine made since.
     */
    @GameTest(template = "empty", batch = "sabotage_b_mine_deux_membres", timeoutTicks = 200)
    public static void deuxMembresEncaissentEnMemeTemps(final GameTestHelper helper)
    {
        final Town town = town(helper, "Sab-B mine deux");
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer friend = ArenaSessionTests.join(helper, profile);
        town.players().add(friend);
        ArenaPickupTests.step(() -> drop(helper, town), () -> {
            town.colony().getPermissions().addPlayer(friend.getGameProfile(), town.colony().getPermissions().getRankOfficer());
            town.mine().setStockMilli(1000 * MineTuning.MILLI);
            send(town, town.owner(), MineActionPayload.GAME_START);
            send(town, friend, MineActionPayload.GAME_START);
            EcoTests.check(helper, age(town.owner().getUUID()) && age(friend.getUUID()), "both games are recorded");
            send(town, town.owner(), MineActionPayload.COLLECT_BONUS);
            send(town, friend, MineActionPayload.COLLECT_BONUS);
            EcoTests.expect(helper, withBonus(1000), town.treasury(), "one mine, one bonus, whoever collects");
            EcoTests.expect(helper, 0, town.mine().stock(), "the mine is empty");

            town.mine().setStockMilli(500 * MineTuning.MILLI);
            send(town, friend, MineActionPayload.COLLECT_BONUS);
            EcoTests.expect(helper, withBonus(1000) + withBonus(500), town.treasury(), "the second game pays on the new gold only");
            send(town, friend, MineActionPayload.COLLECT_BONUS);
            send(town, town.owner(), MineActionPayload.COLLECT_BONUS);
            EcoTests.expect(helper, withBonus(1000) + withBonus(500), town.treasury(), "each game once");
            drop(helper, town);
            helper.succeed();
        });
    }

    /**
     * The player disconnects between the game and the collect, and comes back: the game is gone with the connection, its
     * bonus refused and the gold left in the mine; a plain collect takes it, and a new game pays as usual.
     */
    @GameTest(template = "empty", batch = "sabotage_b_mine_reconnexion", timeoutTicks = 200)
    public static void deconnexionEntreLaPartieEtLEncaissement(final GameTestHelper helper)
    {
        final Town town = town(helper, "Sab-B mine reco");
        ArenaPickupTests.step(() -> drop(helper, town), () -> {
            town.mine().setStockMilli(1000 * MineTuning.MILLI);
            send(town, town.owner(), MineActionPayload.GAME_START);
            ArenaSessionTests.leave(town.owner());
            EcoTests.check(helper, !starts().containsKey(town.owner().getUUID()), "the game outlives the log-out");
            final ServerPlayer back = ArenaSessionTests.join(helper, town.owner().getGameProfile());
            town.players().add(back);
            age(back.getUUID());
            send(town, back, MineActionPayload.COLLECT_BONUS);
            final long afterGame = town.treasury();
            final long stock = town.mine().stock();
            EcoTests.check(helper, afterGame == 0 && stock == 1000,
              "the game ends with the connection, its bonus refused and the gold left in the mine: treasury " + afterGame + ", mine " + stock);
            send(town, back, MineActionPayload.COLLECT);
            EcoTests.expect(helper, 0, town.mine().stock(), "a plain collect after the reconnection empties the mine");
            final long settled = town.treasury();
            EcoTests.expect(helper, 1000, settled, "the mine's 1000, no bonus from the game before the log-out");

            town.mine().setStockMilli(200 * MineTuning.MILLI);
            send(town, back, MineActionPayload.GAME_START);
            EcoTests.check(helper, age(back.getUUID()), "a new game is recorded");
            send(town, back, MineActionPayload.COLLECT_BONUS);
            EcoTests.expect(helper, settled + withBonus(200), town.treasury(), "a new game pays as usual");
            drop(helper, town);
            helper.succeed();
        });
    }

    /**
     * The mine saved and loaded back (a restart): its gold, thousandths included, is still there; a collect afterwards
     * pays exactly the whole Couronnes and leaves the fraction.
     */
    @GameTest(template = "empty", batch = "sabotage_b_mine_rechargement", timeoutTicks = 200)
    public static void laMineSurvitAuRechargement(final GameTestHelper helper)
    {
        final Town town = town(helper, "Sab-B mine save");
        ArenaPickupTests.step(() -> drop(helper, town), () -> {
            final long milli = 1234 * MineTuning.MILLI + 567;
            town.mine().setStockMilli(milli);
            final CompoundTag tag = town.mine().serializeNBT(helper.getLevel().registryAccess());
            town.mine().setStockMilli(0);
            town.mine().deserializeNBT(helper.getLevel().registryAccess(), tag);
            EcoTests.expect(helper, milli, town.mine().stockMilli(), "the stock after the reload");
            send(town, town.owner(), MineActionPayload.COLLECT);
            EcoTests.expect(helper, 1234, town.treasury(), "the whole Couronnes reach the treasury");
            EcoTests.expect(helper, 567, town.mine().stockMilli(), "the fraction stays in the mine");
            drop(helper, town);
            helper.succeed();
        });
    }

    // --- the Dépôt's game -------------------------------------------------------------------------------------------

    private static Object depot(final String name, final Class<?>[] types, final Object... args)
    {
        try
        {
            final Method method = DepotCollect.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(null, args);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("DepotCollect." + name + " not reachable", e);
        }
    }

    private static boolean recorded(final UUID player)
    {
        return (boolean) depot("hasStart", new Class<?>[] {UUID.class}, player);
    }

    private static int judge(final UUID player, final BlockPos at, final long now)
    {
        return (int) depot("judge", new Class<?>[] {UUID.class, BlockPos.class, long.class, int.class, int.class}, player, at, now, 12, 0);
    }

    /**
     * A game of La récolte, then the player disconnects: the game is forgotten, a bonus claimed after the reconnection is
     * refused, and a new game is judged as usual.
     */
    @GameTest(template = "empty", batch = "sabotage_b_recolte_reconnexion", timeoutTicks = 100)
    public static void laRecolteOublieeALaDeconnexion(final GameTestHelper helper)
    {
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer player = ArenaSessionTests.join(helper, profile);
        final BlockPos at = helper.absolutePos(new BlockPos(3, 2, 3));
        final long t0 = Util.getMillis();
        final ServerPlayer[] back = new ServerPlayer[1];
        final Runnable cleanup = () -> {
            judge(profile.getId(), at, 0);
            for (final ServerPlayer p : new ServerPlayer[] {player, back[0]})
            {
                if (p != null && p.server.getPlayerList().getPlayer(p.getUUID()) == p)
                {
                    ArenaSessionTests.leave(p);
                }
            }
        };
        ArenaPickupTests.step(cleanup, () -> {
            depot("start", new Class<?>[] {UUID.class, BlockPos.class, long.class}, profile.getId(), at, t0);
            EcoTests.check(helper, recorded(profile.getId()), "the game is recorded");
            ArenaSessionTests.leave(player);
            EcoTests.check(helper, !recorded(profile.getId()), "a disconnection forgets the game");
            back[0] = ArenaSessionTests.join(helper, profile);
            EcoTests.expect(helper, -1, judge(profile.getId(), at, t0 + 15_000), "a bonus claimed after the reconnection");
            depot("start", new Class<?>[] {UUID.class, BlockPos.class, long.class}, profile.getId(), at, t0);
            EcoTests.check(helper, judge(profile.getId(), at, t0 + 15_000) > 0, "a new game is judged as usual");
            cleanup.run();
            helper.succeed();
        });
    }
}
