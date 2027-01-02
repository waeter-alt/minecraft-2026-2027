package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.economy.PaiementVille;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.AllyAid;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.routes.AllianceRoad;
import fr.kodistan.interregne.routes.RouteEnds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

import java.util.function.Function;

/**
 * R40: what a town buys is paid by its treasury, then by the coins of the player who asks, and each part goes back where it
 * came from: the imperial road, the road to an ally, crates bought from the Empire, the war road, a contingent.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class OrPorteTests
{
    private OrPorteTests()
    {
    }

    /** A connected player of the test's own, carrying this much. */
    static ServerPlayer joueur(final GameTestHelper helper, final long or)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        player.getInventory().clearContent();
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), or, stack -> { });
        return player;
    }

    static long bourse(final ServerPlayer player)
    {
        return Wallet.value(new PlayerMainInvWrapper(player.getInventory()));
    }

    private static void porter(final ServerPlayer player, final long or)
    {
        player.getInventory().clearContent();
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), or, stack -> { });
    }

    private static IColony ville(final MinecraftServer server, final int id, final long tresor)
    {
        final IColony town = EcoTests.colony(id, EcoTests.permissions());
        EcoTests.drain(RegionalTreasury.get(server), town);
        RegionalTreasury.get(server).credit(town, tresor);
        return town;
    }

    private static void soldes(final GameTestHelper helper, final IColony town, final ServerPlayer player, final long tresor, final long bourse, final String quand)
    {
        EcoTests.expect(helper, tresor, RegionalTreasury.get(helper.getLevel().getServer()).balance(town), "treasury " + quand);
        EcoTests.expect(helper, bourse, bourse(player), "purse " + quand);
    }

    /**
     * The three cases of every payment: coins alone, both just enough, one short (nothing taken, and the refusal says one is
     * lacking).
     *
     * @param pay    pays, answering the refusal or null
     * @param defait undoes what a successful payment started, without giving anything back
     */
    private static void paiement(final GameTestHelper helper, final IColony town, final ServerPlayer player, final long cost, final Function<ServerPlayer, String> pay,
      final Runnable defait)
    {
        final RegionalTreasury treasury = RegionalTreasury.get(helper.getLevel().getServer());
        EcoTests.drain(treasury, town);
        porter(player, cost - 1);
        final String refus = pay.apply(player);
        EcoTests.check(helper, refus != null && refus.contains("Il manque 1 couronne "), "one couronne short must be refused, saying so: " + refus);
        soldes(helper, town, player, 0, cost - 1, "after the refusal");

        porter(player, cost + 7);
        EcoTests.check(helper, pay.apply(player) == null, "coins alone must be accepted");
        soldes(helper, town, player, 0, 7, "after paying with coins alone");
        defait.run();

        final long part = cost / 3;
        treasury.credit(town, part);
        porter(player, cost - part);
        EcoTests.check(helper, pay.apply(player) == null, "both together, just enough, must be accepted");
        soldes(helper, town, player, 0, 0, "after paying with both");
        defait.run();

        // Without a player (a command), the treasury alone
        porter(player, cost);
        EcoTests.check(helper, pay.apply(null) != null, "no player, an empty treasury: refused");
        soldes(helper, town, player, 0, cost, "after the refusal without a player");
    }

    @GameTest(template = "empty", batch = "orPorte_1")
    public static void laRouteImperialeAccepteLOrPorteEtLeRend(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ImperialRoutes routes = ImperialRoutes.get(server);
        final BlockPos market = new BlockPos(5_400, 64, 5_400);
        final long cost = Config.IMPERIAL_ROAD_COST.get();
        final IColony town = ville(server, 9_791, 0);
        final ServerPlayer player = joueur(helper, 0);
        try
        {
            paiement(helper, town, player, cost, who -> routes.pay(server, who, town, market), () -> {
                // Given back, then taken away: only the payment is looked at here
                routes.abandon(server, town.getID(), market);
                EcoTests.drain(RegionalTreasury.get(server), town);
            });

            // No way there: each part where it came from
            RegionalTreasury.get(server).credit(town, 150);
            porter(player, cost);
            EcoTests.check(helper, routes.pay(server, player, town, market) == null, "paid by both");
            soldes(helper, town, player, 0, 150, "once paid by both");
            final String rendu = routes.abandon(server, town.getID(), market);
            soldes(helper, town, player, 150, cost, "once no way was found");
            EcoTests.check(helper, rendu.equals("150 couronnes rendues au Trésor et " + (cost - 150) + " à " + player.getGameProfile().getName()), "the players must be told: " + rendu);
            EcoTests.check(helper, routes.abandon(server, town.getID(), market).isEmpty(), "never twice");
            soldes(helper, town, player, 150, cost, "after a second abandon");

            // The server stops during the study
            EcoTests.check(helper, routes.pay(server, player, town, market) == null, "paid again");
            ImperialRoutes.refundUnbuilt(server);
            ImperialRoutes.refundUnbuilt(server);
            soldes(helper, town, player, 150, cost, "after the stop");

            // The player has left: nothing is lost, the treasury gets it all
            EcoTests.check(helper, routes.pay(server, player, town, market) == null, "paid a third time");
            ArenaSessionTests.leave(player);
            routes.abandon(server, town.getID(), market);
            EcoTests.expect(helper, 150 + cost - 150, RegionalTreasury.get(server).balance(town), "the treasury when the player has left");
        }
        finally
        {
            partir(player);
            EcoTests.drain(RegionalTreasury.get(server), town);
        }
        helper.succeed();
    }

    private static void partir(final ServerPlayer player)
    {
        if (player.server.getPlayerList().getPlayer(player.getUUID()) == player)
        {
            ArenaSessionTests.leave(player);
        }
    }

    /** A graft gives half of the price back: town and player end up having paid what the rest alone would have cost them. */
    @GameTest(template = "empty", batch = "orPorte_2")
    public static void unRemboursementPartielRendDAbordLaBourse(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final IColony town = ville(server, 9_792, 100);
        final ServerPlayer player = joueur(helper, 300);
        try
        {
            final PaiementVille paid = PaiementVille.payer(server, player, town, 400);
            EcoTests.check(helper, paid != null, "paid");
            paid.rendre(server, 200);
            soldes(helper, town, player, 0, 200, "after half came back");
            porter(player, 50);
            RegionalTreasury.get(server).credit(town, 350);
            PaiementVille.payer(server, player, town, 400).rendre(server, 200);
            soldes(helper, town, player, 150, 50, "after half came back, mostly the treasury's");
            // Dead, the coins would be lost with the inventory
            porter(player, 400);
            EcoTests.drain(RegionalTreasury.get(server), town);
            final PaiementVille dernier = PaiementVille.payer(server, player, town, 400);
            player.setHealth(0);
            dernier.rendre(server);
            soldes(helper, town, player, 400, 0, "when the player is dead");
        }
        finally
        {
            partir(player);
            EcoTests.drain(RegionalTreasury.get(server), town);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "orPorte_3", timeoutTicks = 60_000)
    public static void laRouteVersUnAllieAccepteLOrPorteEtLeRend(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final IColony town = ville(server, 9_793, 0);
        final IColony ally = ville(server, 9_794, 0);
        Alliances.get(server).doPropose(9_793, 9_794);
        Alliances.get(server).doAccept(9_794, 9_793);
        // Two ends in the void of the test world: the study finds no way
        final RouteEnds.End from = new RouteEnds.End(helper.absolutePos(new BlockPos(2, 40, 2)), null, 9_793, -1, false);
        final RouteEnds.End to = new RouteEnds.End(helper.absolutePos(new BlockPos(2, 40, 90)), null, 9_794, -1, false);
        final long cost = Config.ALLIANCE_ROAD_COST.get();
        final ServerPlayer player = joueur(helper, 0);
        paiement(helper, town, player, cost, who -> AllianceRoad.request(server, who, town, ally, from, to), () -> {
            AllianceRoad.refundUnbuilt(server);
            EcoTests.drain(RegionalTreasury.get(server), town);
        });

        RegionalTreasury.get(server).credit(town, 50);
        porter(player, cost);
        EcoTests.check(helper, AllianceRoad.request(server, player, town, ally, from, to) == null, "paid by both");
        soldes(helper, town, player, 0, 50, "once paid by both");
        AllianceRoad.refundUnbuilt(server);
        AllianceRoad.refundUnbuilt(server);
        soldes(helper, town, player, 50, cost, "after the stop during the study");

        EcoTests.check(helper, AllianceRoad.request(server, player, town, ally, from, to) == null, "paid again");
        // The study plans on its own thread while an idle test server runs hundreds of ticks a second: hence the long timeout
        helper.succeedWhen(() -> {
            helper.assertFalse(AllianceRoad.building(9_793, 9_794), "the study must end");
            helper.assertTrue(AllianceRoad.impossible(9_793, 9_794) != AllianceRoad.WHY_NONE, "no way must be found across the void");
            soldes(helper, town, player, 50, cost, "once no way was found");
            partir(player);
            Alliances.get(server).doBreak(9_793, 9_794);
            EcoTests.drain(RegionalTreasury.get(server), town);
        });
    }

    @GameTest(template = "empty", batch = "orPorte_4")
    public static void lAchatImperialAccepteLOrPorteEtLeRend(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final Contracts contracts = Contracts.get(server);
        final ImperialMarket market = ImperialMarket.get(server);
        final int before = market.stock(Crate.BLE);
        market.setStock(Crate.BLE, 40);
        final long[] path = new long[8];
        for (int i = 0; i < path.length; i++)
        {
            path[i] = helper.absolutePos(new BlockPos(1 + i, 2, 3)).asLong();
        }
        final IColony town = ville(server, 9_795, 0);
        final ServerPlayer player = joueur(helper, 0);
        try
        {
            final long cost = Contracts.prixAchatImperial(server, Crate.BLE, 3);
            paiement(helper, town, player, cost, who -> contracts.commanderImperial(server, who, town, Crate.BLE, 3, path), () -> {
                contracts.all().removeIf(contract -> contract.buyer == 9_795);
                market.setStock(Crate.BLE, 40);
            });

            // Pillaged on the way out, across a restart: each part where it came from
            RegionalTreasury.get(server).credit(town, 20);
            porter(player, cost);
            EcoTests.check(helper, contracts.commanderImperial(server, player, town, Crate.BLE, 3, path) == null, "paid by both");
            soldes(helper, town, player, 0, 20, "once paid by both");
            final Contract order = contracts.all().getLast();
            final CompoundTag saved = contracts.save(new CompoundTag(), helper.getLevel().registryAccess());
            contracts.all().remove(order);
            final Contracts reloaded = Contracts.loadForTests(saved, helper.getLevel().registryAccess());
            reloaded.plunder(helper.getLevel(), reloaded.byId(order.id), helper.absolutePos(new BlockPos(2, 2, 2)), id -> id == 9_795 ? town : null, null);
            soldes(helper, town, player, 20, cost, "after the pillage on the way out");
        }
        finally
        {
            contracts.all().removeIf(contract -> contract.buyer == 9_795);
            market.setStock(Crate.BLE, before);
            partir(player);
            EcoTests.drain(RegionalTreasury.get(server), town);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "orPorte_5")
    public static void laRouteDeGuerreEtLeContingentAcceptentLOrPorte(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final IColony town = ville(server, 9_796, 0);
        final IColony ally = ville(server, 9_797, 0);
        final ServerPlayer player = joueur(helper, 0);
        try
        {
            final long influence = Math.max(1, Config.WAR_DECLARATION_COST.get());
            Influence.add(server, 9_796, influence * 2, "test");
            final long cost = Config.WAR_ROAD_COST.get();
            paiement(helper, town, player, cost, who -> Diplomacy.payDeclaration(server, who, town, influence, cost, paid -> { }), () -> { });
            Influence.forget(server, 9_796);
            Influence.add(server, 9_796, influence - 1, "test");
            porter(player, cost);
            EcoTests.check(helper, Diplomacy.payDeclaration(server, player, town, influence, cost, paid -> { }) != null, "short of Influence: refused");
            soldes(helper, town, player, 0, cost, "after a declaration refused for its Influence");

            Alliances.get(server).doPropose(9_796, 9_797);
            Alliances.get(server).doAccept(9_797, 9_796);
            final long contingent = AllyAid.get(server).refillCost(9_796, 9_797);
            porter(player, contingent - 1);
            final String refus = AllyAid.refill(player, town, ally);
            EcoTests.check(helper, refus != null && refus.contains("Il manque 1 couronne "), "a contingent one couronne short: " + refus);
            soldes(helper, town, player, 0, contingent - 1, "after the contingent's refusal");
            porter(player, contingent);
            EcoTests.check(helper, AllyAid.refill(player, town, ally) == null, "a contingent paid with coins alone");
            soldes(helper, town, player, 0, 0, "after the contingent");
        }
        finally
        {
            Influence.forget(server, 9_796);
            AllyAid.get(server).forget(9_796, 9_797);
            Alliances.get(server).doBreak(9_796, 9_797);
            partir(player);
            EcoTests.drain(RegionalTreasury.get(server), town);
        }
        helper.succeed();
    }
}
