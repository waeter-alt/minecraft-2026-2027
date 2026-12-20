package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.economy.BankCounterBlock;
import fr.kodistan.interregne.economy.Couronnes;
import fr.kodistan.interregne.economy.ImperialBank;
import fr.kodistan.interregne.network.BankActionPayload;
import fr.kodistan.interregne.network.ThroneActionPayload;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.ThroneBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static fr.kodistan.interregne.dev.gametest.SabotageA.*;

/**
 * Sabotage of the Imperial Bank counter and the Trône impérial (pretest-complet, lot A): a packet from a dead player, the
 * same packet twice in one tick or one tick apart, a logout between two actions, a counter reached from another
 * dimension, the bank and the Empire read back after a restart. Each test checks that no Couronne is made or lost
 * (account + purse + ground + treasury + fees) and that a normal action still works afterwards.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageABanqueTests
{
    private static final BlockPos COUNTER = new BlockPos(2, 1, 2);
    private static final BlockPos BESIDE = new BlockPos(3, 1, 2);

    private SabotageABanqueTests()
    {
    }

    private static void bank(final GameTestHelper helper, final ServerPlayer player, final int action, final long amount)
    {
        BankCounterBlock.onAction(new BankActionPayload(helper.absolutePos(COUNTER), action, amount), from(player));
    }

    private static void throne(final GameTestHelper helper, final ServerPlayer player, final int action, final int amount)
    {
        ThroneBlock.onAction(new ThroneActionPayload(helper.absolutePos(COUNTER), action, "", amount), from(player));
    }

    private static void forget(final ImperialBank bank, final UUID player)
    {
        bank.credit(player, -bank.balance(player));
    }

    /**
     * A withdrawal that reaches the server after the player died (clicked at the instant of the death, the death screen
     * comes after): the coins went into the corpse's inventory, which the respawn throws away, while the account was
     * debited. Nothing must move for a dead player, and the respawned one withdraws normally.
     */
    @GameTest(template = "empty", batch = "sabotage_a_banque_mort", timeoutTicks = 200)
    public static void aWithdrawalFromACorpseLosesNothing(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Couronnes.GUICHET.get());
        final ServerPlayer player = ArenaSessionTests.player(helper);
        place(helper, player, BESIDE);
        final ImperialBank bank = ImperialBank.get(helper.getLevel().getServer());
        bank.credit(player.getUUID(), 10_000);
        final UUID id = player.getUUID();
        final ServerPlayer[] current = {player};
        final Runnable cleanup = () -> {
            forget(bank, id);
            ArenaSessionTests.leave(current[0]);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            check(player.isDeadOrDying(), "la mort n'a pas eu lieu");
            bank(helper, player, BankActionPayload.WITHDRAW, 1_000);

            final ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
            respawned.connection.player = respawned;
            current[0] = respawned;
            place(helper, respawned, BESIDE);
        });
        helper.runAfterDelay(3, () -> ArenaPickupTests.step(cleanup, () -> {
            final ServerPlayer respawned = current[0];
            final long fees = bank.balance(id) == 10_000 ? 0 : ImperialBank.feeFor(1_000);
            expect(10_000, bank.balance(id) + purse(respawned) + coinsOnGround(helper) + fees, "compte + bourse + sol après un retrait reçu d'un mort");
            expect(10_000, bank.balance(id), "compte débité pour un joueur mort");

            DoubleAchat.oublier(respawned);
            bank(helper, respawned, BankActionPayload.WITHDRAW, 500);
            expect(500, purse(respawned), "retrait normal après la réapparition");
            expect(10_000 - 500 - ImperialBank.feeFor(500), bank.balance(id), "compte après le retrait normal");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * A double click on "Retirer": both packets left before the window refreshed. One withdrawal (and one fee), whether
     * the second packet lands in the same tick or one tick later; a withdrawal clicked again later goes through.
     */
    @GameTest(template = "empty", batch = "sabotage_a_banque_double", timeoutTicks = 200)
    public static void aDoubleClickWithdrawsOnce(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Couronnes.GUICHET.get());
        final ServerPlayer player = ArenaSessionTests.player(helper);
        place(helper, player, BESIDE);
        final ImperialBank bank = ImperialBank.get(helper.getLevel().getServer());
        bank.credit(player.getUUID(), 10_000);
        final long fee = ImperialBank.feeFor(1_000);
        final Runnable cleanup = () -> {
            forget(bank, player.getUUID());
            ArenaSessionTests.leave(player);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            DoubleAchat.oublier(player);
            bank(helper, player, BankActionPayload.WITHDRAW, 1_000);
            bank(helper, player, BankActionPayload.WITHDRAW, 1_000);
            expect(10_000, bank.balance(player.getUUID()) + purse(player) + coinsOnGround(helper) + fee * (purse(player) / 1_000), "conservation après le double paquet");
            expect(1_000, purse(player), "bourse après un double clic dans le même tick");
        });
        helper.runAfterDelay(1, () -> ArenaPickupTests.step(cleanup, () -> {
            bank(helper, player, BankActionPayload.WITHDRAW, 1_000);
            expect(1_000, purse(player), "bourse après le second paquet arrivé un tick plus tard");
        }));
        helper.runAfterDelay(1 + DoubleAchat.TICKS + 2, () -> ArenaPickupTests.step(cleanup, () -> {
            bank(helper, player, BankActionPayload.WITHDRAW, 1_000);
            expect(2_000, purse(player), "un retrait voulu, plus tard, passe");
            expect(10_000 - 2_000 - 2 * fee, bank.balance(player.getUUID()), "compte après deux retraits voulus");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * Deposit, log out, log back in: the account is still there, a double deposit makes nothing, and the account written
     * and read back as at a restart keeps every Couronne, even a huge balance.
     */
    @GameTest(template = "empty", batch = "sabotage_a_banque_reconnexion", timeoutTicks = 200)
    public static void anAccountSurvivesALogoutAndARestart(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Couronnes.GUICHET.get());
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer first = ArenaSessionTests.join(helper, profile);
        place(helper, first, BESIDE);
        fund(first, 4_321);
        final ImperialBank bank = ImperialBank.get(helper.getLevel().getServer());
        final UUID rich = UUID.randomUUID();
        final ServerPlayer[] current = {first};
        final Runnable cleanup = () -> {
            forget(bank, profile.getId());
            forget(bank, rich);
            ArenaSessionTests.leave(current[0]);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            bank(helper, first, BankActionPayload.DEPOSIT, 0);
            bank(helper, first, BankActionPayload.DEPOSIT, 0);
            expect(4_321, bank.balance(profile.getId()), "compte après un double dépôt");
            expect(0, purse(first), "bourse après le dépôt");
            ArenaSessionTests.leave(first);

            final ServerPlayer back = ArenaSessionTests.join(helper, profile);
            current[0] = back;
            place(helper, back, BESIDE);
            expect(4_321, bank.balance(profile.getId()) + purse(back), "compte + bourse après la reconnexion");
            bank(helper, back, BankActionPayload.WITHDRAW, 1_000);
            expect(1_000, purse(back), "retrait après la reconnexion");

            bank.credit(rich, Long.MAX_VALUE / 4);
            final ImperialBank reloaded = reload(helper.getLevel(), bank);
            expect(bank.balance(profile.getId()), reloaded.balance(profile.getId()), "compte relu après un redémarrage");
            expect(Long.MAX_VALUE / 4, reloaded.balance(rich), "grosse fortune relue après un redémarrage");
            cleanup.run();
            helper.succeed();
        });
    }

    /**
     * The same counter coordinates sent from the Nether: there is no counter there, nothing moves. Back in the Overworld the
     * player withdraws normally.
     */
    @GameTest(template = "empty", batch = "sabotage_a_banque_dimension", timeoutTicks = 300)
    public static void aCounterIsNotReachedFromAnotherDimension(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Couronnes.GUICHET.get());
        final ServerPlayer player = ArenaSessionTests.player(helper);
        place(helper, player, BESIDE);
        fund(player, 700);
        final ImperialBank bank = ImperialBank.get(helper.getLevel().getServer());
        bank.credit(player.getUUID(), 5_000);
        final ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        final Runnable cleanup = () -> {
            forget(bank, player.getUUID());
            ArenaSessionTests.leave(player);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            check(nether != null, "pas de Nether");
            final BlockPos at = helper.absolutePos(BESIDE);
            player.teleportTo(nether, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            check(player.level() == nether, "le joueur n'est pas passé dans le Nether");
            bank(helper, player, BankActionPayload.WITHDRAW, 1_000);
            bank(helper, player, BankActionPayload.DEPOSIT, 0);
            expect(5_000, bank.balance(player.getUUID()), "compte touché depuis le Nether");
            expect(700, purse(player), "bourse touchée depuis le Nether");
        });
        helper.runAfterDelay(5, () -> ArenaPickupTests.step(cleanup, () -> {
            place(helper, player, BESIDE);
            DoubleAchat.oublier(player);
            bank(helper, player, BankActionPayload.DEPOSIT, 0);
            expect(5_700, bank.balance(player.getUUID()), "dépôt de retour dans l'Overworld");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * The throne: a gift to the imperial treasury sent twice (same tick, then one tick apart) is given once; an Intendant's
     * withdrawal likewise; a dead Intendant's withdrawal moves nothing; the treasury read back after a restart is whole.
     */
    @GameTest(template = "empty", batch = "sabotage_a_trone", timeoutTicks = 200)
    public static void theThroneGivesAndTakesOncePerClick(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Couronnes.TRONE.get());
        final ServerPlayer player = ArenaSessionTests.player(helper);
        place(helper, player, BESIDE);
        fund(player, 1_000);
        final Empire empire = Empire.get(helper.getLevel().getServer());
        final long treasury = empire.treasury();
        final ServerPlayer[] current = {player};
        final Runnable cleanup = () -> {
            empire.intendants().remove(player.getUUID());
            empire.markDirty();
            empire.addTreasury(treasury - empire.treasury());
            ArenaSessionTests.leave(current[0]);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            DoubleAchat.oublier(player);
            throne(helper, player, ThroneActionPayload.FUND, 100);
            throne(helper, player, ThroneActionPayload.FUND, 100);
            expect(treasury + 1_000, empire.treasury() + purse(player) + coinsOnGround(helper), "trésor + bourse après un double don");
            expect(treasury + 100, empire.treasury(), "trésor après un double clic sur Verser");
        });
        helper.runAfterDelay(1, () -> ArenaPickupTests.step(cleanup, () -> {
            throne(helper, player, ThroneActionPayload.FUND, 100);
            expect(treasury + 100, empire.treasury(), "trésor après le second paquet un tick plus tard");
        }));
        helper.runAfterDelay(1 + DoubleAchat.TICKS + 2, () -> ArenaPickupTests.step(cleanup, () -> {
            empire.intendants().add(player.getUUID());
            empire.markDirty();
            throne(helper, player, ThroneActionPayload.WITHDRAW, 50);
            throne(helper, player, ThroneActionPayload.WITHDRAW, 50);
            expect(treasury + 50, empire.treasury(), "trésor après un double prélèvement");
            expect(950, purse(player), "bourse après un double prélèvement");
            final Empire reloaded = reload(helper.getLevel(), empire);
            expect(empire.treasury(), reloaded.treasury(), "trésor impérial relu après un redémarrage");
            check(reloaded.isIntendant(player.getUUID()), "Intendant oublié au redémarrage");

            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            check(player.isDeadOrDying(), "la mort n'a pas eu lieu");
            DoubleAchat.oublier(player);
            throne(helper, player, ThroneActionPayload.WITHDRAW, 40);
            expect(treasury + 50, empire.treasury(), "trésor prélevé par un Intendant mort");
            final ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
            respawned.connection.player = respawned;
            current[0] = respawned;
            place(helper, respawned, BESIDE);
            throne(helper, respawned, ThroneActionPayload.WITHDRAW, 40);
            expect(treasury + 10, empire.treasury(), "prélèvement normal après la réapparition");
            // The 950 carried at the death are not lost: kept in the void (DeathRule), plus the 40 just taken
            expect(990, purse(respawned) + coinsOnGround(helper), "bourse après le prélèvement normal");
            cleanup.run();
            helper.succeed();
        }));
    }
}
