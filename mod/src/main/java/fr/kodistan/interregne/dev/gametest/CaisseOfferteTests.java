package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.commerce.Commerce;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.commerce.ImperialRoutes;
import fr.kodistan.interregne.commerce.RelaisActionPayload;
import fr.kodistan.interregne.commerce.RelaisDesk;
import fr.kodistan.interregne.commerce.RelaisStatePayload;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateSink;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.region.MarketSites;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The crate the Empire offers each town once, asked for as the Relais does (its packet), on real MineColonies towns; and
 * the tutorial steps a departing caravan passes. Each test runs within one tick: the server moves none of these caravans.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CaisseOfferteTests
{
    private static final Crate CAISSE = Crate.BRIQUE;

    private CaisseOfferteTests()
    {
    }

    // ------------------------------------------------------------------ set-up

    /** Towns, players, contracts and stock put back at the end, whatever happened. */
    private static final class Scene implements AutoCloseable
    {
        final GameTestHelper helper;
        final ServerLevel level;
        final MinecraftServer server;
        final Contracts contracts;
        final RegionalTreasury treasury;
        final ImperialMarket market;
        final BlockPos porte;
        final long[] path;
        private final int stock;
        private final List<Contract> before;
        private final List<BlockPos> sites;
        private final List<ServerPlayer> players = new ArrayList<>();
        private final List<IColony> towns = new ArrayList<>();

        Scene(final GameTestHelper helper)
        {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            contracts = Contracts.get(server);
            treasury = RegionalTreasury.get(server);
            market = ImperialMarket.get(server);
            stock = market.stock(CAISSE);
            before = List.copyOf(contracts.all());
            porte = helper.absolutePos(new BlockPos(12, 2, 12));
            path = new long[8];
            for (int i = 0; i < path.length; i++)
            {
                path[i] = helper.absolutePos(new BlockPos(1 + i, 2, 10)).asLong();
            }
            // One destination, ours: a dock stands there or it is forgotten
            sites = MarketSites.get(server).all();
            sites.forEach(MarketSites.get(server)::remove);
            level.setBlock(porte, Crates.MARCHE.get().defaultBlockState(), Block.UPDATE_ALL);
            MarketSites.get(server).add(porte);
        }

        ServerPlayer player()
        {
            final ServerPlayer player = OrPorteTests.joueur(helper, 0);
            players.add(player);
            return player;
        }

        IColony town(final ServerPlayer owner, final String name, final BlockPos at)
        {
            final IColony town = AdminTests.town(helper, owner, name, at);
            towns.add(town);
            EcoTests.drain(treasury, town);
            return town;
        }

        IBuilding hut(final IColony town, final Block block, final BlockPos rel)
        {
            final BlockPos pos = helper.absolutePos(rel);
            final BlockState state = block.defaultBlockState();
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(pos, state, Block.UPDATE_ALL);
            block.setPlacedBy(level, pos, state, null, ItemStack.EMPTY);
            IBuilding building = town.getBuildingManager().getBuilding(pos);
            if (building == null && level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding entity)
            {
                building = town.getBuildingManager().addNewBuilding(entity, level);
            }
            if (building == null)
            {
                throw new GameTestAssertException("hutte non enregistrée : " + block);
            }
            building.setBuildingLevel(1);
            return building;
        }

        /** A warehouse of level 1 and its rack. */
        void warehouse(final IColony town, final BlockPos at, final BlockPos rackAt)
        {
            final IBuilding warehouse = hut(town, ModBlocks.blockHutWareHouse, at);
            final BlockPos pos = helper.absolutePos(rackAt);
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(pos, ModBlocks.blockRack.defaultBlockState(), Block.UPDATE_ALL);
            if (!(level.getBlockEntity(pos) instanceof AbstractTileEntityRack rack))
            {
                throw new GameTestAssertException("pas d'étagère MineColonies posée");
            }
            rack.updateItemStorage();
            warehouse.addContainerPosition(pos);
        }

        void route(final IColony town)
        {
            ImperialRoutes.get(server).complete(town.getID(), porte, path);
        }

        int count(final IColony town)
        {
            return contracts.of(town.getID()).size();
        }

        Set<String> actions(final IColony town)
        {
            return Tutorial.entry(server, town).actions();
        }

        /** The offer as the window asks for it. */
        void clic(final ServerPlayer player, final IColony town)
        {
            RelaisDesk.onAction(new RelaisActionPayload(RelaisActionPayload.BUY_IMPERIAL, town.getID(), 0, porte.asLong(), CAISSE.ordinal(), 1, 0, 0, true), from(player));
        }

        /** The offer, straight to its rules, with the refusal. */
        String offre(final ServerPlayer player, final IColony town)
        {
            return contracts.prendreOffre(player, server, town, porte, CAISSE);
        }

        @Override
        public void close()
        {
            contracts.all().retainAll(before);
            market.setStock(CAISSE, stock);
            final MarketSites docks = MarketSites.get(server);
            docks.all().forEach(docks::remove);
            sites.forEach(docks::add);
            for (final IColony town : towns)
            {
                EcoTests.drain(treasury, town);
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, level);
            }
            players.forEach(ArenaSessionTests::leave);
        }
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(CaisseOfferteTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void ok(final boolean condition, final String what)
    {
        if (!condition)
        {
            throw new GameTestAssertException(what);
        }
    }

    private static void egal(final long attendu, final long obtenu, final String what)
    {
        ok(attendu == obtenu, what + " : attendu " + attendu + ", obtenu " + obtenu);
    }

    // ------------------------------------------------------------------ the offer

    /**
     * Every place at the Relais taken and the Empire out of stock: the offer leaves all the same, once. The second member
     * clicking at the same moment is refused and pays nothing, though the town could pay.
     */
    @GameTest(template = "empty", batch = "caisseOfferte1")
    public static void uneSeuleParVilleMemePleineEtEmpireVide(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper))
        {
            final ServerPlayer a = s.player();
            final ServerPlayer b = OrPorteTests.joueur(helper, 700);
            s.players.add(b);
            final IColony town = s.town(a, "Offre", new BlockPos(2, 2, 2));
            final IPermissions perms = town.getPermissions();
            perms.addPlayer(b.getUUID(), b.getGameProfile().getName(), perms.getRankOfficer());
            s.hut(town, Commerce.RELAIS_BLOCK.get(), new BlockPos(6, 2, 2));
            s.warehouse(town, new BlockPos(10, 2, 2), new BlockPos(10, 2, 5));
            s.route(town);
            s.market.setStock(CAISSE, 0);
            for (int i = 0; i < Contracts.capacity(town); i++)
            {
                s.contracts.dispatchImperial(s.server, town.getID(), Crate.BOIS, 1, s.path);
            }
            final int full = s.count(town);
            egal(Contracts.capacity(town), s.contracts.occupied(town.getID()), "les places sont prises");
            s.treasury.credit(town, 5_000);
            // The buildings just set up pay their own steps now, not in the middle of the measure
            Tutorial.advance(s.server, town, null);
            final long tresor = s.treasury.balance(town);
            ok(RelaisDesk.etat(a, town, null).imperial().offre(), "la fenêtre annonce l'offre");
            ok(!s.actions(town).contains(Parcours.ACHAT_CAISSE), "l'étape n'est pas faite d'avance");

            s.clic(a, town);
            egal(full + 1, s.count(town), "la caravane offerte part");
            s.clic(b, town);

            egal(full + 1, s.count(town), "une seule caravane pour deux clics");
            egal(tresor, s.treasury.balance(town), "le Trésor");
            egal(700, OrPorteTests.bourse(b), "la bourse du second membre");
            egal(0, s.market.stock(CAISSE), "le stock de l'Empire");
            egal(Contracts.capacity(town), s.contracts.occupied(town.getID()), "l'offre ne prend pas de place");
            final Contract contract = s.contracts.of(town.getID()).getLast();
            ok(contract.offerte && contract.achatImperial() && contract.quantity == 1 && contract.total() == 0 && contract.prix == 0, "une caisse, pour rien");
            final RelaisStatePayload state = RelaisDesk.etat(b, town, null);
            ok(!state.imperial().offre(), "la fenêtre ne l'annonce plus");
            egal(1, state.contracts().stream().filter(RelaisStatePayload.Row::offerte).count(), "la ligne offerte");
            ok(s.actions(town).containsAll(Set.of(Parcours.ACHAT_CAISSE, Parcours.CARAVANE)), "départ = étape réussie : " + s.actions(town));
        }
        helper.succeed();
    }

    /** Each missing condition refuses and leaves the offer whole; then the Relais torn down and rebuilt gives no second one. */
    @GameTest(template = "empty", batch = "caisseOfferte2")
    public static void lesRefusNeLaConsommentPasEtLeRelaisRebatiNeLaRendPas(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper))
        {
            final ServerPlayer a = s.player();
            final ServerPlayer etranger = s.player();
            final IColony town = s.town(a, "Refus", new BlockPos(2, 2, 2));
            ok(s.offre(a, town) != null, "sans relais");
            IBuilding relais = s.hut(town, Commerce.RELAIS_BLOCK.get(), new BlockPos(6, 2, 2));
            ok(s.offre(a, town) != null, "sans route");
            s.route(town);
            final String sansEntrepot = s.offre(a, town);
            ok(sansEntrepot != null && sansEntrepot.contains("Entrepôt"), "sans entrepôt : " + sansEntrepot);
            s.warehouse(town, new BlockPos(10, 2, 2), new BlockPos(10, 2, 5));
            ok(s.offre(etranger, town) != null, "un inconnu");
            egal(0, s.count(town), "aucune caravane partie");
            ok(s.contracts.offreDisponible(town.getID()), "l'offre tient toujours");

            ok(s.offre(a, town) == null, "tout est là : l'offre part");
            s.level.removeBlock(relais.getPosition(), false);
            town.getBuildingManager().removeBuilding(relais, Set.of());
            egal(0, Contracts.relaisLevel(town), "le relais est démoli");
            relais = s.hut(town, Commerce.RELAIS_BLOCK.get(), new BlockPos(6, 2, 2));
            egal(1, Contracts.relaisLevel(town), "le relais est rebâti");
            ok(!RelaisDesk.etat(a, town, null).imperial().offre() && s.offre(a, town) != null, "pas de seconde caisse");
            egal(1, s.count(town), "une seule caravane");
        }
        helper.succeed();
    }

    /** Lost in every way a purchase can be: the Empire's stock never moves, nothing is credited, and the offer stays spent. */
    @GameTest(template = "empty", batch = "caisseOfferte3")
    public static void perdueElleNeRendNiStockNiCouronnes(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper))
        {
            s.market.setStock(CAISSE, 40);
            final BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
            for (int cas = 0; cas < 4; cas++)
            {
                final int id = 9_811 + cas;
                s.contracts.oublierOffre(id);
                final IColony town = EcoTests.colony(id, EcoTests.permissions());
                EcoTests.drain(s.treasury, town);
                ok(s.contracts.envoyerOffre(s.server, null, town, CAISSE, s.path) == null, "cas " + cas + " : l'offre part");
                final Contract contract = s.contracts.all().getLast();
                int tombees = 0;
                switch (cas)
                {
                    case 0 -> s.contracts.plunder(s.level, contract, at, i -> town, null);
                    case 1 ->
                    {
                        contract.phase = Contract.RETOUR;
                        s.contracts.plunder(s.level, contract, at, i -> town, null);
                        tombees = 1;
                    }
                    case 2 ->
                    {
                        contract.phase = Contract.RETOUR;
                        contract.state = Contract.WAITING;
                        final RackSink aucun = new RackSink(CrateSink.Reach.NONE);
                        boolean fini = false;
                        for (int i = 0; i < 5 && !fini; i++)
                        {
                            fini = s.contracts.tickAchat(s.server, s.level, contract, 1, false, true, c -> town, sink -> aucun);
                        }
                        ok(fini, "sans entrepôt à l'arrivée, la caravane s'en va");
                        s.contracts.all().remove(contract);
                    }
                    default -> s.contracts.cancelOf(s.server, id, i -> town);
                }
                ok(s.contracts.byId(contract.id) == null, "cas " + cas + " : la caravane est finie");
                egal(tombees, EcoCaravanLossTests.pickUpCrates(helper, at), "cas " + cas + " : caisses tombées");
                egal(40, s.market.stock(CAISSE), "cas " + cas + " : stock de l'Empire");
                egal(0, s.treasury.balance(town), "cas " + cas + " : Trésor");
                ok(!s.contracts.offreDisponible(id), "cas " + cas + " : l'offre reste consommée");
                s.contracts.oublierOffre(id);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "caisseOfferte3")
    public static void laSauvegardeGardeLOffrePriseEtLaCaravane(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final Contracts contracts = Contracts.get(server);
        final int id = 9_821;
        contracts.oublierOffre(id);
        final IColony town = EcoTests.colony(id, EcoTests.permissions());
        final long[] path = {helper.absolutePos(BlockPos.ZERO).asLong(), helper.absolutePos(new BlockPos(1, 0, 0)).asLong()};
        ok(contracts.envoyerOffre(server, null, town, CAISSE, path) == null, "l'offre part");
        final Contract contract = contracts.all().getLast();
        try
        {
            final Contracts relu = Contracts.loadForTests(contracts.save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            final Contract back = relu.byId(contract.id);
            ok(back != null && back.offerte && back.total() == 0, "la caravane offerte est relue");
            egal(0, relu.occupied(id), "elle ne prend toujours pas de place");
            ok(!relu.offreDisponible(id) && relu.offreDisponible(id + 1), "l'offre prise est relue, celle d'une autre ville intacte");
        }
        finally
        {
            contracts.all().remove(contract);
            contracts.oublierOffre(id);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ the steps

    /** A paid purchase, a crate sold and goods sold each pass their step the moment the caravan leaves, not before. */
    @GameTest(template = "empty", batch = "caisseOfferte4")
    public static void chaqueDepartReussitSonEtape(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper))
        {
            final ServerPlayer a = s.player();
            final IColony town = s.town(a, "Départs", new BlockPos(2, 2, 2));
            s.hut(town, Commerce.RELAIS_BLOCK.get(), new BlockPos(6, 2, 2)).setBuildingLevel(3);
            s.warehouse(town, new BlockPos(10, 2, 2), new BlockPos(10, 2, 5));
            s.route(town);
            s.market.setStock(CAISSE, 40);

            ok(s.contracts.sellImperial(a, s.server, town, s.porte, CAISSE, 1) != null, "rien à vendre : refusé");
            ok(!s.actions(town).contains(Parcours.CARAVANE), "un refus ne réussit rien");
            s.treasury.credit(town, 5_000);
            ok(s.contracts.buyImperial(a, s.server, town, s.porte, CAISSE, 1) == null, "l'achat payé part");
            ok(s.actions(town).containsAll(Set.of(Parcours.ACHAT_CAISSE, Parcours.CARAVANE)), "achat : " + s.actions(town));

            egal(3, CrateStores.storeInWarehouse(town, CAISSE, 3), "caisses rangées");
            final String vente = s.contracts.sellImperial(a, s.server, town, s.porte, CAISSE, 2);
            ok(vente == null, "la vente de caisses part : " + vente);
            ok(s.actions(town).contains(Parcours.VENTE_CAISSE) && !s.actions(town).contains(Parcours.VENTE_OBJET), "vente de caisse : " + s.actions(town));

            // Eight in stock, three sold: the player says how many
            final ItemStack fer = new ItemStack(Items.IRON_INGOT, 3);
            ok(Appraisal.unit(fer) > 0, "l'Empire rachète le fer");
            ok(net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(CrateStores.warehouseRacks(town), fer.copyWithCount(8), false).isEmpty(), "fer rangé");
            final String objets = s.contracts.sellHotelVentes(a, s.server, town, s.porte, List.of(fer), Contracts.priceOf(List.of(fer)));
            ok(objets == null, "la vente d'objets part : " + objets);
            ok(s.actions(town).contains(Parcours.VENTE_OBJET), "vente d'objet : " + s.actions(town));
            egal(5, Contracts.warehouseGoods(town).stream().filter(g -> g.is(Items.IRON_INGOT)).mapToInt(ItemStack::getCount).sum(), "le reste ne part pas");
        }
        helper.succeed();
    }

    /** A trade between towns: the caravan is the seller's, whose town alone hears of it, and no step is passed. */
    @GameTest(template = "empty", batch = "caisseOfferte5")
    public static void unEchangeNeCompteQuePourLaVilleVendeuse(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper))
        {
            final ServerPlayer a = s.player();
            final ServerPlayer b = s.player();
            final IColony seller = s.town(a, "Vendeuse", new BlockPos(2, 2, 2));
            s.hut(seller, Commerce.RELAIS_BLOCK.get(), new BlockPos(6, 2, 2));
            s.warehouse(seller, new BlockPos(10, 2, 2), new BlockPos(10, 2, 5));
            final IColony buyer = s.town(b, "Acheteuse", new BlockPos(2, 2, 8));
            s.hut(buyer, Commerce.RELAIS_BLOCK.get(), new BlockPos(6, 2, 8));
            s.warehouse(buyer, new BlockPos(10, 2, 8), new BlockPos(10, 2, 11));
            final Alliances alliances = Alliances.get(s.server);
            alliances.doPropose(seller.getID(), buyer.getID());
            alliances.doAccept(buyer.getID(), seller.getID());
            final RouteRegistry registry = RouteRegistry.get(s.server);
            final BlockPos from = BlockPos.of(s.path[0]);
            registry.record(ChantierRouteTests.droite(from, 8), new RouteEnds.End(from, null, seller.getID(), -1, false),
              new RouteEnds.End(from.south(7), null, buyer.getID(), -1, false));
            final int road = registry.roadCount() - 1;
            try
            {
                egal(2, CrateStores.storeInWarehouse(seller, CAISSE, 2), "caisses rangées");
                s.treasury.credit(buyer, 100);
                final String offre = s.contracts.offer(a, s.server, seller, buyer, CAISSE, 2, 10);
                ok(offre == null, "l'offre est faite : " + offre);
                ok(!s.actions(seller).contains(Parcours.CARAVANE), "une offre n'est pas un départ");
                final String accord = s.contracts.accept(b, s.server, buyer, s.contracts.all().getLast().id);
                ok(accord == null, "l'offre est acceptée : " + accord);
                ok(s.actions(seller).contains(Parcours.CARAVANE), "la ville vendeuse a sa caravane");
                ok(!s.actions(seller).contains(Parcours.VENTE_CAISSE), "un échange n'est pas une vente à l'Empire");
                ok(!s.actions(buyer).contains(Parcours.CARAVANE), "rien pour l'acheteuse");
            }
            finally
            {
                registry.erase(road);
                alliances.doBreak(seller.getID(), buyer.getID());
            }
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ no road possible

    /** The three causes close the road's step: no destination, a destination too far, no way found. A paid attempt reopens it. */
    @GameTest(template = "empty", batch = "caisseOfferte6")
    public static void lesTroisCausesDeRouteImpossible(final GameTestHelper helper)
    {
        try (Scene s = new Scene(helper))
        {
            final ServerPlayer a = s.player();
            final IColony town = s.town(a, "Sans issue", new BlockPos(2, 2, 2));
            s.hut(town, Commerce.RELAIS_BLOCK.get(), new BlockPos(6, 2, 2));
            final ImperialRoutes routes = ImperialRoutes.get(s.server);
            final MarketSites docks = MarketSites.get(s.server);
            s.treasury.credit(town, 100_000);
            final long tresor = s.treasury.balance(town);

            // 1. No destination in this world
            docks.remove(s.porte);
            egal(0, RelaisDesk.etat(a, town, null).imperial().docks().size(), "aucune destination");
            RelaisDesk.send(a, town, null);
            impossible(s, town, true, "sans destination");

            // 2. A destination too far: the window alone finds it out, its button is not there
            Tutorial.onRouteImpossible(town, false);
            final BlockPos loin = town.getCenter().offset(200_000, 0, 0);
            docks.add(loin);
            RelaisDesk.send(a, town, null);
            egal(RelaisStatePayload.Dock.TOO_FAR, RelaisDesk.etat(a, town, null).imperial().docks().getFirst().state(), "destination trop loin");
            impossible(s, town, true, "trop loin, à l'ouverture du relais");
            Tutorial.onRouteImpossible(town, false);
            final RouteEnds.End ici = new RouteEnds.End(town.getCenter(), null, town.getID(), -1, false);
            ok(routes.open(s.level, a, town, loin, ici, new RouteEnds.End(loin, null, 0, -1, false)) != null, "trop loin : refusé");
            impossible(s, town, true, "trop loin, à l'essai");
            egal(tresor, s.treasury.balance(town), "le prix est rendu");
            docks.remove(loin);

            // 3. No way found, a new attempt opening the step again in between
            final BlockPos pres = helper.absolutePos(new BlockPos(12, 1, 12));
            final RouteEnds.End la = new RouteEnds.End(pres, null, 0, -1, false);
            final String refus = routes.open(s.level, a, town, pres, ici, la);
            ok(refus == null, "l'essai est payé : " + refus);
            impossible(s, town, false, "un essai payé rouvre l'étape");
            ImperialRoutes.etudiee(s.level, town, pres, ici, la, null);
            ok(ImperialRoutes.failed(town.getID(), pres), "aucun tracé");
            impossible(s, town, true, "aucun tracé");
            egal(tresor, s.treasury.balance(town), "le prix est rendu");
            // The reason of FAILED is not saved: the step must stay closed without it
            ImperialRoutes.get(s.server).forget(town.getID());
            impossible(s, town, true, "l'échec oublié ne rouvre rien");
        }
        helper.succeed();
    }

    private static void impossible(final Scene s, final IColony town, final boolean attendu, final String quand)
    {
        ok(s.actions(town).contains(Parcours.ROUTE_IMPOSSIBLE) == attendu, quand + " : route impossible " + (attendu ? "attendue" : "de trop"));
    }
}
