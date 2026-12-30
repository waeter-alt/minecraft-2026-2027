package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.cite.shop.DoubleAchat;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.routes.RoutePlanning;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The server side of the Relais commercial window: runs what the player asks, answers with the state to show.
 */
public final class RelaisDesk
{
    private RelaisDesk()
    {
    }

    public static void onAction(final RelaisActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.server.overworld());
        if (colony == null || !Membership.isMember(colony, player))
        {
            return;
        }
        String notice = null;
        final Contracts contracts = Contracts.get(player.server);
        switch (payload.action())
        {
            case RelaisActionPayload.OFFER ->
            {
                final IColony buyer = IColonyManager.getInstance().getColonyByWorld(payload.other(), player.server.overworld());
                final Crate crate = payload.crate() >= 0 && payload.crate() < Crate.values().length ? Crate.values()[payload.crate()] : null;
                notice = buyer == null || crate == null ? "Offre invalide." : contracts.offer(player, player.server, colony, buyer, crate, payload.quantity(), payload.price(), payload.escort());
            }
            case RelaisActionPayload.ACCEPT -> notice = contracts.accept(player, player.server, colony, payload.contract());
            case RelaisActionPayload.CANCEL -> notice = contracts.cancel(player, colony, payload.contract());
            case RelaisActionPayload.OPEN_ROUTE ->
            {
                final BlockPos market = ImperialGate.find(player.server, colony, payload.contract());
                notice = market == null ? "Pas d'Entrepôts de la Couronne dans ce monde : préviens un Intendant." : ImperialRoutes.get(player.server).open(player.serverLevel(), player, colony, market);
            }
            case RelaisActionPayload.SELL_IMPERIAL ->
            {
                final BlockPos market = ImperialGate.find(player.server, colony, payload.contract());
                final Crate crate = payload.crate() >= 0 && payload.crate() < Crate.values().length ? Crate.values()[payload.crate()] : null;
                notice = market == null || crate == null ? "Vente invalide." : contracts.sellImperial(player, player.server, colony, market, crate, payload.quantity());
            }
            case RelaisActionPayload.BUY_IMPERIAL ->
            {
                // Both packets of a double click leave before the window is refreshed: the second would pay a second caravan
                if (DoubleAchat.repete(player, "relais " + colony.getID() + " achat " + payload.contract() + " " + payload.crate() + " " + payload.quantity()))
                {
                    return;
                }
                notice = buyImperial(player, colony, payload);
            }
            default ->
            {
            }
        }
        send(player, colony, notice);
    }

    @Nullable
    private static String buyImperial(final ServerPlayer player, final IColony colony, final RelaisActionPayload payload)
    {
        final BlockPos porte = ImperialGate.find(player.server, colony, payload.contract());
        final Crate crate = payload.crate() >= 0 && payload.crate() < Crate.values().length ? Crate.values()[payload.crate()] : null;
        if (porte == null || crate == null || payload.quantity() < 1)
        {
            return "Achat invalide.";
        }
        if (payload.offre())
        {
            // Never the price instead: another member may have taken the offer since the window was drawn
            return Contracts.get(player.server).prendreOffre(player, player.server, colony, porte, crate);
        }
        // The stock moved since the window was drawn (another town bought): never charge more than the price shown
        final long prix = Contracts.prixAchatImperial(player.server, crate, payload.quantity());
        if (payload.price() > 0 && prix > payload.price())
        {
            return "Le prix a changé : " + prix + " au lieu de " + payload.price() + ". Vérifie puis recommence.";
        }
        return Contracts.get(player.server).buyImperial(player, player.server, colony, porte, crate, payload.quantity());
    }

    /**
     * A caravan of warehouse goods to the Hôtel des Ventes.
     */
    public static void onShip(final RelaisShipPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(payload.colony(), player.server.overworld());
        if (colony == null || !Membership.isMember(colony, player))
        {
            return;
        }
        final BlockPos market = ImperialGate.find(player.server, colony, payload.dock());
        final String notice = market == null ? "Vente invalide." : Contracts.get(player.server).sellHotelVentes(player, player.server, colony, market, payload.goods(), payload.quote());
        send(player, colony, notice);
    }

    public static void send(final ServerPlayer player, final IColony colony, @Nullable final String notice)
    {
        final RelaisStatePayload etat = etat(player, colony, notice);
        if (aucuneRoute(etat.imperial().docks()))
        {
            // A destination too far has no button: the opening of the Relais is the only moment to find it out
            ImperialRoutes.tuto(colony, () -> Tutorial.onRouteImpossible(colony, true));
        }
        PacketDistributor.sendToPlayer(player, etat);
    }

    /** No road to the Empire, open, under way or possible: no destination, or each one too far or without a way. */
    static boolean aucuneRoute(final List<RelaisStatePayload.Dock> docks)
    {
        return docks.stream().allMatch(dock -> dock.state() == RelaisStatePayload.Dock.TOO_FAR || dock.state() == RelaisStatePayload.Dock.FAILED);
    }

    /** What the window shows this player now. Public for the GameTests. */
    public static RelaisStatePayload etat(final ServerPlayer player, final IColony colony, @Nullable final String notice)
    {
        final Contracts contracts = Contracts.get(player.server);
        final List<RelaisStatePayload.Partner> partners = new ArrayList<>();
        for (final IColony other : IColonyManager.getInstance().getColonies(player.server.overworld()))
        {
            if (other.getID() != colony.getID())
            {
                partners.add(new RelaisStatePayload.Partner(other.getID(), other.getName(), Contracts.mayTrade(player.server, colony.getID(), other.getID())));
            }
        }
        final List<RelaisStatePayload.Row> rows = new ArrayList<>();
        for (final Contract contract : contracts.of(colony.getID()))
        {
            final IColony seller = contract.achatImperial() ? null : IColonyManager.getInstance().getColonyByWorld(contract.seller, player.server.overworld());
            final IColony buyer = IColonyManager.getInstance().getColonyByWorld(contract.buyer, player.server.overworld());
            final Crate crate = Crate.byId(contract.crate);
            final int percent = contract.state == Contract.OFFER || contract.path.length < 2 ? 0 : (int) Math.round(100.0 * contract.progress / (contract.path.length - 1));
            rows.add(new RelaisStatePayload.Row(contract.id, contract.seller, contract.achatImperial() ? "l'Empire" : seller == null ? "?" : seller.getName(), contract.buyer,
              contract.imperial() ? "l'Empire" : buyer == null ? "?" : buyer.getName(),
              crate == null ? 0 : crate.ordinal(), contract.quantity, contract.unitPrice, contract.state, percent, contract.escort,
              contract.state == Contract.OFFER ? Escort.headcount(contract.escort) : contract.swordsmenLeft + contract.archersLeft,
              contract.hotelVentes() && !contract.goods.isEmpty() ? contract.goods.getFirst().copyWithCount(1) : net.minecraft.world.item.ItemStack.EMPTY, contract.total(),
              contract.phase, contract.progress, Math.max(0, contract.path.length - 1), contract.engaged, contract.offerte));
        }
        final List<RelaisStatePayload.Tier> tiers = new ArrayList<>();
        for (int tier = 1; tier <= Escort.MAX_TIER; tier++)
        {
            tiers.add(new RelaisStatePayload.Tier(Escort.cost(tier), Escort.swordsmen(tier), Escort.archers(tier)));
        }
        return new RelaisStatePayload(colony.getID(), colony.getName(), Contracts.relaisLevel(colony), Contracts.capacity(colony),
          TreasuryPayment.available(player, colony), notice == null ? "" : notice, partners, rows, tiers, imperial(player.server, colony));
    }

    private static RelaisStatePayload.Imperial imperial(final MinecraftServer server, final IColony colony)
    {
        final ImperialRoutes routes = ImperialRoutes.get(server);
        final List<RelaisStatePayload.Dock> docks = new ArrayList<>();
        // The reach ImperialRoutes.open studies with: the kingdom's for the south gate, an ordinary road's in a world without a city
        final int reach = RoutePlanning.porteeImperiale(server.overworld());
        for (final ImperialGate.Dock dock : ImperialGate.docks(server, colony.getCenter()))
        {
            final int state = routes.isOpen(colony.getID(), dock.pos()) ? RelaisStatePayload.Dock.OPEN
                                : ImperialRoutes.isBuilding(colony.getID(), dock.pos()) ? RelaisStatePayload.Dock.BUILDING
                                : dock.distance() > reach ? RelaisStatePayload.Dock.TOO_FAR
                                : ImperialRoutes.failed(colony.getID(), dock.pos()) ? RelaisStatePayload.Dock.FAILED : RelaisStatePayload.Dock.CLOSED;
            final long[] path = routes.pathOf(colony.getID(), dock.pos());
            if (path != null && path.length > 1 && colony.getWorld() instanceof net.minecraft.server.level.ServerLevel level)
            {
                Traversees.preparer(level, colony, BlockPos.of(path[0]));
            }
            int roads = 0;
            for (final int other : routes.colonyIds())
            {
                if (other != colony.getID() && routes.isOpen(other, dock.pos()))
                {
                    roads++;
                }
            }
            final ChantierRoute.Etat chantier = state == RelaisStatePayload.Dock.BUILDING ? ChantierRoute.etat(colony.getID(), dock.pos()) : null;
            docks.add(new RelaisStatePayload.Dock(dock.pos().asLong(), dock.distance(), state, reach, dock.porteSud(), roads, path == null ? 0 : path.length - 1,
              chantier == null ? 0 : chantier.poses(), chantier == null ? 0 : chantier.total(), chantier == null ? 0 : chantier.secondesRestantes()));
        }
        final ImperialMarket market = ImperialMarket.get(server);
        final int[] stock = new int[Crate.values().length];
        for (final Crate crate : Crate.values())
        {
            stock[crate.ordinal()] = market.stock(crate);
        }
        final List<RelaisStatePayload.Good> goods = new ArrayList<>();
        for (final net.minecraft.world.item.ItemStack good : Contracts.warehouseGoods(colony))
        {
            if (goods.size() >= RelaisStatePayload.MAX_GOODS)
            {
                break;
            }
            goods.add(new RelaisStatePayload.Good(good.copyWithCount(1), good.getCount(), fr.kodistan.interregne.cite.services.Appraisal.unit(good)));
        }
        return new RelaisStatePayload.Imperial(Config.IMPERIAL_ROAD_COST.get(), Contracts.maxImperial(), stock,
          ImperialMarket.sellCurve(), buyCurve(), Config.CARAVAN_BLOCKS_PER_SECOND.get(), ImperialRoutes.joinRefund(Config.IMPERIAL_ROAD_COST.get(), Config.IMPERIAL_ROAD_JOIN_SHARE.get()), docks, goods,
          Contracts.get(server).offreDisponible(colony.getID()));
    }

    /**
     * {baseStock, baseBuy, elasticity, minFactor, maxFactor, markup}: what the client needs to price a purchase by the road
     * exactly as {@link Contracts#prixAchatImperial} will ({@code RelaisStatePayload.Imperial.prixAchat}).
     */
    public static double[] buyCurve()
    {
        return new double[] {Config.MARKET_BASE_STOCK.get(), Config.MARKET_BUY_PRICE.get(), Config.MARKET_ELASTICITY.get(), Config.MARKET_MIN_FACTOR.get(),
          Config.MARKET_MAX_FACTOR.get(), Contracts.imperialBuyMarkup()};
    }
}
