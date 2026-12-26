package fr.kodistan.interregne.arena;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One vanilla team per camp, for arena players only (mod/docs/mode-pvp.md, 3.7): {@code arene_c<colony>}, or
 * {@code arene_j<8 first characters of the UUID>} for a player without a colony, alone in it. Every arena player is in a
 * team: Spell Engine only reads vanilla teams when both entities have one, and otherwise applies its player_relations,
 * where players are FRIENDLY (area spells miss them, an enemy's area heal heals them). Friendly fire off: arrows, Better
 * Combat and Spell Engine already spare a teammate. The player's own team is in the stash and given back at the exit.
 */
public final class ArenaTeams
{
    static final String PREFIX = "arene_";
    /** The dead of every camp, waiting for their respawn: never collide, never seen. */
    public static final String DEAD = PREFIX + "morts";
    /** The admins no one sees ({@link ArenaIncognito}). */
    static final String HIDDEN = PREFIX + "regie";

    private ArenaTeams()
    {
    }

    public static String campOf(final ServerPlayer player)
    {
        final Integer colony = ArenaCamps.colonyOf(player);
        return colony != null ? PREFIX + "c" + colony : PREFIX + "j" + player.getUUID().toString().substring(0, 8);
    }

    /** Into the player's camp team, created on first use. */
    static void joinCamp(final ServerPlayer player)
    {
        join(player, team(player.server, campOf(player), false));
    }

    /** An admin hidden in an arena: no name over the head, pushed by nobody, of nobody's camp. */
    static void joinHidden(final ServerPlayer player)
    {
        join(player, team(player.server, HIDDEN, true));
    }

    static void joinDead(final ServerPlayer player)
    {
        join(player, team(player.server, DEAD, true));
    }

    private static void join(final ServerPlayer player, final PlayerTeam team)
    {
        if (player.getTeam() != team)
        {
            player.server.getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
        }
    }

    private static PlayerTeam team(final MinecraftServer server, final String name, final boolean dead)
    {
        final ServerScoreboard scoreboard = server.getScoreboard();
        PlayerTeam team = scoreboard.getPlayerTeam(name);
        if (team == null)
        {
            team = scoreboard.addPlayerTeam(name);
            team.setAllowFriendlyFire(false);
            if (dead)
            {
                team.setCollisionRule(Team.CollisionRule.NEVER);
                team.setSeeFriendlyInvisibles(false);
                team.setNameTagVisibility(Team.Visibility.NEVER);
            }
        }
        return team;
    }

    /** Out of an arena team without a stash to give the old one back (orphan game). */
    static void leave(final ServerPlayer player)
    {
        final PlayerTeam team = player.getTeam();
        if (team != null && isArenaTeam(team.getName()))
        {
            player.server.getScoreboard().removePlayerFromTeam(player.getScoreboardName(), team);
        }
    }

    public static boolean isArenaTeam(@Nullable final String name)
    {
        return name != null && name.startsWith(PREFIX);
    }

    /** Arena teams nobody is in any more, so scoreboard.dat does not fill up with them. */
    static void pruneEmpty(final MinecraftServer server)
    {
        final ServerScoreboard scoreboard = server.getScoreboard();
        for (final PlayerTeam team : List.copyOf(scoreboard.getPlayerTeams()))
        {
            if (isArenaTeam(team.getName()) && team.getPlayers().isEmpty())
            {
                scoreboard.removePlayerTeam(team);
            }
        }
    }

    /**
     * At startup, every arena team left in scoreboard.dat by a crash: their players are offline, and get their own team
     * back from their stash at their login.
     *
     * @return how many teams were removed
     */
    static int removeAll(final MinecraftServer server)
    {
        final ServerScoreboard scoreboard = server.getScoreboard();
        int removed = 0;
        for (final PlayerTeam team : List.copyOf(scoreboard.getPlayerTeams()))
        {
            if (isArenaTeam(team.getName()))
            {
                scoreboard.removePlayerTeam(team);
                removed++;
            }
        }
        return removed;
    }
}
