package fr.kodistan.interregne.region;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server side of cashing a Dépôt régional's reserve: its crates (and the pillaged spoils) go to the warehouse racks,
 * as many as the racks take; the rest stays in the reserve. After a game of La récolte, a bonus is created on top: the
 * server judges the reported score (time since the game's start, a plausible maximum) and works the bonus out itself,
 * as {@link fr.kodistan.interregne.economy.mine.MineCollect} does for the mine.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class DepotCollect
{
    /**
     * A game that started: at which Dépôt, and when (wall clock, so a lagging server does not shorten it).
     */
    record Start(BlockPos depot, long millis)
    {
    }

    /**
     * What a cash did: crates that left the reserve (spoils included), crates stored in the warehouse ({@code bonus} of
     * them created by the game), the type sent when only one was (null when spoils of several types went), crates still
     * in the reserve, and why nothing or not everything was sent (null when all was).
     */
    public record Result(int base, int sent, int bonus, @Nullable Crate kind, int left, @Nullable String problem)
    {
    }

    private static final Map<UUID, Start> STARTS = new ConcurrentHashMap<>();

    public static final String ASSAULT      = "Bataille en cours : les caisses restent dans la réserve jusqu'à la fin du combat.";
    public static final String NO_WAREHOUSE = "Pas d'entrepôt : les caisses attendent dans la réserve.";
    public static final String EMPTY        = "Réserve vide.";
    public static final String EXPIRED      = "Cette partie de la récolte n'est plus valable : rejoue, ou encaisse sans jouer.";
    public static final String OTHER_DIMENSION = "Ce Dépôt est dans une autre dimension : rejoins-la pour encaisser.";

    private DepotCollect()
    {
    }

    public static String unloaded(final String colonyName)
    {
        return "L'entrepôt de " + colonyName + " est trop loin pour être chargé : reviens dans la ville pour encaisser. Les caisses attendent dans la réserve.";
    }

    public static String outside(final String colonyName)
    {
        return "Reviens dans " + colonyName + " pour récolter ou encaisser : les caisses attendent dans la réserve.";
    }

    /**
     * Whether the player stands inside the colony's territory, where cashing (and playing for a bonus) is allowed.
     */
    public static boolean inColony(final ServerPlayer player, final IColony colony)
    {
        return colony.getWorld() == player.level() && colony.isCoordInColony(player.level(), player.blockPosition());
    }

    public static void onAction(final RegionActionPayload payload, final ServerPlayer player)
    {
        final int action = payload.action();
        if (action != RegionActionPayload.COMPTOIR_GAME_START && action != RegionActionPayload.COMPTOIR_CASH && action != RegionActionPayload.COMPTOIR_CASH_BONUS)
        {
            return;
        }
        final BlockPos pos = payload.block();
        if (DepotTuning.COLLECT_REACH > 0 && player.distanceToSqr(pos.getCenter()) > (double) DepotTuning.COLLECT_REACH * DepotTuning.COLLECT_REACH)
        {
            player.sendSystemMessage(Component.literal("Approche-toi du Dépôt pour encaisser sa réserve.").withStyle(ChatFormatting.RED));
            return;
        }
        final IColony colony = DepotRegional.ownerOf(player.serverLevel(), pos);
        if (colony == null)
        {
            if (inOtherDimension(player, pos))
            {
                player.sendSystemMessage(Component.literal(OTHER_DIMENSION).withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        if (!colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS))
        {
            player.sendSystemMessage(Component.literal("Seuls les membres de " + colony.getName() + " peuvent encaisser la réserve de ce Dépôt.")
                                       .withStyle(ChatFormatting.RED));
            return;
        }
        // Cashed only from inside the colony (Duncan, 2026-12-04): its warehouse is loaded there, and nowhere else for sure
        if (!inColony(player, colony))
        {
            player.sendSystemMessage(Component.literal(outside(colony.getName())).withStyle(ChatFormatting.RED));
            DepotRegional.sendWindow(player, colony, pos);
            return;
        }
        // Refused before the start too, so the server and the greyed « Récolter » button agree
        if (!DepotTuning.CASH_DURING_ASSAULT && WarAssaults.hasAssault(colony))
        {
            player.sendSystemMessage(Component.literal(ASSAULT).withStyle(ChatFormatting.RED));
            return;
        }
        if (action == RegionActionPayload.COMPTOIR_GAME_START)
        {
            if (fr.kodistan.interregne.admin.Pause.active())
            {
                player.sendSystemMessage(Component.literal(fr.kodistan.interregne.admin.Pause.REFUS).withStyle(ChatFormatting.RED));
                return;
            }
            start(player.getUUID(), pos, Util.getMillis());
            return;
        }
        int percent = 0;
        if (action == RegionActionPayload.COMPTOIR_CASH_BONUS)
        {
            percent = judge(player.getUUID(), pos, Util.getMillis(), payload.amount(), payload.crate());
            if (percent < 0)
            {
                player.sendSystemMessage(Component.literal(EXPIRED).withStyle(ChatFormatting.RED));
                DepotRegional.sendWindow(player, colony, pos);
                return;
            }
        }
        final RegionData data = RegionData.get(player.server);
        final Crate crate = data.regionOf(colony);
        final Result result = cash(data.comptoir(colony), crate, CrateStores.sink(colony), percent, colony.getName());
        if (result.base() > 0 || result.sent() > 0)
        {
            data.touch();
            if (action == RegionActionPayload.COMPTOIR_CASH_BONUS)
            {
                // One cash per game; a cash refused for the warehouse or the assault keeps the game for a later try
                STARTS.remove(player.getUUID());
            }
            final String crates = result.kind() != null ? result.kind().count(result.sent()) : result.sent() + (result.sent() > 1 ? " caisses" : " caisse");
            player.sendSystemMessage(Component.literal(crates + (result.sent() > 1 ? " envoyées" : " envoyée") + " à l'entrepôt"
                                                         + (result.bonus() > 0 ? " (dont " + result.bonus() + " de bonus de la récolte)" : "") + ".")
                                       .withStyle(ChatFormatting.GOLD));
            player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 0.9F);
            if (result.sent() > 0)
            {
                Tutorial.onRecolte(colony, player, action == RegionActionPayload.COMPTOIR_CASH_BONUS);
            }
        }
        if (result.problem() != null)
        {
            player.sendSystemMessage(Component.literal(result.problem()).withStyle(result.sent() > 0 ? ChatFormatting.GOLD : ChatFormatting.RED));
        }
        DepotRegional.sendWindow(player, colony, pos);
    }

    /**
     * Cash the reserve, then the spoils type by type, with {@code percent} bonus. Stores first and counts what the
     * warehouse really took ({@link DepotReserve#settle}); spoils carry no fractions. Package-visible for the GameTests,
     * which give a fake warehouse.
     */
    static Result cash(final RegionData.Comptoir comptoir, @Nullable final Crate crate, final CrateSink sink, final int percent, final String colonyName)
    {
        final int before = comptoir.stock + comptoir.spoilTotal();
        if (before <= 0)
        {
            return new Result(0, 0, 0, null, 0, EMPTY);
        }
        switch (sink.reach())
        {
            case NONE ->
            {
                return new Result(0, 0, 0, null, before, NO_WAREHOUSE);
            }
            case UNLOADED ->
            {
                return new Result(0, 0, 0, null, before, unloaded(colonyName));
            }
            default ->
            {
            }
        }
        int base = 0;
        int sent = 0;
        int bonus = 0;
        Crate kind = null;
        boolean mixed = false;
        if (crate != null && comptoir.stock > 0)
        {
            final DepotReserve.Cash done = store(sink, crate, comptoir.stock, comptoir.carryMilli, percent);
            comptoir.stock -= done.base();
            comptoir.carryMilli = done.carry();
            base += done.base();
            sent += done.sent();
            bonus += done.bonus();
            if (done.sent() > 0)
            {
                kind = crate;
            }
        }
        final Crate[] types = Crate.values();
        for (int i = 0; i < comptoir.spoils.length && i < types.length; i++)
        {
            if (comptoir.spoils[i] > 0)
            {
                final DepotReserve.Cash done = store(sink, types[i], comptoir.spoils[i], 0, percent);
                comptoir.spoils[i] -= done.base();
                base += done.base();
                sent += done.sent();
                bonus += done.bonus();
                if (done.sent() > 0)
                {
                    mixed |= kind != null && kind != types[i];
                    kind = types[i];
                }
            }
        }
        final int left = comptoir.stock + comptoir.spoilTotal();
        final String problem = left <= 0 ? null
          : sent > 0 ? "L'entrepôt est plein : " + left + (left > 1 ? " caisses restent" : " caisse reste") + " dans la réserve."
          : "L'entrepôt est plein : les caisses attendent dans la réserve.";
        return new Result(base, sent, bonus, mixed ? null : kind, left, problem);
    }

    /**
     * Store first, then count: the plan from the racks' room, and if the warehouse took fewer, the cash fitted to what it
     * took.
     */
    private static DepotReserve.Cash store(final CrateSink sink, final Crate crate, final int stock, final int carry, final int percent)
    {
        final DepotReserve.Cash plan = DepotReserve.cash(stock, carry, percent, sink.room(crate));
        final int stored = plan.sent() > 0 ? sink.store(crate, plan.sent()) : 0;
        if (stored == plan.sent())
        {
            return plan;
        }
        InterregneMod.LOGGER.debug("Dépôt: warehouse took {} {} of {} planned", stored, crate.id(), plan.sent());
        return DepotReserve.settle(stock, carry, percent, stored);
    }

    /** The Dépôt moved during a game: the game goes on at its new place. */
    public static void transferer(final BlockPos before, final BlockPos after)
    {
        STARTS.replaceAll((player, start) -> start.depot().equals(before) ? new Start(after.immutable(), start.millis()) : start);
    }

    /**
     * Record that this player started a game at this Dépôt.
     */
    static void start(final UUID player, final BlockPos depot, final long millis)
    {
        STARTS.put(player, new Start(depot.immutable(), millis));
    }

    /**
     * The bonus percent the player's game at this Dépôt is worth, or -1 to refuse it (no game started here, too short,
     * too old). A refused game is forgotten; an accepted one stays until it is cashed. Package-visible for the GameTests,
     * which give the clock.
     */
    static int judge(final UUID player, final BlockPos depot, final long nowMs, final int catches, final int missed)
    {
        final Start start = STARTS.get(player);
        final int accepted = start == null || !start.depot().equals(depot) ? -1 : DepotReserve.acceptedCatches(nowMs - start.millis(), catches, missed);
        if (accepted < 0)
        {
            STARTS.remove(player);
            return -1;
        }
        return DepotTuning.bonusPercent(accepted);
    }

    /**
     * Whether a game is recorded for this player. For the GameTests.
     */
    static boolean hasStart(final UUID player)
    {
        return STARTS.containsKey(player);
    }

    private static boolean inOtherDimension(final ServerPlayer player, final BlockPos pos)
    {
        for (final ServerLevel level : player.server.getAllLevels())
        {
            if (level != player.serverLevel() && DepotRegional.ownerOf(level, pos) != null)
            {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        STARTS.remove(event.getEntity().getUUID());
    }
}
