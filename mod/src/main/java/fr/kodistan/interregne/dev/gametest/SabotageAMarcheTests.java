package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.region.Regions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static fr.kodistan.interregne.dev.gametest.SabotageA.*;

/**
 * Sabotage of the counter of the Entrepôts de la Couronne (the imperial crate market, pretest-complet, lot A): the same
 * purchase twice in a tick or a tick apart, a sale bought straight back, a purchase into a full inventory, two players
 * on the last crates of the stock, the stock read back after a restart. Crates (carried + on the ground + in stock) and
 * Couronnes (carried + on the ground + what the prices say) are counted before and after.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageAMarcheTests
{
    private static final BlockPos COUNTER = new BlockPos(2, 1, 2);
    private static final Crate CRATE = Crate.values()[0];

    private SabotageAMarcheTests()
    {
    }

    private static void market(final GameTestHelper helper, final ServerPlayer player, final int action, final int amount)
    {
        Regions.onAction(new RegionActionPayload(helper.absolutePos(COUNTER), action, CRATE.ordinal(), amount), from(player));
    }

    private static ServerPlayer customer(final GameTestHelper helper, final BlockPos at, final long money)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        place(helper, player, at);
        player.getInventory().clearContent();
        fund(player, money);
        return player;
    }

    /** Crates of the tested kind out of the stock: carried by these players or on the ground. */
    private static int out(final GameTestHelper helper, final ServerPlayer... players)
    {
        int count = onGround(helper, CRATE.item());
        for (final ServerPlayer player : players)
        {
            count += carried(player, CRATE.item());
        }
        return count;
    }

    /**
     * A double click on "Acheter": one crate bought, whether the second packet lands in the same tick or one tick later,
     * paid exactly its price; a purchase clicked again later goes through at the next price.
     */
    @GameTest(template = "empty", batch = "sabotage_a_marche_double", timeoutTicks = 200)
    public static void aDoubleClickBuysOneCrate(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Crates.COMPTOIR.get());
        final ImperialMarket market = ImperialMarket.get(helper.getLevel().getServer());
        final int stockBefore = market.stock(CRATE);
        market.setStock(CRATE, 32);
        final ServerPlayer player = customer(helper, COUNTER.east(), 10_000);
        final long first = ImperialMarket.buyPriceAt(32);
        final long second = ImperialMarket.buyPriceAt(31);
        final Runnable cleanup = () -> {
            market.setStock(CRATE, stockBefore);
            ArenaSessionTests.leave(player);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            DoubleAchat.oublier(player);
            market(helper, player, RegionActionPayload.MARKET_BUY, 1);
            market(helper, player, RegionActionPayload.MARKET_BUY, 1);
            expect(32, market.stock(CRATE) + out(helper, player), "caisses en stock + dehors après un double clic");
            expect(1, out(helper, player), "caisses achetées par un double clic dans le même tick");
            expect(10_000 - first, purse(player) + coinsOnGround(helper), "bourse après un double clic");
        });
        helper.runAfterDelay(1, () -> ArenaPickupTests.step(cleanup, () -> {
            market(helper, player, RegionActionPayload.MARKET_BUY, 1);
            expect(1, out(helper, player), "caisses achetées par le second paquet un tick plus tard");
        }));
        helper.runAfterDelay(1 + DoubleAchat.TICKS + 2, () -> ArenaPickupTests.step(cleanup, () -> {
            market(helper, player, RegionActionPayload.MARKET_BUY, 1);
            expect(2, out(helper, player), "un achat voulu, plus tard, passe");
            expect(10_000 - first - second, purse(player) + coinsOnGround(helper), "bourse après deux achats voulus");
            expect(30, market.stock(CRATE), "stock après deux achats");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * Selling crates then buying the same back never leaves the player richer (no money pump between the two prices),
     * the stock and the crates come back to where they were, and the stock read back after a restart is the same.
     */
    @GameTest(template = "empty", batch = "sabotage_a_marche_aller_retour", timeoutTicks = 200)
    public static void sellingThenBuyingBackPrintsNoMoney(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Crates.COMPTOIR.get());
        final ImperialMarket market = ImperialMarket.get(helper.getLevel().getServer());
        final int stockBefore = market.stock(CRATE);
        final ServerPlayer player = customer(helper, COUNTER.east(), 0);
        final Runnable cleanup = () -> {
            market.setStock(CRATE, stockBefore);
            ArenaSessionTests.leave(player);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            // Every stock level that matters: scarce, at its base, plentiful
            for (final int start : new int[] {0, 5, 31, 32, 60, 500})
            {
                market.setStock(CRATE, start);
                player.getInventory().clearContent();
                fund(player, 100_000);
                player.getInventory().add(CRATE.stack(10));
                DoubleAchat.oublier(player);
                market(helper, player, RegionActionPayload.MARKET_SELL, 10);
                check(purse(player) > 100_000 && carried(player, CRATE.item()) == 0, "vente refusée au stock " + start);
                DoubleAchat.oublier(player);
                market(helper, player, RegionActionPayload.MARKET_BUY, 10);
                expect(10, carried(player, CRATE.item()), "caisses rachetées au stock " + start);
                expect(start, market.stock(CRATE), "stock revenu au stock " + start);
                check(purse(player) + coinsOnGround(helper) <= 100_000, "aller-retour au stock " + start + " : " + purse(player) + " couronnes pour 100 000 au départ");
            }
            market.setStock(CRATE, 17);
            final ImperialMarket reloaded = reload(helper.getLevel(), market);
            for (final Crate crate : Crate.values())
            {
                expect(market.stock(crate), reloaded.stock(crate), "stock de " + crate.id() + " relu après un redémarrage");
            }
            cleanup.run();
            helper.succeed();
        });
    }

    /**
     * A purchase with every slot full: the crates and the change land at the player's feet, none is lost or made.
     */
    @GameTest(template = "empty", batch = "sabotage_a_marche_plein", timeoutTicks = 200)
    public static void aPurchaseIntoAFullInventoryDropsTheRest(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Crates.COMPTOIR.get());
        final ImperialMarket market = ImperialMarket.get(helper.getLevel().getServer());
        final int stockBefore = market.stock(CRATE);
        market.setStock(CRATE, 32);
        final ServerPlayer player = customer(helper, COUNTER.east(), 0);
        final Runnable cleanup = () -> {
            market.setStock(CRATE, stockBefore);
            ArenaSessionTests.leave(player);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            for (int slot = 1; slot < player.getInventory().items.size(); slot++)
            {
                player.getInventory().items.set(slot, new ItemStack(Items.DIRT, 64));
            }
            fund(player, 5_000);
            DoubleAchat.oublier(player);
            market(helper, player, RegionActionPayload.MARKET_BUY, 5);
        });
        helper.runAfterDelay(2, () -> ArenaPickupTests.step(cleanup, () -> {
            expect(5, out(helper, player), "caisses portées + au sol avec un inventaire plein");
            expect(27, market.stock(CRATE), "stock après l'achat");
            expect(5_000 - ImperialMarket.buyPriceAt(32) - ImperialMarket.buyPriceAt(31) - ImperialMarket.buyPriceAt(30) - ImperialMarket.buyPriceAt(29)
                     - ImperialMarket.buyPriceAt(28), purse(player) + coinsOnGround(helper), "couronnes portées + au sol après l'achat");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * Two players ask for the last three crates in the same tick: three crates leave the stock, paid by whoever got them,
     * and the other one pays nothing.
     */
    @GameTest(template = "empty", batch = "sabotage_a_marche_deux_joueurs", timeoutTicks = 200)
    public static void twoBuyersShareTheLastCrates(final GameTestHelper helper)
    {
        helper.setBlock(COUNTER, Crates.COMPTOIR.get());
        final ImperialMarket market = ImperialMarket.get(helper.getLevel().getServer());
        final int stockBefore = market.stock(CRATE);
        market.setStock(CRATE, 3);
        final long price = market.buyTotal(CRATE, 3);
        final ServerPlayer a = customer(helper, COUNTER.east(), 5_000);
        final ServerPlayer b = customer(helper, COUNTER.south(), 5_000);
        final Runnable cleanup = () -> {
            market.setStock(CRATE, stockBefore);
            ArenaSessionTests.leave(a);
            ArenaSessionTests.leave(b);
            clearGround(helper);
        };
        ArenaPickupTests.step(cleanup, () -> {
            market(helper, a, RegionActionPayload.MARKET_BUY, 3);
            market(helper, b, RegionActionPayload.MARKET_BUY, 3);
            expect(0, market.stock(CRATE), "stock après les deux achats");
            expect(3, out(helper, a, b), "caisses sorties pour deux acheteurs");
            expect(3, carried(a, CRATE.item()), "caisses du premier acheteur");
            expect(10_000 - price, purse(a) + purse(b) + coinsOnGround(helper), "couronnes des deux acheteurs");
            expect(5_000, purse(b), "le second acheteur a payé sans rien recevoir");
            cleanup.run();
            helper.succeed();
        });
    }
}
