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
 * The master archer's server side: his window (the board, the fee, the bonus), and the paid start of a game. The vendor
 * must be there and within reach, the player standing on the pas de tir: see {@link ArcheryGame#start}.
 */
public final class ArcheryService
{
    public static final String VENDOR = "maitre_archer";

    private ArcheryService()
    {
    }

    public static void onAction(final ArcheryActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        final Entity entity = player.serverLevel().getEntity(payload.entity());
        if (!(entity instanceof ShopkeeperEntity vendor) || !vendor.isAlive() || !VENDOR.equals(vendor.vendor()) || player.distanceToSqr(vendor) > ShopService.REACH_SQ)
        {
            return;
        }
        switch (payload.action())
        {
            case ArcheryActionPayload.START ->
            {
                final ArcheryGame.Start start = ArcheryGame.start(player);
                open(player, vendor, start.notice(), start.ok());
            }
            case ArcheryActionPayload.SHOP -> ShopService.open(player, vendor, null, true);
            default -> open(player, vendor, null, true);
        }
    }

    /** Lines of the master archer's shop (bows, arrows), 0 when he has no catalogue. */
    private static int shopCount()
    {
        final ShopCatalog catalog = ShopCatalogs.get(VENDOR);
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
          ArcheryGame.FEE, ArcheryScores.PRIME_PER_POINT, busy, notice == null ? "" : notice, ok, shopCount()));
    }
}
