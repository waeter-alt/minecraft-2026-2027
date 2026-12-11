package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopService;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The range's server side: the window of the shooting master (who runs the games) and of the master archer (who sells the
 * equipment, and keeps his own "Jouer" button until Duncan decides otherwise), the paid start of a game at the pas de tir
 * nearest to the vendor ({@link ArcheryGame#start}), and the shooter giving up.
 */
public final class ArcheryService
{
    /** The master archer: his shop, and the same window as the shooting master's. */
    public static final String VENDOR = "maitre_archer";
    /** The shooting master, at his counter facing the door: he runs the games. */
    public static final String MASTER = "maitre_du_tir";

    private ArcheryService()
    {
    }

    public static boolean runsGames(final String vendor)
    {
        return VENDOR.equals(vendor) || MASTER.equals(vendor);
    }

    public static void onAction(final ArcheryActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        if (payload.action() == ArcheryActionPayload.QUIT)
        {
            ArcheryGame.quit(player);
            return;
        }
        final Entity entity = player.serverLevel().getEntity(payload.entity());
        if (!(entity instanceof ShopkeeperEntity vendor) || !vendor.isAlive() || !runsGames(vendor.vendor()) || player.distanceToSqr(vendor) > ShopService.REACH_SQ)
        {
            return;
        }
        switch (payload.action())
        {
            case ArcheryActionPayload.START ->
            {
                final ArcheryGame.Start start = ArcheryGame.start(player, ArcheryRange.find(player.serverLevel(), vendor.blockPosition()));
                if (start.ok())
                {
                    // The player is on the pas de tir now: the window would hide the lane
                    player.closeContainer();
                    player.displayClientMessage(net.minecraft.network.chat.Component.literal(start.notice()), false);
                    return;
                }
                open(player, vendor, start.notice(), false);
            }
            case ArcheryActionPayload.SHOP ->
            {
                if (shopCount(vendor.vendor()) > 0)
                {
                    ShopService.open(player, vendor, null, true);
                }
            }
            default -> open(player, vendor, null, true);
        }
    }

    /** Lines of the vendor's shop (bows, arrows), 0 when he has no catalogue. */
    private static int shopCount(final String vendor)
    {
        final ShopCatalog catalog = ShopCatalogs.get(vendor);
        return catalog == null ? 0 : catalog.offers().size();
    }

    /**
     * The window: board, own best, fee, whether the range is busy.
     */
    public static void open(final ServerPlayer player, final ShopkeeperEntity vendor, @Nullable final String notice, final boolean ok)
    {
        final ServerLevel level = player.serverLevel();
        final ArcheryScores scores = ArcheryScores.get(player.server);
        final List<ArcheryStatePayload.Row> rows = new ArrayList<>();
        for (final ArcheryScores.Entry e : scores.top(ArcheryScores.BOARD))
        {
            rows.add(new ArcheryStatePayload.Row(e.name(), e.score()));
        }
        final ArcheryRange range = ArcheryRange.find(level, vendor.blockPosition());
        final boolean busy = range != null && ArcheryGame.busy(level, range);
        PacketDistributor.sendToPlayer(player, new ArcheryStatePayload(vendor.getId(), vendor.getName().getString(), rows, scores.bestOf(player.getUUID()), scores.record(),
          ArcheryGame.FEE, ArcheryScores.PRIME_PER_POINT, busy, notice == null ? "" : notice, ok, shopCount(vendor.vendor())));
    }
}
