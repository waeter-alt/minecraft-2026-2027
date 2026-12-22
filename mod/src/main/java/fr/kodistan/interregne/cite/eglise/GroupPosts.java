package fr.kodistan.interregne.cite.eglise;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The announcements of the group board: "I am looking for a group for…". One per player (posting again replaces it),
 * each valid for {@link #LIFETIME} ticks, at most {@link #MAX_POSTS} on the board. Pure bookkeeping with no Minecraft
 * types; {@link GroupBoardData} keeps it across restarts and {@link GroupBoardService} serves it.
 */
public final class GroupPosts
{
    /** Twenty minutes. */
    public static final long LIFETIME = 20L * 60 * 20;
    public static final int  MAX_POSTS = 40;
    public static final int  MAX_NOTE  = 32;

    /**
     * @param target 0 for "any", else the arena (1…7) or dungeon (1…3) number.
     */
    public record Post(UUID player, String name, boolean dungeon, int target, String note, long posted)
    {
        public long expires()
        {
            return posted + LIFETIME;
        }
    }

    private final Map<UUID, Post> posts = new LinkedHashMap<>();

    public static int maxTarget(final boolean dungeon)
    {
        return dungeon ? PortalDefs.DUNGEONS : PortalDefs.ARENA_DAYS;
    }

    /**
     * A free note as the board accepts it: no control characters or formatting codes, one line, trimmed and cut short.
     */
    public static String sanitize(final String note)
    {
        final StringBuilder out = new StringBuilder();
        final char[] chars = note.toCharArray();
        for (int i = 0; i < chars.length; i++)
        {
            final char c = chars[i];
            if (c == (char) 167)
            {
                // A formatting code is the sign and the character after it
                i++;
            }
            else if (c >= ' ' && c != 127 && c != '"')
            {
                out.append(c);
            }
            else if (c == (char) 10 || c == (char) 9)
            {
                out.append(' ');
            }
        }
        final String text = out.toString().trim().replaceAll(" {2,}", " ");
        return text.length() > MAX_NOTE ? text.substring(0, MAX_NOTE).trim() : text;
    }

    /**
     * Puts a post on the board in place of the player's previous one. False when the board is full (and the player had
     * no post to replace) or the target is out of range.
     */
    public boolean post(final Post post, final long now)
    {
        purge(now);
        if (post.target() < 0 || post.target() > maxTarget(post.dungeon()))
        {
            return false;
        }
        if (!posts.containsKey(post.player()) && posts.size() >= MAX_POSTS)
        {
            return false;
        }
        posts.remove(post.player());
        posts.put(post.player(), post);
        return true;
    }

    public boolean withdraw(final UUID player)
    {
        return posts.remove(player) != null;
    }

    /**
     * Removes the expired ones; returns how many.
     */
    public int purge(final long now)
    {
        final int before = posts.size();
        posts.values().removeIf(p -> now >= p.expires());
        return before - posts.size();
    }

    /**
     * The live posts, newest first.
     */
    public List<Post> list(final long now)
    {
        purge(now);
        final List<Post> out = new ArrayList<>(posts.values());
        out.sort(Comparator.comparingLong(Post::posted).reversed());
        return out;
    }

    public Post of(final UUID player)
    {
        return posts.get(player);
    }

    public int size()
    {
        return posts.size();
    }
}
