package fr.kodistan.interregne.arena;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Who a gimmick may aim at, pull or strike (mod/docs/arenes-gameplay.md, 2.2): players in a game of the arena, alive,
 * out of every safe zone and inside the arena's box. The dead (a still camera at the death view) and the players on a
 * spawn balcony are never moved nor targeted.
 */
public final class ArenaTargets
{
    /** Set by the safe zones' feature; nobody is in a safe zone until then. */
    private static volatile Predicate<ServerPlayer> inSafeZone = player -> false;

    private ArenaTargets()
    {
    }

    public static void setSafeZoneTest(final Predicate<ServerPlayer> test)
    {
        inSafeZone = test;
    }

    public static boolean inSafeZone(final ServerPlayer player)
    {
        return inSafeZone.test(player);
    }

    /** Whether this player can be aimed at by the arena: in a game of it, alive, out of the safe zones, in the box. */
    public static boolean isFighter(final ServerPlayer player, final ArenaDefinition arena)
    {
        return !ArenaIncognito.is(player) && isPresent(player, arena);
    }

    /**
     * Whether what the arena offers (its currents, gates, chimneys, consoles) answers this player: a fighter, or an admin
     * hidden in it ({@link ArenaIncognito}), whom nothing aims at.
     */
    public static boolean isPresent(final ServerPlayer player, final ArenaDefinition arena)
    {
        return arena.id().equals(ArenaSessions.arenaOf(player)) && !ArenaDeath.isDead(player) && !inSafeZone(player)
          && player.level().dimension().location().equals(arena.dimension())
          && AABB.of(arena.box()).inflate(1).contains(player.position());
    }

    /** {@link #fighters} and the hidden admins: whom the arena carries. */
    public static List<ServerPlayer> present(final ServerLevel level, final ArenaDefinition arena)
    {
        final List<ServerPlayer> list = new ArrayList<>(ArenaSessions.playersIn(level.getServer(), arena.id()));
        list.removeIf(player -> !isPresent(player, arena));
        return list;
    }

    /** The players a gimmick may aim at in the arena, in no particular order. */
    public static List<ServerPlayer> fighters(final ServerLevel level, final ArenaDefinition arena)
    {
        final List<ServerPlayer> list = new ArrayList<>();
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (isFighter(player, arena))
            {
                list.add(player);
            }
        }
        return list;
    }
}
