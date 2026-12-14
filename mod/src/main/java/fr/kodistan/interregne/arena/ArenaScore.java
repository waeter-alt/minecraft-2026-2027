package fr.kodistan.interregne.arena;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The arena score (mod/docs/mode-pvp.md, 3.8), pure logic: kills, first blood, multi-kills, series, shutdowns, the
 * anti-farm rules, and the Influence each kill is worth. Time is in server ticks. It knows nothing of Minecraft: the
 * caller says who killed whom, when, and whether the pair shares an address; {@link ArenaScoring} pays the Influence.
 * <p>
 * A kill that is not paid (same victim again too soon, idle victim, same address) is still shown and counted as a kill,
 * but feeds neither the multi-kill, nor the series, nor first blood, and pays nothing.
 */
public final class ArenaScore
{
    /** Influence per event, from the config. */
    public record Amounts(int kill, int firstBlood, int doubleKill, int tripleKill, int quadraKill, int pentaKill, int streak,
      int shutdown, int reinforcement, int objective)
    {
    }

    public record Settings(int multiKillTicks, int sameVictimTicks, int afkTicks, Amounts amounts)
    {
    }

    /** Why a kill pays nothing. */
    public enum Unpaid
    {
        SAME_VICTIM, IDLE_VICTIM, SAME_ADDRESS
    }

    /**
     * What a kill was worth.
     *
     * @param multiKill 0, or 2 to 6 (double to sextuple, which also stands for anything above; 6 pays like 5)
     * @param streak    the killer's kills in a row after this one, 0 when the kill did not count for it
     */
    public record Result(@Nullable Unpaid unpaid, boolean reinforcement, boolean firstBlood, int multiKill, int streak, boolean shutdown,
      int influence)
    {
        public boolean paid()
        {
            return unpaid == null;
        }

        /** The series tiers start at 3 kills in a row. */
        public boolean inStreak()
        {
            return streak >= STREAK_FROM;
        }

        /** What the Influence was for, readable in the log and in the Influence history. */
        public String describe()
        {
            final List<String> parts = new ArrayList<>();
            parts.add(reinforcement ? "kill par renfort" : "kill");
            if (firstBlood)
            {
                parts.add("première goutte de sang");
            }
            if (multiKill >= 2)
            {
                parts.add(switch (multiKill)
                {
                    case 2 -> "double kill";
                    case 3 -> "triple kill";
                    case 4 -> "quadra kill";
                    case 5 -> "penta kill";
                    default -> "sextuple kill";
                });
            }
            if (inStreak())
            {
                parts.add("série de " + streak);
            }
            if (shutdown)
            {
                parts.add("interruption");
            }
            return String.join(", ", parts);
        }
    }

    /** A player's session score. */
    public record Stats(int kills, int deaths, int bestStreak, long influence)
    {
    }

    public static final int STREAK_FROM = 3;
    private static final Stats NONE = new Stats(0, 0, 0, 0);

    private static final class Player
    {
        int kills;
        int deaths;
        int bestStreak;
        long influence;
        int streak;
        /** Paid kills in a row less than multiKillTicks apart, on distinct victims. */
        int chain;
        int lastKill;
        final Set<UUID> chainVictims = new HashSet<>();
        @Nullable
        Integer lastActive;

        void resetRun()
        {
            streak = 0;
            chain = 0;
            chainVictims.clear();
        }
    }

    private record Pair(UUID killer, UUID victim)
    {
    }

    private final Map<UUID, Player> players = new HashMap<>();
    /** When each killer last got a paid kill on each victim. Kept across exits, or leaving and coming back would dodge the rule. */
    private final Map<Pair, Integer> lastPaid = new HashMap<>();
    private boolean firstBloodTaken;

    private Player player(final UUID id)
    {
        return players.computeIfAbsent(id, uuid -> new Player());
    }

    /** The player moved or acted: not idle. */
    public void active(final UUID player, final int now)
    {
        player(player).lastActive = now;
    }

    /** A new opening of the arena: first blood is up for grabs again, and no one holds a grudge from the day before. */
    public void newOpening()
    {
        firstBloodTaken = false;
        lastPaid.clear();
    }

