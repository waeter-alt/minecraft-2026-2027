package fr.kodistan.interregne.arena.match;

import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the match screen needs besides the state already sent: the next event, the crates, the gains, who stands in the
 * objectives, put in {@code extra} under the keys of {@link MatchKeys}
 * (docs/oneshot/arenes-combat-conception.md, 8.1).
 * <p>
 * Not written yet: signatures only, nothing is added.
 */
public final class ArenaMatchInfo
{
    private ArenaMatchInfo()
    {
    }

    /** State provider of {@code ArenaEvents}: fills this player's state. */
    public static void fill(final ServerPlayer player, final ArenaGimmickPayload.Builder builder)
    {
    }
}
