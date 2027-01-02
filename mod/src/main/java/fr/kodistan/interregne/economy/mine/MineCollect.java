package fr.kodistan.interregne.economy.mine;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalBank;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.MineActionPayload;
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
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server side of collecting a mine: its gold goes into the colony treasury (never the player's purse), as much as the
 * treasury has room for; the rest stays in the mine. After a game of Les filons, a bonus is created on top: the server
 * judges the reported score (time since the game's start, hits against shots, a plausible maximum) and works the bonus
 * out itself, so a cheat gains at most {@link MineTuning#BONUS_MAX}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class MineCollect
{
    /**
     * What a collect did: Couronnes paid into the treasury (bonus included), the bonus part, and why nothing or not
     * everything was (null when all was).
     */
    public record Result(long paid, long bonus, @Nullable String problem)
    {
        public Result(final long paid, @Nullable final String problem)
        {
            this(paid, 0, problem);
        }
    }

    /**
     * A game that started: at which mine, and when (wall clock, so a lagging server does not shorten it).
     */
    private record Start(BlockPos mine, long millis)
    {
    }

    private static final Map<UUID, Start> STARTS = new ConcurrentHashMap<>();

    public static final String ASSAULT = "Bataille en cours : les couronnes restent dans la mine jusqu'à la fin du combat.";

    /** The mine moved during a game of Les filons: the game goes on at its new place. */
    public static void transferer(final BlockPos before, final BlockPos after)
    {
        STARTS.replaceAll((player, start) -> start.mine().equals(before) ? new Start(after.immutable(), start.millis()) : start);
    }

    private MineCollect()
    {
    }

    public static void onAction(final MineActionPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            onAction(payload, player);
        }
    }

    /**
     * The colony with a building at this position. Collected from anywhere (no reach), so never through the claim lookup, which
     * reads the chunk: a position a million blocks away, sent by a modified client, loaded and generated it (CIT-05).
     */
    @Nullable
    private static IColony colonyWith(final Level level, final BlockPos pos)
    {
        for (final IColony colony : IColonyManager.getInstance().getColonies(level))
        {
            if (colony.getBuildingManager().getBuilding(pos) != null)
            {
                return colony;
            }
        }
        return null;
    }

    /**
     * The action of this player, without a network context: the tutorial's scenario calls it with a fake player.
     */
    public static void onAction(final MineActionPayload payload, final ServerPlayer player)
    {
        final int action = payload.action();
        if (action != MineActionPayload.COLLECT && action != MineActionPayload.GAME_START && action != MineActionPayload.COLLECT_BONUS)
        {
            return;
        }
        if (MineTuning.COLLECT_REACH > 0 && player.distanceToSqr(payload.mine().getCenter()) > (double) MineTuning.COLLECT_REACH * MineTuning.COLLECT_REACH)
        {
            player.sendSystemMessage(Component.literal("Approche-toi de la mine pour ramasser ses couronnes.").withStyle(ChatFormatting.RED));
            return;
        }
        final IColony colony = colonyWith(player.level(), payload.mine());
        if (colony == null || !(colony.getBuildingManager().getBuilding(payload.mine()) instanceof BuildingMineCouronnes mine) || mine.getBuildingLevel() < 1)
        {
            return;
        }
        if (!colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS))
        {
            player.sendSystemMessage(Component.literal("Seuls les membres de " + colony.getName() + " peuvent ramasser les couronnes de cette mine.").withStyle(ChatFormatting.RED));
            return;
        }
        if (action == MineActionPayload.GAME_START)
        {
            if (fr.kodistan.interregne.admin.Pause.active())
            {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(fr.kodistan.interregne.admin.Pause.REFUS)
                                           .withStyle(net.minecraft.ChatFormatting.RED));
                return;
            }
            STARTS.put(player.getUUID(), new Start(payload.mine().immutable(), Util.getMillis()));
            return;
        }
        if (!MineTuning.COLLECT_DURING_ASSAULT && WarAssaults.hasAssault(colony))
        {
            player.sendSystemMessage(Component.literal(ASSAULT).withStyle(ChatFormatting.RED));
            return;
        }
        int percent = 0;
        if (action == MineActionPayload.COLLECT_BONUS)
        {
            final Start start = STARTS.get(player.getUUID());
            final int hits = start == null || !start.mine().equals(payload.mine()) ? -1
              : MineStock.acceptedHits(Util.getMillis() - start.millis(), payload.hits(), payload.shots());
            if (hits < 0)
            {
                player.sendSystemMessage(Component.literal("Cette partie des filons n'est plus valable : rejoue, ou ramasse sans bonus.").withStyle(ChatFormatting.RED));
                return;
            }
            percent = MineTuning.bonusPercent(hits);
        }
        final Result result = collect(colony, mine, percent);
        if (result.paid() > 0)
        {
            if (action == MineActionPayload.COLLECT_BONUS)
            {
                // One collect per game
                STARTS.remove(player.getUUID());
            }
            final String bonus = result.bonus() > 0 ? " (dont " + Wallet.format(result.bonus()) + " de bonus des filons)" : "";
            player.sendSystemMessage(Component.literal(Wallet.couronnes(result.paid(), "versée") + bonus + " au Trésor de " + colony.getName() + ".")
              .withStyle(ChatFormatting.GOLD));
            player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 0.8F);
            if (action == MineActionPayload.COLLECT_BONUS)
            {
                Tutorial.onFilons(colony, player);
            }
        }
        if (result.problem() != null)
        {
            player.sendSystemMessage(Component.literal(result.problem()).withStyle(ChatFormatting.RED));
        }
    }

    /**
     * Pour the mine into its colony's treasury with a bonus of {@code percent}, then lay its heaps again.
     */
    public static Result collect(final IColony colony, final BuildingMineCouronnes mine, final int percent)
    {
        final Result result = pour(RegionalTreasury.get(colony.getWorld().getServer()), colony, mine, RegionalBank.of(colony) != null, percent);
        if (result.paid() > 0 && colony.getWorld() instanceof ServerLevel level)
        {
            MineProduction.showHeaps(level, mine);
        }
        return result;
    }

    /**
     * Without a bonus. Public for the GameTests.
     */
    public static Result pour(final RegionalTreasury treasury, final IColony colony, final BuildingMineCouronnes mine, final boolean bank)
    {
        return pour(treasury, colony, mine, bank, 0);
    }

    /**
     * The gold that fits into the treasury leaves the mine, plus a bonus of {@code percent} created on top, both within
     * the treasury's room ({@link MineStock#collect}); with no bank ({@link MineTuning#NEEDS_BANK}) nothing does.
     * Public for the GameTests.
     */
    public static Result pour(final RegionalTreasury treasury, final IColony colony, final BuildingMineCouronnes mine, final boolean bank, final int percent)
    {
        if (mine.stock() <= 0)
        {
            return new Result(0, "La mine n'a encore rien produit.");
        }
        if (MineTuning.NEEDS_BANK && !bank)
        {
            return new Result(0, "Il faut une Banque régionale pour y verser les couronnes de la mine : elles restent dans la mine en attendant.");
        }
        final MineStock.Collect paid = MineStock.collect(mine.stockMilli(), treasury.room(colony), percent);
        if (paid.base() <= 0)
        {
            return new Result(0, "Le Trésor est plein (" + Wallet.format(treasury.capacity(colony)) + " couronnes) : améliore la banque, ou dépense. Les couronnes restent dans la mine.");
        }
        treasury.credit(colony, paid.total());
        mine.setStockMilli(mine.stockMilli() - paid.base() * MineTuning.MILLI);
        final long left = mine.stock();
        return new Result(paid.total(), paid.bonus(), left > 0 ? "Le Trésor est plein : " + Wallet.couronnes(left, null) + " restent dans la mine." : null);
    }

    /** A game of Les filons ends with the connection, as La récolte's does: its bonus is not claimed after a log-in. */
    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        STARTS.remove(event.getEntity().getUUID());
    }
}
