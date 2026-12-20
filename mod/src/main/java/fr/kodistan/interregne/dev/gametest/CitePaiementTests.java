package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.CitePayment;
import fr.kodistan.interregne.economy.ImperialBank;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.ecurie.Ecuries;
import fr.kodistan.interregne.ecurie.Montures;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.region.MarketBlock;
import fr.kodistan.interregne.region.MarketSites;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

import java.util.List;
import java.util.UUID;

/**
 * Purchases in the imperial city: carried gold, then the Imperial Bank and its fee, never the regional treasury; all or
 * nothing, no Couronne lost or made. The split itself is checked by {@code CitePurseTest}.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CitePaiementTests
{
    private static final String VENDEUR = "essai_paiement_cite";

    private CitePaiementTests()
    {
    }

    private static ServerPlayer client(final GameTestHelper helper, final long porte, final long banque)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "client-cite"));
        final BlockPos at = helper.absolutePos(new BlockPos(2, 1, 2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.getInventory().clearContent();
        doter(player, porte, banque);
        return player;
    }

    private static void doter(final ServerPlayer player, final long porte, final long banque)
    {
        Wallet.give(purse(player), porte, stack -> {
            throw new GameTestAssertException("la bourse de départ a débordé");
        });
        ImperialBank.get(player.server).credit(player.getUUID(), banque);
    }

    private static PlayerMainInvWrapper purse(final ServerPlayer player)
    {
        return new PlayerMainInvWrapper(player.getInventory());
    }

    private static void attend(final ServerPlayer player, final long porte, final long banque, final String quoi)
    {
        final long p = Wallet.value(purse(player));
        final long b = ImperialBank.get(player.server).balance(player.getUUID());
        if (p != porte || b != banque)
        {
            throw new GameTestAssertException(quoi + " : attendu " + porte + " sur lui et " + banque + " en banque, obtenu " + p + " et " + b);
        }
    }

    private static void check(final boolean ok, final String quoi)
    {
        if (!ok)
        {
            throw new GameTestAssertException(quoi);
        }
    }

    @GameTest(template = "empty")
    public static void orPorteDAbordPuisBanqueEtSesFrais(final GameTestHelper helper)
    {
        final ServerPlayer riche = client(helper, 1_000, 5_000);
        check(new CitePayment(400, 0, 0).equals(CitePayment.pay(riche, 400)), "l'or porté suffit");
        attend(riche, 600, 5_000, "la banque n'est pas touchée");

        final long frais = ImperialBank.feeFor(1_400);
        check(new CitePayment(600, 1_400, frais).equals(CitePayment.pay(riche, 2_000)), "la banque complète");
        attend(riche, 0, 5_000 - 1_400 - frais, "les frais ne portent que sur la part de la banque");

        final ServerPlayer banque = client(helper, 0, 1_000);
        check(CitePayment.pay(banque, 1_000) == null, "les frais seuls manquent");
        attend(banque, 0, 1_000, "refusé : rien n'est débité");
        check(CitePayment.pay(banque, 500) != null, "la banque seule paie");
        attend(banque, 0, 1_000 - 500 - ImperialBank.feeFor(500), "banque seule");

        final ServerPlayer pauvre = client(helper, 300, 400);
        check(CitePayment.pay(pauvre, 701) == null, "trop cher");
        attend(pauvre, 300, 400, "aucun débit partiel");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unRemboursementRevientDOuIlVient(final GameTestHelper helper)
    {
        final ServerPlayer player = client(helper, 300, 5_000);
        CitePayment.pay(player, 1_300).refund(player, 1_300);
        attend(player, 300, 5_000, "tout rendu, frais compris");
        CitePayment.pay(player, 1_300).refund(player, 1_100);
        attend(player, 100, 5_000, "200 gardés : comme un achat de 200");
        doter(player, 200, 0);
        CitePayment.pay(player, 1_300).refund(player, 500);
        attend(player, 0, 5_000 - 500 - ImperialBank.feeFor(500), "800 gardés : comme un achat de 800");
        helper.succeed();
    }

    /** Change that finds no room falls at the player's feet: nothing lost, nothing made. */
    @GameTest(template = "empty")
    public static void inventairePleinNePerdRien(final GameTestHelper helper)
    {
        final ServerPlayer player = client(helper, 0, 2_000);
        for (int slot = 1; slot < player.getInventory().items.size(); slot++)
        {
            player.getInventory().items.set(slot, new ItemStack(Items.DIRT, 64));
        }
        Wallet.give(purse(player), 1_000, stack -> helper.fail("une seule pièce doit tenir dans une case"));
        check(CitePayment.pay(player, 37) != null, "payé");
        helper.runAfterDelay(2, () -> {
            final AABB autour = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(8);
            final long sol = helper.getLevel().getEntitiesOfClass(ItemEntity.class, autour).stream().mapToLong(e -> Wallet.value(e.getItem())).sum();
            check(Wallet.value(purse(player)) + sol == 963, "monnaie sur lui et au sol : " + (Wallet.value(purse(player)) + sol));
            check(ImperialBank.get(player.server).balance(player.getUUID()) == 2_000, "banque intacte");
            helper.succeed();
        });
    }

    /** A vendor who refuses the third lot: the lots not delivered go back to the bank, with their fee. */
    @GameTest(template = "empty")
    public static void unAchatInterrompuRendSaPartALaBanque(final GameTestHelper helper)
    {
        ShopCatalogs.put(new ShopCatalog(VENDEUR, "Essai", List.of(new ShopCatalog.Offer(0, new ItemStack(Items.LANTERN), 500, -1, 0)), List.of()));
        ShopBehaviour.register(VENDEUR, new ShopBehaviour()
        {
            @Override
            public String refuse(final ServerPlayer player, final ShopkeeperEntity vendor, final ShopCatalog.Offer offer)
            {
                return player.getInventory().countItem(Items.LANTERN) >= 2 ? "Deux, pas plus." : null;
            }
        });
        final ShopkeeperEntity vendor = ShopEntities.VENDEUR.get().create(helper.getLevel());
        vendor.setVendor(VENDEUR);
        final ServerPlayer player = client(helper, 600, 10_000);
        final ShopService.Result result = ShopService.buy(player, vendor, 0, 5);
        check(result.ok() && player.getInventory().countItem(Items.LANTERN) == 2, "deux lots livrés : " + result.notice());
        attend(player, 0, 10_000 - 400 - ImperialBank.feeFor(400), "payé comme deux lots");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unSoinEtUnChevalSePaientAvecLaBanque(final GameTestHelper helper)
    {
        final ServerPlayer player = client(helper, 500, 10_000);
        final Style style = Style.neuf(Race.ANDALOU);
        final int prix = Ecuries.total(Race.ANDALOU, style, false);
        final Montures.Achat achat = Montures.acheter(player, Race.ANDALOU, style, prix);
        check(achat.refus() == null, "cheval acheté : " + achat.refus());
        attend(player, 0, 10_000 - (prix - 500) - ImperialBank.feeFor(prix - 500), "cheval payé");
        final ServerPlayer juste = client(helper, 0, prix);
        final Montures.Achat refus = Montures.acheter(juste, Race.ANDALOU, style, prix);
        check(refus.monture() == null && refus.refus().contains("frais"), "refusé pour les frais : " + refus.refus());
        attend(juste, 0, prix, "rien débité");
        helper.succeed();
    }

    /** The counter in the city refuses the regional treasury and takes the bank; the caravans' dock keeps the treasury. */
    @GameTest(template = "empty", batch = "citePaiementVille")
    public static void leTresorRegionalNePaieJamaisAuComptoir(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final BlockPos comptoir = helper.absolutePos(new BlockPos(1, 2, 1));
        final BlockPos quai = helper.absolutePos(new BlockPos(3, 2, 1));
        player.teleportTo(helper.getLevel(), comptoir.getX() + 1.5, comptoir.getY(), comptoir.getZ() + 1.5, 0, 0);
        player.getInventory().clearContent();
        final ImperialBank banque = ImperialBank.get(player.server);
        banque.credit(player.getUUID(), -banque.balance(player.getUUID()));
        final IColony ville = AdminTests.town(helper, player, "Ville du paiement", new BlockPos(5, 2, 5));
        final RegionalTreasury tresor = RegionalTreasury.get(player.server);
        final ImperialMarket marche = ImperialMarket.get(player.server);
        final Crate caisse = Crate.values()[0];
        final int stock = marche.stock(caisse);
        try
        {
            helper.getLevel().setBlockAndUpdate(comptoir, Crates.COMPTOIR.get().defaultBlockState());
            helper.getLevel().setBlockAndUpdate(quai, Crates.MARCHE.get().defaultBlockState());
            marche.setStock(caisse, 50);
            final long prix = marche.buyTotal(caisse, 1);
            tresor.credit(ville, prix * 10 - tresor.balance(ville));

            MarketBlock.onAction(new RegionActionPayload(comptoir, RegionActionPayload.MARKET_BUY, 0, 1), player);
            check(marche.stock(caisse) == 50 && tresor.balance(ville) == prix * 10, "le trésor régional est refusé au comptoir");

            fr.kodistan.interregne.cite.shop.DoubleAchat.oublier(player);
            banque.credit(player.getUUID(), prix * 10);
            MarketBlock.onAction(new RegionActionPayload(comptoir, RegionActionPayload.MARKET_BUY, 0, 1), player);
            check(marche.stock(caisse) == 49, "la banque impériale paie au comptoir");
            attend(player, 0, prix * 10 - prix - ImperialBank.feeFor(prix), "caisse payée par la banque");
            check(tresor.balance(ville) == prix * 10, "trésor intact");

            final long auQuai = marche.buyTotal(caisse, 1);
            MarketBlock.onAction(new RegionActionPayload(quai, RegionActionPayload.MARKET_BUY, 0, 1), player);
            check(marche.stock(caisse) == 48 && tresor.balance(ville) == prix * 10 - auQuai, "le quai garde le trésor régional");
        }
        finally
        {
            marche.setStock(caisse, stock);
            MarketSites.get(player.server).remove(quai);
            IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, helper.getLevel());
            ArenaSessionTests.leave(player);
        }
        helper.succeed();
    }
}
