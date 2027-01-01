package fr.kodistan.interregne.arena;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * No hunger in an arena (mod/docs/arenes-gameplay.md, « Arriver et revenir »). The food bar stays full and still
 * ({@code ArenaFaimMixin}: no loss, no vanilla healing), so whatever asks for it, sprint or roll, always gets it; there
 * is nothing to eat. Life comes back on its own instead: {@value #HEAL} point a second once {@value #CALM_TICKS} ticks
 * went by without a blow taken nor given. The hunger from before is in the stash ({@link ArenaStash}).
 * <p>
 * A blow taken is any damage (a fall, fire, poison too). A blow given is the one that would earn the kill
 * ({@link ArenaCombat#author}): a projectile, a spell and a soldier count for their owner.
 */
public final class ArenaFaim
{
    public static final int CALM_TICKS = 8 * 20;
    public static final int HEAL_TICKS = 20;
    public static final float HEAL = 1;

    /** Server tick of each player's last blow, taken or given; absent: none since they appeared. */
    private static final Map<UUID, Integer> LAST_BLOW = new ConcurrentHashMap<>();

    private ArenaFaim()
    {
    }

    /** From {@link ArenaCommonParts}. */
    static void register()
    {
        ArenaRuntime.addTimer((level, arena, players) -> tick(players, level.getServer().getTickCount()));
        ArenaRuntime.addCloseHook((level, arena) -> LAST_BLOW.clear());
        ArenaSessions.addDeathHook(player -> LAST_BLOW.remove(player.getUUID()));
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, ArenaFaim::onDamage);
        NeoForge.EVENT_BUS.addListener(LivingEntityUseItemEvent.Start.class, ArenaFaim::onEat);
        NeoForge.EVENT_BUS.addListener(ItemEntityPickupEvent.Pre.class, ArenaFaim::onPickup);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, ArenaFaim::onPick);
    }

    /** Whether hunger stands still for this player: true on the server for whoever is in a game. */
    public static boolean still(final Player player)
    {
        return player instanceof ServerPlayer && ArenaSessions.inGame(player);
    }

    /** Each tick of the open arena: at most one map read per player. */
    public static void tick(final List<ServerPlayer> players, final int now)
    {
        for (final ServerPlayer player : players)
        {
            if (heals(LAST_BLOW.get(player.getUUID()), now) && player.isHurt() && !ArenaDeath.isDead(player) && !ArenaIncognito.is(player))
            {
                player.heal(HEAL);
            }
        }
    }

    /** Whether a point of life comes back at this tick. */
    static boolean heals(final Integer lastBlow, final int now)
    {
        final int calm = lastBlow == null ? now : now - lastBlow - CALM_TICKS;
        return calm >= 0 && calm % HEAL_TICKS == 0;
    }

    private static void onDamage(final LivingDamageEvent.Post event)
    {
        if (event.getEntity().level().isClientSide)
        {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer victim && ArenaSessions.inGame(victim))
        {
            LAST_BLOW.put(victim.getUUID(), victim.server.getTickCount());
        }
        final ServerPlayer author = ArenaCombat.author(event.getSource());
        if (author != null && author != event.getEntity() && ArenaSessions.inGame(author))
        {
            LAST_BLOW.put(author.getUUID(), author.server.getTickCount());
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Nothing to eat

    private static boolean fasting(final Player player)
    {
        return still(player) && !ArenaIncognito.is(player);
    }

    private static boolean food(final ItemStack stack)
    {
        return stack.has(DataComponents.FOOD);
    }

    private static void onEat(final LivingEntityUseItemEvent.Start event)
    {
        if (event.getEntity() instanceof ServerPlayer player && food(event.getItem()) && fasting(player))
        {
            event.setCanceled(true);
        }
    }

    private static void onPickup(final ItemEntityPickupEvent.Pre event)
    {
        if (food(event.getItemEntity().getItem()) && fasting(event.getPlayer()))
        {
            event.setCanPickup(TriState.FALSE);
        }
    }

    /** The glow berries of the Jungle's vines, which an adventure player can pick. */
    private static void onPick(final PlayerInteractEvent.RightClickBlock event)
    {
        final BlockState state = event.getLevel().getBlockState(event.getPos());
        if (CaveVines.hasGlowBerries(state) && fasting(event.getEntity()))
        {
            event.setUseBlock(TriState.FALSE);
        }
    }
}
