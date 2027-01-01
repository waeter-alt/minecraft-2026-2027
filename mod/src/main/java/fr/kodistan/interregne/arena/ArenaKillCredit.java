package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.build.ArenaBuildLoan;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who killed whom in the arena (mod/docs/mode-pvp.md, 3.8): the player behind the deadly damage (a projectile's or a
 * spell's caster, a soldier's owner), else the last player who hit the victim less than killCreditSeconds ago (void,
 * lava, trap), else nobody. A victim who logs out that soon after a hit dies the same way. The score
 * ({@link ArenaScoring}) is fed from here. A victim is a player, or the training dummy ({@code ArenaMannequin}), which
 * dies exactly like one.
 */
public final class ArenaKillCredit
{
    /** A player's last hit on a victim, at a server tick. */
    public record Hit(UUID attacker, int tick)
    {
    }

    /** A death in the arena; no killer for a death nobody gets credit for. */
    public record Kill(@Nullable UUID killer, UUID victim, boolean logout, int tick)
    {
    }

    private static final Map<UUID, Hit> LAST_HIT = new ConcurrentHashMap<>();
    private static final Map<UUID, Kill> LAST_KILL = new ConcurrentHashMap<>();

    private ArenaKillCredit()
    {
    }

    /**
     * The rule itself.
     *
     * @param direct the player behind the deadly damage, null when none
     * @param last   the victim's last hit taken from a player, null when none
     * @return the killer, null when nobody gets credit
     */
    @Nullable
    public static UUID credit(final UUID victim, @Nullable final UUID direct, @Nullable final Hit last, final int now, final int windowTicks)
    {
        if (direct != null && !direct.equals(victim))
        {
            return direct;
        }
        if (last != null && !last.attacker().equals(victim) && now - last.tick() < windowTicks)
        {
            return last.attacker();
        }
        return null;
    }

    private static int window()
    {
        return Config.ARENA_KILL_CREDIT_SECONDS.get() * 20;
    }

    static void hit(final LivingEntity victim, final ServerPlayer attacker)
    {
        LAST_HIT.put(victim.getUUID(), new Hit(attacker.getUUID(), attacker.server.getTickCount()));
    }

    /** A death in the arena: credited, told to the arena, and the victim's last hit forgotten. */
    static Kill onDeath(final LivingEntity victim, final DamageSource source)
    {
        final ServerLevel level = (ServerLevel) victim.level();
        final ServerPlayer direct = ArenaCombat.author(source);
        // An arrow still flying when its archer left: no kill for someone out of the game
        final UUID author = direct == null || !ArenaCamps.hasSession(direct) ? null : direct.getUUID();
        final UUID killer = credit(victim.getUUID(), author, stillInGame(level, LAST_HIT.remove(victim.getUUID())),
          level.getServer().getTickCount(), window());
        return record(victim, killer, false, killer != null && killer.equals(author) && ArenaScoring.byReinforcement(source));
    }

    /** A victim who logs out right after a hit dies for whoever hit them; otherwise nothing happens. */
    static void onLogout(final ServerPlayer victim)
    {
        final UUID killer = credit(victim.getUUID(), null, stillInGame(victim.serverLevel(), LAST_HIT.remove(victim.getUUID())), victim.server.getTickCount(), window());
        if (killer != null)
        {
            record(victim, killer, true, false);
        }
    }

    /** The hit, when its attacker is still in an arena game; the attacker's exit purges it already, this is the safety net. */
    @Nullable
    private static Hit stillInGame(final ServerLevel level, @Nullable final Hit hit)
    {
        if (hit == null)
        {
            return null;
        }
        final ServerPlayer attacker = level.getServer().getPlayerList().getPlayer(hit.attacker());
        return attacker != null && ArenaCamps.hasSession(attacker) ? hit : null;
    }

    private static Kill record(final LivingEntity victim, @Nullable final UUID killer, final boolean logout, final boolean reinforcement)
    {
        final ServerLevel level = (ServerLevel) victim.level();
        final Kill kill = new Kill(killer, victim.getUUID(), logout, level.getServer().getTickCount());
        LAST_KILL.put(victim.getUUID(), kill);
        final ServerPlayer by = killer == null ? null : level.getServer().getPlayerList().getPlayer(killer);
        final String victimName = ArenaScoring.nameOf(victim);
        final String line = killer == null ? "☠ " + victimName + " est tombé"
          : "⚔ " + (by != null ? by.getGameProfile().getName() : "?") + " a éliminé " + victimName + (logout ? " (déconnexion)" : "");
        InterregneMod.LOGGER.info("Arène : {}", line);
        ArenaScoring.onDeath(victim, by, reinforcement);
        if (by != null && !reinforcement)
        {
            ArenaBuildLoan.onKill(by);
        }
        // The fighters read it in the feed of their HUD; who only watches has no such HUD
        final Component message = Component.literal(line).withStyle(ChatFormatting.GRAY);
        for (final ServerPlayer player : level.players())
        {
            if (!ArenaCamps.hasSession(player))
            {
                player.sendSystemMessage(message);
            }
        }
        return kill;
    }

    /** The victim's last death in the arena, for the score and the GameTests. */
    @Nullable
    public static Kill lastKill(final UUID victim)
    {
        return LAST_KILL.get(victim);
    }

    /** Out of the arena: hits taken there no longer count, nor hits given (a player who left kills nobody). */
    static void forget(final UUID player)
    {
        LAST_HIT.remove(player);
        LAST_HIT.values().removeIf(hit -> hit.attacker().equals(player));
    }

    static void clear()
    {
        LAST_HIT.clear();
        LAST_KILL.clear();
    }
}
