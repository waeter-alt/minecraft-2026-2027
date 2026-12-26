package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccessories;
import fr.kodistan.interregne.arena.ArenaCurios;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.cite.eglise.DonjonInstances;
import fr.kodistan.interregne.economy.Couronnes;
import fr.kodistan.interregne.pvp.SansPerte;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import static fr.kodistan.interregne.dev.gametest.SabotageA.*;

/**
 * The death rule on real deaths (a lethal blow, the vanilla drops, the respawn): every Couronne carried falls where the
 * player dies whatever the cause, or is destroyed in the void and in lava; the rest stays, and no coin is ever made.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DeathRuleTests
{
    private static final BlockPos SPOT   = new BlockPos(2, 1, 2);
    private static final long     PURSE  = 1_234;
    /** The first 3 s after joining, a player takes no hit. */
    private static final int      JOINED = 70;

    private DeathRuleTests()
    {
    }

    @GameTest(template = "empty", batch = "mort_monstre", timeoutTicks = 200)
    public static void aMonsterMakesTheGoldFall(final GameTestHelper helper)
    {
        deaths(helper, true, victim -> victim.damageSources().mobAttack(zombie(helper)));
    }

    @GameTest(template = "empty", batch = "mort_chute", timeoutTicks = 200)
    public static void aFallMakesTheGoldFall(final GameTestHelper helper)
    {
        deaths(helper, true, victim -> victim.damageSources().fall());
    }

    @GameTest(template = "empty", batch = "mort_joueur", timeoutTicks = 200)
    public static void aPlayerMakesTheGoldFall(final GameTestHelper helper)
    {
        final ServerPlayer killer = ArenaSessionTests.player(helper);
        deaths(helper, true, victim -> victim.damageSources().playerAttack(killer), () -> ArenaSessionTests.leave(killer));
    }

    @GameTest(template = "empty", batch = "mort_vide", timeoutTicks = 200)
    public static void theVoidDestroysTheGold(final GameTestHelper helper)
    {
        deaths(helper, false, victim -> victim.damageSources().fellOutOfWorld());
    }

    @GameTest(template = "empty", batch = "mort_lave", timeoutTicks = 200)
    public static void lavaDestroysTheGold(final GameTestHelper helper)
    {
        deaths(helper, false, victim -> victim.damageSources().lava());
    }

    @GameTest(template = "empty", batch = "mort_vide_joueur", timeoutTicks = 200)
    public static void aPlayerBehindTheVoidGetsNoGold(final GameTestHelper helper)
    {
        final ServerPlayer killer = ArenaSessionTests.player(helper);
        deaths(helper, false, victim -> {
            pushedBy(victim, killer);
            return victim.damageSources().fellOutOfWorld();
        }, () -> ArenaSessionTests.leave(killer));
    }

    @GameTest(template = "empty", batch = "mort_lave_joueur", timeoutTicks = 200)
    public static void aPlayerBehindTheLavaGetsNoGold(final GameTestHelper helper)
    {
        final ServerPlayer killer = ArenaSessionTests.player(helper);
        deaths(helper, false, victim -> {
            pushedBy(victim, killer);
            return victim.damageSources().lava();
        }, () -> ArenaSessionTests.leave(killer));
    }

    private static void pushedBy(final ServerPlayer victim, final ServerPlayer killer)
    {
        check(victim.hurt(victim.damageSources().playerAttack(killer), 1), "le coup du joueur n'a pas porté");
        check(victim.getKillCredit() == killer, "la mort n'est pas mise au compte du joueur");
    }

    /** A dimension of the « sans_perte » tag: an arena's, entered without a game, is one. */
    @GameTest(template = "empty", batch = "mort_sans_perte", timeoutTicks = 200)
    public static void nothingIsLostInALosslessDimension(final GameTestHelper helper)
    {
        final ServerLevel lossless = ArenaImporter.level(helper.getLevel().getServer(), ArenaSessionTests.openPlain(helper));
        check(SansPerte.est(lossless) && !SansPerte.est(helper.getLevel()), "étiquette sans_perte mal lue");
        nothingIsLostIn(helper, List.of(lossless));
    }

    /** Luca's dungeons, through the city's portals. */
    @GameTest(template = "empty", batch = "mort_donjons", timeoutTicks = 200)
    public static void nothingIsLostInTheDungeons(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        nothingIsLostIn(helper, DonjonInstances.all().stream().map(dungeon -> server.getLevel(dungeon.dimension())).toList());
    }

    /**
     * Gold, cursed item, worn accessories and experience all stay, lava and void included, with and without keepInventory.
     */
    private static void nothingIsLostIn(final GameTestHelper helper, final List<ServerLevel> levels)
    {
        final List<Function<ServerPlayer, DamageSource>> causes = List.of(p -> p.damageSources().genericKill(), p -> p.damageSources().lava(),
          p -> p.damageSources().fellOutOfWorld());
        final int cases = causes.size() * 2;
        final ServerPlayer[] players = new ServerPlayer[levels.size() * cases];
        for (int i = 0; i < players.length; i++)
        {
            players[i] = ArenaSessionTests.player(helper);
        }
        final Runnable cleanup = () -> {
            for (final ServerPlayer player : players)
            {
                ArenaSessionTests.leave(player);
            }
            clearGround(helper);
        };
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            final MinecraftServer server = helper.getLevel().getServer();
            final GameRules.BooleanValue keep = levels.getFirst().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
            final boolean keepBefore = keep.get();
            try
            {
                for (int i = 0; i < players.length; i++)
                {
                    keep.set(i % 2 == 1, server);
                    final ServerLevel level = levels.get(i / cases);
                    players[i] = dieLossless(players[i], level, causes.get(i % cases / 2), level.dimension().location() + ", cas " + i % cases);
                }
            }
            finally
            {
                keep.set(keepBefore, server);
            }
            cleanup.run();
            helper.succeed();
        }));
    }

    private static ServerPlayer dieLossless(final ServerPlayer player, final ServerLevel lossless, final Function<ServerPlayer, DamageSource> cause,
      final String when)
    {
        // In creative the arena does not send a player without a game back home
        player.setGameMode(GameType.CREATIVE);
        player.teleportTo(lossless, 0.5, 200, 0.5, 0, 0);
        player.hasChangedDimension();
        player.setGameMode(GameType.SURVIVAL);
        check(player.level() == lossless && !ArenaSessions.inGame(player), "pas dans la dimension sans perte, " + when);
        fund(player, PURSE);
        final ItemStack cursed = new ItemStack(Items.DIAMOND_SWORD);
        cursed.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.VANISHING_CURSE), 1);
        player.getInventory().add(cursed);
        player.containerMenu.setCarried(new ItemStack(Couronnes.BOURSE.get(), 3));
        check(ArenaCurios.put(player, ArenaCuriosTests.SLOT, ArenaCuriosTests.book("Livre porté")), "emplacement Curios introuvable");
        check(ArenaAccessories.put(player, "ring", ArenaSessionTests.ring(player)), "emplacement Accessories introuvable");
        player.setExperienceLevels(7);

        final Set<Entity> before = new HashSet<>();
        lossless.getAllEntities().forEach(before::add);
        player.hurt(cause.apply(player), Float.MAX_VALUE);
        check(player.isDeadOrDying(), "la mort n'a pas eu lieu, " + when);
        final ServerPlayer back = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        back.connection.player = back;
        lossless.getAllEntities().forEach(e -> check(before.contains(e) || !(e instanceof ItemEntity || e instanceof ExperienceOrb),
          "tombé au sol : " + e + ", " + when));
        expect(PURSE + 30, purse(back), "bourse après la réapparition, " + when);
        expect(1, carried(back, Items.DIAMOND_SWORD), "objet maudit gardé, " + when);
        check(ArenaCuriosTests.named(ArenaCurios.get(back, ArenaCuriosTests.SLOT), "Livre porté"), "curio perdu, " + when);
        check(ArenaAccessories.get(back, "ring").is(Items.EMERALD), "accessoire perdu, " + when);
        expect(7, back.experienceLevel, "niveaux d'XP, " + when);
        return back;
    }

    @GameTest(template = "empty", batch = "mort_arene", timeoutTicks = 200)
    public static void anArenaCostsNoGold(final GameTestHelper helper)
    {
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        fund(player, PURSE);
        final Runnable cleanup = () -> {
            ArenaSessionTests.leave(player);
            clearGround(helper);
        };
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            ArenaSessionTests.enter(helper, player);
            expect(0, purse(player), "bourse emportée dans l'arène");
            player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
            check(!player.isDeadOrDying(), "vraie mort dans l'arène");
            check(ArenaSessions.exit(player, true), "sortie refusée");
            expect(PURSE, purse(player), "bourse au retour de l'arène");
            expect(0, coinsOnGround(helper), "or au sol au retour de l'arène");
            cleanup.run();
            helper.succeed();
        }));
    }

    private static Zombie zombie(final GameTestHelper helper)
    {
        return helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 3));
    }

    private static void deaths(final GameTestHelper helper, final boolean falls, final Function<ServerPlayer, DamageSource> cause)
    {
        deaths(helper, falls, cause, () -> { });
    }

    /**
     * One player dies of this cause without keepInventory, another with it, each in one tick: the game rule and the PvP
     * switch are the whole server's.
     */
    private static void deaths(final GameTestHelper helper, final boolean falls, final Function<ServerPlayer, DamageSource> cause, final Runnable after)
    {
        for (int x = 0; x < 5; x++)
        {
            for (int z = 0; z < 5; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        final ServerPlayer[] players = {ArenaSessionTests.player(helper), ArenaSessionTests.player(helper)};
        final Runnable cleanup = () -> {
            ArenaSessionTests.leave(players[0]);
            ArenaSessionTests.leave(players[1]);
            after.run();
            helper.killAllEntitiesOfClass(Zombie.class);
            clearGround(helper);
        };
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            final MinecraftServer server = helper.getLevel().getServer();
            final GameRules.BooleanValue keep = helper.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
            final boolean keepBefore = keep.get();
            final boolean pvpBefore = server.isPvpAllowed();
            server.setPvpAllowed(true);
            try
            {
                for (int i = 0; i < players.length; i++)
                {
                    keep.set(i == 1, server);
                    players[i] = die(helper, players[i], falls, cause, i == 1 ? "avec keepInventory" : "sans keepInventory");
                }
            }
            finally
            {
                keep.set(keepBefore, server);
                server.setPvpAllowed(pvpBefore);
            }
            cleanup.run();
            helper.succeed();
        }));
    }

    private static ServerPlayer die(final GameTestHelper helper, final ServerPlayer player, final boolean falls,
      final Function<ServerPlayer, DamageSource> cause, final String when)
    {
        clearGround(helper);
        place(helper, player, SPOT);
        fund(player, PURSE - 30);
        player.containerMenu.setCarried(new ItemStack(Couronnes.BOURSE.get(), 3));
        player.getInventory().add(new ItemStack(Items.DIAMOND, 5));
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));

        player.hurt(cause.apply(player), 10_000);
        check(player.isDeadOrDying(), "la mort n'a pas eu lieu, " + when);
        expect(falls ? PURSE : 0, coinsOnGround(helper), "or au sol, " + when);
        expect(0, onGround(helper, Items.DIAMOND) + onGround(helper, Items.IRON_HELMET), "objets au sol, " + when);

        final ServerPlayer back = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        back.connection.player = back;
        expect(0, purse(back), "bourse après la réapparition, " + when);
        expect(falls ? PURSE : 0, coinsOnGround(helper), "or au sol après la réapparition, " + when);
        expect(5, carried(back, Items.DIAMOND), "diamants gardés, " + when);
        expect(1, carried(back, Items.IRON_HELMET), "casque gardé, " + when);
        return back;
    }
}
