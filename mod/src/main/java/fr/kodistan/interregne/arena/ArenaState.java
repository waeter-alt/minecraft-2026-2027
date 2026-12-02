package fr.kodistan.interregne.arena;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * What the arenas keep across restarts (interregne_arenes): the admins' forcing, and the version of each arena last
 * placed.
 */
public final class ArenaState extends SavedData
{
    private static final String NAME = "interregne_arenes";

    /** One placement of an arena: its file version and when (epoch milliseconds). */
    public record Placed(int version, long at)
    {
    }

    private ArenaRotation.Forcing forcing = ArenaRotation.Forcing.AUTO;
    private final Map<String, Placed> placed = new HashMap<>();

    public static ArenaState get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ArenaState::new, ArenaState::load, null), NAME);
    }

    public ArenaRotation.Forcing forcing()
    {
        return forcing;
    }

    public void setForcing(final ArenaRotation.Forcing forcing)
    {
        this.forcing = forcing;
        setDirty();
    }

    @Nullable
    public Placed placed(final String arena)
    {
        return placed.get(arena);
    }

    public void markPlaced(final String arena, final int version, final long at)
    {
        placed.put(arena, new Placed(version, at));
        setDirty();
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        tag.putString("mode", forcing.mode().name());
        if (forcing.arena() != null)
        {
            tag.putString("arena", forcing.arena());
        }
        final CompoundTag versions = new CompoundTag();
        placed.forEach((arena, p) -> {
            final CompoundTag entry = new CompoundTag();
            entry.putInt("version", p.version());
            entry.putLong("at", p.at());
            versions.put(arena, entry);
        });
        tag.put("placed", versions);
        return tag;
    }

    private static ArenaState load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ArenaState state = new ArenaState();
        ArenaRotation.Mode mode;
        try
        {
            mode = ArenaRotation.Mode.valueOf(tag.getString("mode"));
        }
        catch (final IllegalArgumentException e)
        {
            mode = ArenaRotation.Mode.AUTO;
        }
        state.forcing = switch (mode)
        {
            case AUTO -> ArenaRotation.Forcing.AUTO;
            case CLOSED -> ArenaRotation.Forcing.CLOSED;
            case FORCED -> tag.contains("arena") ? ArenaRotation.Forcing.open(tag.getString("arena")) : ArenaRotation.Forcing.AUTO;
        };
        final CompoundTag versions = tag.getCompound("placed");
        for (final String arena : versions.getAllKeys())
        {
            final CompoundTag entry = versions.getCompound(arena);
            state.placed.put(arena, new Placed(entry.getInt("version"), entry.getLong("at")));
        }
        return state;
    }
}
