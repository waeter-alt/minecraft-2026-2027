package fr.kodistan.interregne.cite.eglise;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/**
 * The group board's announcements, saved with the world so a restart does not wipe them. One board for the whole
 * server: every tableau block shows the same list.
 */
public final class GroupBoardData extends SavedData
{
    private static final String NAME = "interregne_cite_tableau_groupes";

    private final GroupPosts posts = new GroupPosts();

    public static GroupBoardData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(GroupBoardData::new, GroupBoardData::load, null), NAME);
    }

    public GroupPosts posts()
    {
        return posts;
    }

    private static GroupBoardData load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final GroupBoardData data = new GroupBoardData();
        final ListTag list = tag.getList("posts", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++)
        {
            final CompoundTag p = list.getCompound(i);
            if (!p.hasUUID("player"))
            {
                continue;
            }
            // Out-of-range or overlong data from an edited save is simply refused by post()
            data.posts.post(new GroupPosts.Post(p.getUUID("player"), p.getString("name"), p.getBoolean("dungeon"), p.getInt("target"),
              GroupPosts.sanitize(p.getString("note")), p.getLong("posted")), p.getLong("posted"));
        }
        return data;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final GroupPosts.Post post : posts.list(Long.MIN_VALUE / 2))
        {
            final CompoundTag p = new CompoundTag();
            p.putUUID("player", post.player());
            p.putString("name", post.name());
            p.putBoolean("dungeon", post.dungeon());
            p.putInt("target", post.target());
            p.putString("note", post.note());
            p.putLong("posted", post.posted());
            list.add(p);
        }
        tag.put("posts", list);
        return tag;
    }

    /**
     * Whether this player has a live post (for the screen's "mine" marker).
     */
    public boolean has(final UUID player)
    {
        return posts.of(player) != null;
    }
}