    /**
     * {@code killer} killed {@code victim}.
     *
     * @param reinforcement the killing blow came from a reinforcement soldier of the killer: reduced rate, no multi-kill
     * @param sameAddress   both accounts connect from the same IP address
     */
    public Result kill(final UUID killer, final UUID victim, final int now, final boolean reinforcement, final boolean sameAddress,
      final Settings settings)
    {
        final Player by = player(killer);
        final Player dead = player(victim);
        final int victimStreak = dead.streak;
        final Amounts amounts = settings.amounts();
        by.kills++;
        dead.deaths++;
        dead.resetRun();

        final Pair pair = new Pair(killer, victim);
        lastPaid.values().removeIf(at -> now - at >= settings.sameVictimTicks());
        final Integer last = lastPaid.get(pair);
        final Unpaid unpaid;
        if (sameAddress)
        {
            unpaid = Unpaid.SAME_ADDRESS;
        }
        else if (last != null)
        {
            unpaid = Unpaid.SAME_VICTIM;
        }
        else if (dead.lastActive != null && now - dead.lastActive >= settings.afkTicks())
        {
            unpaid = Unpaid.IDLE_VICTIM;
        }
        else
        {
            unpaid = null;
        }
        if (unpaid != null)
        {
            return new Result(unpaid, reinforcement, false, 0, 0, false, 0);
        }
        lastPaid.put(pair, now);

        if (reinforcement)
        {
            by.influence += amounts.reinforcement();
            return new Result(null, true, false, 0, 0, false, amounts.reinforcement());
        }
        int influence = amounts.kill();
        final boolean firstBlood = !firstBloodTaken;
        if (firstBlood)
        {
            firstBloodTaken = true;
            influence += amounts.firstBlood();
        }
        if (by.chain > 0 && now - by.lastKill < settings.multiKillTicks() && !by.chainVictims.contains(victim))
        {
            by.chain++;
        }
        else
        {
            by.chain = 1;
            by.chainVictims.clear();
        }
        by.chainVictims.add(victim);
        by.lastKill = now;
        final int multiKill = by.chain >= 2 ? Math.min(by.chain, 6) : 0;
        influence += switch (multiKill)
        {
            case 2 -> amounts.doubleKill();
            case 3 -> amounts.tripleKill();
            case 4 -> amounts.quadraKill();
            case 5, 6 -> amounts.pentaKill();
            default -> 0;
        };
        by.streak++;
        by.bestStreak = Math.max(by.bestStreak, by.streak);
        if (by.streak >= STREAK_FROM)
        {
            influence += amounts.streak();
        }
        final boolean shutdown = victimStreak >= STREAK_FROM;
        if (shutdown)
        {
            influence += amounts.shutdown();
        }
        by.influence += influence;
        return new Result(null, false, firstBlood, multiKill, by.streak, shutdown, influence);
    }

    /** A death nobody gets credit for: the series stops, nobody gains. */
    public void death(final UUID victim)
    {
        final Player dead = player(victim);
        dead.deaths++;
        dead.resetRun();
    }

    /**
     * An arena objective completed (the gimmicks of lots 5 to 8 call this).
     *
     * @param points the Influence it is worth, zero or less for the default amount
     * @return the Influence earned
     */
    public int objective(final UUID player, final String id, final int points, final Settings settings)
    {
        final int earned = points > 0 ? points : settings.amounts().objective();
        player(player).influence += earned;
        return earned;
    }

    /** Why an objective pays nothing. */
    public enum ObjectiveUnpaid
    {
        /** The player who completed it is idle. */
        IDLE,
        /** No active player of another colony in the arena: nobody to take it from. */
        NO_OPPONENT
    }

    /**
     * Whether an objective completed now would pay, with the guards the kills already have: the player is not idle,
     * and (with {@code needsOpponent}) an active player of another colony is in the arena.
     *
     * @param opponents the players of other colonies in the arena, alive or dead, the caller's choice of who counts
     * @return null when it pays, the reason otherwise
     */
    @Nullable
    public ObjectiveUnpaid objectiveUnpaid(final UUID player, final int now, final Collection<UUID> opponents, final boolean needsOpponent,
      final Settings settings)
    {
        if (idle(player, now, settings))
        {
            return ObjectiveUnpaid.IDLE;
        }
        if (needsOpponent && opponents.stream().allMatch(opponent -> idle(opponent, now, settings)))
        {
            return ObjectiveUnpaid.NO_OPPONENT;
        }
        return null;
    }

    /**
     * An arena objective completed, with the guards of {@link #objectiveUnpaid}: pays nothing (0) when one holds.
     *
     * @param points the Influence it is worth, zero or less for the default amount
     * @return the Influence earned
     */
    public int objective(final UUID player, final String id, final int points, final int now, final Collection<UUID> opponents,
      final boolean needsOpponent, final Settings settings)
    {
        if (objectiveUnpaid(player, now, opponents, needsOpponent, settings) != null)
        {
            return 0;
        }
        return objective(player, id, points, settings);
    }

    /** Idle like a victim of a kill is: seen active once, and not since {@code afkTicks}. Never seen counts as active. */
    private boolean idle(final UUID player, final int now, final Settings settings)
    {
        final Player p = players.get(player);
        return p != null && p.lastActive != null && now - p.lastActive >= settings.afkTicks();
    }

    /** The kills in a row of a player right now, whatever the last kill paid. */
    public int streak(final UUID player)
    {
        return player(player).streak;
    }

    public Stats stats(final UUID player)
    {
        final Player p = players.get(player);
        return p == null ? NONE : new Stats(p.kills, p.deaths, p.bestStreak, p.influence);
    }

    /** Out of the arena: the session ends. */
    public void forget(final UUID player)
    {
        players.remove(player);
    }

    public void clear()
    {
        players.clear();
        lastPaid.clear();
        firstBloodTaken = false;
    }
}
