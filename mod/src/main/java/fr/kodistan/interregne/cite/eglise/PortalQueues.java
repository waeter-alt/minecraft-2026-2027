package fr.kodistan.interregne.cite.eglise;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The waiting lines of the portals, in memory (a restart empties them, which is the right thing: nobody is still
 * waiting). A player is in one line at most: signing up to another portal moves them. Pure bookkeeping, no
 * Minecraft types, so it can be tested alone; {@link PortalService} does the teleporting. Only the dungeons have a line:
 * the arena portal sends a player in at once or says why not.
 */
public final class PortalQueues
{
    /** How long a player stays in a line without the portal opening: 30 minutes. */
    public static final long EXPIRY_TICKS = 30L * 60 * 20;
    /** The longest a line can get. */
    public static final int MAX_LENGTH = 64;

    private final Map<String, LinkedHashMap<UUID, Long>> lines = new HashMap<>();

    /**
     * The line of this portal.
     */
    public static String key(final PortalDefs.Def def)
    {
        return def.id();
    }

    /**
     * Signs the player up at the end of the line of {@code portal}, leaving any other. Returns the position (1 = next),
     * 0 when the line is full, or the player's current place when already in it.
     */
    public int join(final String portal, final UUID player, final long now)
    {
        if (position(portal, player) > 0)
        {
            return position(portal, player);
        }
        if (size(portal) >= MAX_LENGTH)
        {
            return 0;
        }
        leave(player);
        final LinkedHashMap<UUID, Long> line = lines.computeIfAbsent(portal, k -> new LinkedHashMap<>());
        line.put(player, now);
        return line.size();
    }

    /**
     * Takes the player out of whichever line they are in; true when they were in one.
     */
    public boolean leave(final UUID player)
    {
        boolean was = false;
        for (final LinkedHashMap<UUID, Long> line : lines.values())
        {
            was |= line.remove(player) != null;
        }
        return was;
    }

    /**
     * The place in the line of {@code portal} (1 = next), 0 when not in it.
     */
    public int position(final String portal, final UUID player)
    {
        final LinkedHashMap<UUID, Long> line = lines.get(portal);
        if (line == null)
        {
            return 0;
        }
        int rank = 1;
        for (final UUID id : line.keySet())
        {
            if (id.equals(player))
            {
                return rank;
            }
            rank++;
        }
        return 0;
    }

    /**
     * The portal this player waits at, or null.
     */
    @Nullable
    public String waitingAt(final UUID player)
    {
        for (final Map.Entry<String, LinkedHashMap<UUID, Long>> e : lines.entrySet())
        {
            if (e.getValue().containsKey(player))
            {
                return e.getKey();
            }
        }
        return null;
    }

    /**
     * Who waits at {@code portal}, in order, without changing anything (/admin).
     */
    public List<UUID> peek(final String portal)
    {
        final LinkedHashMap<UUID, Long> line = lines.get(portal);
        return line == null ? List.of() : List.copyOf(line.keySet());
    }

    /**
     * The game time this player joined the line of {@code portal}, -1 when not in it.
     */
    public long since(final String portal, final UUID player)
    {
        final LinkedHashMap<UUID, Long> line = lines.get(portal);
        final Long at = line == null ? null : line.get(player);
        return at == null ? -1 : at;
    }

    public int size(final String portal)
    {
        final LinkedHashMap<UUID, Long> line = lines.get(portal);
        return line == null ? 0 : line.size();
    }

    /**
     * Empties the line and returns who was in it, in order.
     */
    public List<UUID> drain(final String portal)
    {
        final LinkedHashMap<UUID, Long> line = lines.remove(portal);
        return line == null ? List.of() : new ArrayList<>(line.keySet());
    }

    /**
     * Drops those who have waited longer than {@link #EXPIRY_TICKS}; returns them.
     */
    public List<UUID> expire(final long now)
    {
        final List<UUID> gone = new ArrayList<>();
        for (final LinkedHashMap<UUID, Long> line : lines.values())
        {
            line.entrySet().removeIf(e -> {
                final boolean old = now - e.getValue() >= EXPIRY_TICKS;
                if (old)
                {
                    gone.add(e.getKey());
                }
                return old;
            });
        }
        return gone;
    }

    public void clear()
    {
        lines.clear();
    }
}
