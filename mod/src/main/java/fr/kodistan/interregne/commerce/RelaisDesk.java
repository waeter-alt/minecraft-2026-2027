package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.politics.Membership;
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
                notice = market == null ? "Pas d'Entrepôts de la Couronne dans ce monde : prévenez un Intendant." : ImperialRoutes.get(player.server).open(player.serverLevel(), colony, market);
            }
            case RelaisActionPayload.SELL_IMPERIAL ->
            {
                final BlockPos market = ImperialGate.find(player.server, colony, payload.contract());
                final Crate crate = payload.crate() >= 0 && payload.crate() < Crate.values().length ? Crate.values()[payload.crate()] : null;
                notice = market == null || crate == null ? "Vente invalide." : contracts.sellImperial(player, player.server, colony, market, crate, payload.quantity());
            }
            default ->
            {
            }
        }
        send(player, colony, notice);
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
            final IColony seller = IColonyManager.getInstance().getColonyByWorld(contract.seller, player.server.overworld());
            final IColony buyer = IColonyManager.getInstance().getColonyByWorld(contract.buyer, player.server.overworld());
            final Crate crate = Crate.byId(contract.crate);
            final int percent = contract.state == Contract.OFFER || contract.path.length < 2 ? 0 : (int) Math.round(100.0 * contract.progress / (contract.path.length - 1));
            rows.add(new RelaisStatePayload.Row(contract.id, contract.seller, seller == null ? "?" : seller.getName(), contract.buyer,
              contract.imperial() ? "l'Empire" : buyer == null ? "?" : buyer.getName(),
              crate == null ? 0 : crate.ordinal(), contract.quantity, contract.unitPrice, contract.state, percent, contract.escort,
              contract.state == Contract.OFFER ? Escort.headcount(contract.escort) : contract.swordsmenLeft + contract.archersLeft,
              contract.hotelVentes() && !contract.goods.isEmpty() ? contract.goods.getFirst().copyWithCount(1) : net.minecraft.world.item.ItemStack.EMPTY, contract.total()));
        }
        final List<RelaisStatePayload.Tier> tiers = new ArrayList<>();
        for (int tier = 1; tier <= Escort.MAX_TIER; tier++)
        {
            tiers.add(new RelaisStatePayload.Tier(Escort.cost(tier), Escort.swordsmen(tier), Escort.archers(tier)));
        }
        PacketDistributor.sendToPlayer(player, new RelaisStatePayload(colony.getID(), colony.getName(), Contracts.relaisLevel(colony), Contracts.capacity(colony),
          TreasuryPayment.available(player, colony), notice == null ? "" : notice, partners, rows, tiers, imperial(player.server, colony)));
    }

    private static RelaisStatePayload.Imperial imperial(final MinecraftServer server, final IColony colony)
    {
        final ImperialRoutes routes = ImperialRoutes.get(server);
        final List<RelaisStatePayload.Dock> docks = new ArrayList<>();
        for (final ImperialGate.Dock dock : ImperialGate.docks(server, colony.getCenter()))
        {
            final int state = routes.isOpen(colony.getID(), dock.pos()) ? RelaisStatePayload.Dock.OPEN
                                : ImperialRoutes.isBuilding(colony.getID(), dock.pos()) ? RelaisStatePayload.Dock.BUILDING
                                : dock.distance() > fr.kodistan.interregne.routes.RoutePlanning.MAX_DISTANCE ? RelaisStatePayload.Dock.TOO_FAR
                                : ImperialRoutes.failed(colony.getID(), dock.pos()) ? RelaisStatePayload.Dock.FAILED : RelaisStatePayload.Dock.CLOSED;
            docks.add(new RelaisStatePayload.Dock(dock.pos().asLong(), dock.distance(), state));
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
        return new RelaisStatePayload.Imperial(Config.IMPERIAL_ROAD_COST.get(), RegionalTreasury.get(server).balance(colony), Contracts.maxImperial(), stock,
          ImperialMarket.sellCurve(), docks, goods);
    }
}
