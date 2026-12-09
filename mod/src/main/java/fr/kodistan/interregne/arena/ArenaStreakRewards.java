package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Rewards of a series (mod/docs/arenes-gameplay.md, 5, item 5): at 3, 5 and 7 kills in a row (config
 * {@code streakRewards}) an instant boost for the killer alone, never a big bonus and never Influence: Haste for 8 s,
 * full ammunition (or every cooldown cleared for a melee kit), a full heal with full ammunition. A small banner and a
 * rising sound tell the player.
 */
public final class ArenaStreakRewards
{
    public static final String HASTE = "hate";
    public static final String FULL = "plein";
    public static final String HEAL = "soin";
    /** The Fx channel of the common items, and its kinds: {@code serie_<reward>}, {@code eclat}. */
    public static final String FX = "commun";

    public static final SoundEvent SOUND = ArenaSounds.of("arene.serie.recompense");
    /** Speed II: what a small Haste does, for the 8 s of a reward. */
    static final int HASTE_TICKS = 8 * 20;
    private static final int BANNER_TICKS = 50;

    private static String parsedFrom = "";
    private static Map<Integer, String> parsed = Map.of();

    private ArenaStreakRewards()
    {
    }

    /** From {@link ArenaCommonParts}. */
    static void register()
    {
        ArenaScoring.addKillListener((victim, killer, result) -> {
            if (killer != null && result != null && killer != victim)
            {
                reward(killer, result);
            }
        });
    }

    /**
     * The reward of a credited kill. Only a kill that moved the series up earns one: an unpaid kill or a reinforcement
     * kill leaves the series where it was, and paying its step again would be a free heal on every repeat kill.
     */
    @Nullable
    public static String reward(final ServerPlayer killer, final ArenaScore.Result result)
    {
        if (!result.paid() || result.reinforcement() || result.streak() <= 0)
        {
            return null;
        }
        return reward(killer, result.streak());
    }

    /** The rewards of the config, by series. A broken entry is skipped with one line in the log. */
    static synchronized Map<Integer, String> rewards()
    {
        final String text = Config.ARENA_STREAK_REWARDS.get();
        if (!text.equals(parsedFrom))
        {
            parsedFrom = text;
            parsed = parse(text);
        }
        return parsed;
    }

    static Map<Integer, String> parse(final String text)
    {
        final Map<Integer, String> rewards = new LinkedHashMap<>();
        for (final String part : text.split(","))
        {
            final String entry = part.trim();
            if (entry.isEmpty())
            {
                continue;
            }
            final int colon = entry.indexOf(':');
            try
            {
                final int streak = Integer.parseInt(entry.substring(0, colon).trim());
                final String reward = entry.substring(colon + 1).trim().toLowerCase(Locale.ROOT);
                if (streak > 0 && (reward.equals(HASTE) || reward.equals(FULL) || reward.equals(HEAL)))
                {
                    rewards.put(streak, reward);
                    continue;
                }
            }
            catch (final RuntimeException ignored)
            {
                // Logged below
            }
            InterregneMod.LOGGER.error("Arène : récompense de série illisible dans streakRewards : « {} » (attendu : 3:hate, 5:plein, 7:soin)", entry);
        }
        return Map.copyOf(rewards);
    }

    /**
     * The reward of exactly this series, given now.
     *
     * @return the reward given, null when this series has none (or the player is dead or out of the game)
     */
    @Nullable
    public static String reward(final ServerPlayer player, final int streak)
    {
        final String reward = rewards().get(streak);
        if (reward == null || !ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            return null;
        }
        apply(player, reward);
        player.playNotifySound(SOUND, SoundSource.MASTER, 1F, 0.9F + 0.1F * Math.min(streak, 10) / 2F);
        PacketDistributor.sendToPlayer(player, ArenaFxPayload.at(FX, "serie_" + reward, player.position(), 0xFFC940, BANNER_TICKS, streak));
        InterregneMod.LOGGER.info("Arène : série de {} pour {} : {}", streak, player.getGameProfile().getName(), reward);
        return reward;
    }

    static void apply(final ServerPlayer player, final String reward)
    {
        switch (reward)
        {
            case HASTE -> player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, HASTE_TICKS, 1, false, true, true));
            case FULL -> refill(player);
            case HEAL ->
            {
                player.setHealth(player.getMaxHealth());
                refill(player);
            }
            default ->
            {
            }
        }
    }

    /**
     * Full ammunition for the player's kit, up to its cap, or every cooldown cleared for a melee kit (the Frenzy and the
     * series rewards).
     *
     * @return whether something changed
     */
    public static boolean refill(final ServerPlayer player)
    {
        final ArenaKit kit = ArenaLoadout.current(player);
        if (kit.recharge())
        {
            return ArenaCooldowns.reduce(player, 1.0) > 0;
        }
        if (kit.ammo() == null)
        {
            return false;
        }
        int missing = kit.ammo().cap() - ArenaLoadout.ammo(player, kit);
        if (missing <= 0)
        {
            return false;
        }
        final Item item = ArenaKits.ammoItem(kit);
        final Inventory inventory = player.getInventory();
        while (missing > 0)
        {
            final ItemStack stack = ArenaKits.ammo(kit, Math.min(missing, item.getDefaultMaxStackSize()));
            if (stack.isEmpty())
            {
                break;
            }
            final int size = stack.getCount();
            inventory.add(stack);
            missing -= size - stack.getCount();
            if (!stack.isEmpty())
            {
                // A full bag: what did not fit is not given, never dropped
                break;
            }
        }
        player.inventoryMenu.broadcastChanges();
        ArenaHud.push(player);
        return true;
    }
}
