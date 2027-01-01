package fr.kodistan.interregne.pvp;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.politics.Membership;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The ground a player is sent while he looks at his town from above. The client only knows the chunks around his body, ten of
 * them: the view stopped halfway across the town (retour S23 de Duncan). The square he is sent, as wide as ever, slides
 * towards what he looks at, just enough ({@link #centre}); {@code VueVilleMixin} gives it to the chunk tracking, which sends
 * what is new at its usual pace, as if he walked there. Nobody else's chunks change.
 */
public final class VueVille
{
    /** Chunks sent beyond the one he looks at, so that the picture is full with the camera standing back. */
    static final int MARGE = 7;
    /** How far from his town's centre the view may go, in chunks: the farthest a town may own (maxColonySize), and its edge. */
    static final int PORTEE = 22;
    /** The chunks this near to the one he looks at are loaded for him: nobody may have been there since the server started. */
    private static final int CHARGE = 6;
    /** Loaded without mobs moving: the level of a chunk whose blocks alone are ticked. */
    private static final int NIVEAU = 32;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("interregne_vue_ville", Comparator.comparingLong(ChunkPos::toLong), 60);

    private record Regard(ChunkPos sur, long quand)
    {
    }

    private static final Map<UUID, Regard> REGARDS = new HashMap<>();

    private VueVille()
    {
    }

    /** He looks at this chunk now; null once the view is closed. */
    static void regarder(final ServerPlayer player, @Nullable final ChunkPos sur)
    {
        if (sur == null || !permis(player, sur))
        {
            REGARDS.remove(player.getUUID());
            return;
        }
        REGARDS.put(player.getUUID(), new Regard(sur, player.server.overworld().getGameTime()));
        if (sur.getChessboardDistance(player.chunkPosition()) > CHARGE)
        {
            final ServerLevel level = player.serverLevel();
            for (int dx = -CHARGE; dx <= CHARGE; dx++)
            {
                for (int dz = -CHARGE; dz <= CHARGE; dz++)
                {
                    final ChunkPos pos = new ChunkPos(sur.x + dx, sur.z + dz);
                    level.getChunkSource().chunkMap.getDistanceManager().addTicket(TICKET, pos, NIVEAU, pos);
                }
            }
        }
    }

    /** Over his own town; an admin in creative, around himself too. */
    private static boolean permis(final ServerPlayer player, final ChunkPos sur)
    {
        if (player.level().dimension() != Level.OVERWORLD)
        {
            return false;
        }
        final IColony ville = Membership.colonyOf(player.server, player.getUUID());
        return ville != null && sur.getChessboardDistance(new ChunkPos(ville.getCenter())) <= PORTEE
                 || player.isCreative() && sur.getChessboardDistance(player.chunkPosition()) <= PORTEE;
    }

    /** The middle of the square of chunks this player is sent. */
    public static ChunkPos centre(final ServerPlayer player, final ChunkPos corps, final int distance)
    {
        final Regard regard = REGARDS.isEmpty() ? null : REGARDS.get(player.getUUID());
        if (regard == null || player.level().dimension() != Level.OVERWORLD
              || player.server.overworld().getGameTime() - regard.quand() > VueAerienne.SILENCE)
        {
            return corps;
        }
        return centre(corps, regard.sur(), distance);
    }

    /** From his body towards what he looks at, no farther than it takes for {@link #MARGE} chunks beyond it. */
    static ChunkPos centre(final ChunkPos corps, final ChunkPos sur, final int distance)
    {
        final int libre = Math.max(0, distance - MARGE);
        return new ChunkPos(corps.x + reste(sur.x - corps.x, libre), corps.z + reste(sur.z - corps.z, libre));
    }

    private static int reste(final int ecart, final int libre)
    {
        return Integer.signum(ecart) * Math.max(0, Math.abs(ecart) - libre);
    }

    static void oublier(final UUID player)
    {
        REGARDS.remove(player);
    }

    static void vider()
    {
        REGARDS.clear();
    }
}
