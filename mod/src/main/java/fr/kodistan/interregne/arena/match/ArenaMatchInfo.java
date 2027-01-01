package fr.kodistan.interregne.arena.match;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.arena.ArenaAirdrops;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What the match screen needs besides the state already sent: the next event, the crates, the gains, who stands in the
 * objectives, put in {@code extra} under the keys of {@link MatchKeys}
 * (docs/oneshot/arenes-combat-conception.md, 8.1).
 */
public final class ArenaMatchInfo
{
    private ArenaMatchInfo()
    {
    }

    /** State provider of {@code ArenaEvents}: fills this player's state. */
    public static void fill(final ServerPlayer player, final ArenaGimmickPayload.Builder builder)
    {
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null || !open.equals(builder.arena) ? null : Arenas.get(open);
        if (arena == null)
        {
            return;
        }
        final ServerLevel level = player.serverLevel();
        next(builder.extra, ArenaEvents.next(), ArenaEvents.clockTime(level));
        crates(builder.extra, ArenaAirdrops.crates(level.getGameTime()));

        final boolean earns = ArenaCamps.colonyOf(player) != null && !Pause.active();
        builder.extra.putInt(MatchKeys.GAIN_KILL, earns ? Config.ARENA_INFLUENCE_KILL.get() : 0);
        builder.extra.putInt(MatchKeys.GAIN_OBJECTIF, earns && ArenaScoring.objectiveUnpaid(player) == null ? objectiveGain(arena) : 0);

        final CompoundTag inside = new CompoundTag();
        for (final ArenaObjectives.Presence presence : ArenaObjectives.presence(player))
        {
            final CompoundTag tag = new CompoundTag();
            tag.putInt(MatchKeys.CAMPS, presence.sides());
            tag.putBoolean(MatchKeys.MOI, presence.mine());
            inside.put(presence.id(), tag);
        }
        builder.extra.put(MatchKeys.DEDANS, inside);
    }

    /** @param clockTime the game time {@code next} is counted from */
    static void next(final CompoundTag extra, @Nullable final ArenaEventClock.Next next, final long clockTime)
    {
        if (next == null)
        {
            return;
        }
        final CompoundTag tag = new CompoundTag();
        tag.putString(MatchKeys.ID, next.event());
        tag.putLong(MatchKeys.A, clockTime + next.ticks());
        extra.put(MatchKeys.PROCHAIN, tag);
        extra.putInt(MatchKeys.PREAVIS, next.warningTicks());
    }

    static void crates(final CompoundTag extra, final List<ArenaAirdrops.Crate> crates)
    {
        if (crates.isEmpty())
        {
            return;
        }
        final ListTag list = new ListTag();
        for (final ArenaAirdrops.Crate crate : crates)
        {
            final CompoundTag tag = new CompoundTag();
            tag.putInt(MatchKeys.X, crate.pos().getX());
            tag.putInt(MatchKeys.Y, crate.pos().getY());
            tag.putInt(MatchKeys.Z, crate.pos().getZ());
            tag.putLong(MatchKeys.A, crate.at());
            tag.putString(MatchKeys.ETAT, switch (crate.stage())
            {
                case ANNOUNCED -> MatchKeys.ANNONCE;
                case LANDED -> MatchKeys.AU_SOL;
                case OPENED -> MatchKeys.OUVERT;
            });
            list.add(tag);
        }
        extra.put(MatchKeys.COFFRES, list);
    }

    /** An arena has one objective: what its file says, else the default. */
    private static int objectiveGain(final ArenaDefinition arena)
    {
        final List<ArenaLayout.Objective> objectives = ArenaLayouts.get(arena).objectives();
        if (objectives.isEmpty())
        {
            return 0;
        }
        final int points = objectives.getFirst().points();
        return points > 0 ? points : Config.ARENA_INFLUENCE_OBJECTIVE_DEFAULT.get();
    }
}
