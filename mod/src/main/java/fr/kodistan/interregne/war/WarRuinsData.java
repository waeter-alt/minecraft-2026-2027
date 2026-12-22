package fr.kodistan.interregne.war;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which huts are currently in ruins from a past assault, excluded from future targeting until repaired — and which
 * colonies have a wall breach still open. Unlike the rest of the war slice (troops, active assaults — memory-only,
 * lost on reload), this has to survive a server restart: the ruins and the breach are real, saved state (blocks in
 * the world, missing steps against the wall's own trace), so a fresh server forgetting "already damaged" would
 * hand that building right back out as a target, or hide the wall's "Tout reconstruire" entry entirely.
 */
public final class WarRuinsData extends SavedData
{
    private static final String NAME = "interregne_war_ruins";

    private static final SavedData.Factory<WarRuinsData> FACTORY = new SavedData.Factory<>(WarRuinsData::new, (tag, provider) ->
    {
        final WarRuinsData data = new WarRuinsData();
        final ListTag list = tag.getList("huts", Tag.TAG_LONG);
        for (int i = 0; i < list.size(); i++)
        {
            data.ruined.add(BlockPos.of(((LongTag) list.get(i)).getAsLong()));
        }
        final ListTag walls = tag.getList("walls", Tag.TAG_STRING);
        for (int i = 0; i < walls.size(); i++)
        {
            data.damagedWalls.add(walls.getString(i));
        }
        final CompoundTag broken = tag.getCompound("broken");
        for (final String key : broken.getAllKeys())
        {
            final ListTag entries = broken.getList(key, Tag.TAG_COMPOUND);
            final List<Broken> blocks = new ArrayList<>();
            for (int i = 0; i < entries.size(); i++)
            {
                blocks.add(Broken.load(entries.getCompound(i)));
            }
            data.broken.put(key, blocks);
        }
        return data;
    });

    private final Set<BlockPos> ruined = new HashSet<>();
    private final Set<String> damagedWalls = new HashSet<>();
    /** Per colony: the blocks an assault broke, to be put back by "Tout reconstruire" (see {@link Broken}). */
    private final Map<String, List<Broken>> broken = new HashMap<>();

    /** A pierced player wall: put back as soon as "Tout reconstruire" is clicked. */
    public static final int PIERCED = 0;
    /** A block of a fallen building's footprint: put back once that building is rebuilt at the level it fell at. */
    public static final int BUILDING = 1;
    /** A block of the rampart's breach: put back once the wall is repaired. */
    public static final int WALL = 2;

    /**
     * One block broken by an assault, as it was: where, what ({@code state}, written by NbtUtils), its block entity
     * without its contents ({@code entity}, may be null: a chest comes back empty, what it held spilled where it stood)
     * and why ({@code kind}, with the fallen building's hut and level for {@link #BUILDING}).
     */
    public record Broken(long pos, CompoundTag state, @Nullable CompoundTag entity, int kind, long hut, int level)
    {
        CompoundTag save()
        {
            final CompoundTag tag = new CompoundTag();
            tag.putLong("pos", pos);
            tag.put("state", state);
            if (entity != null)
            {
                tag.put("entity", entity);
            }
            tag.putInt("kind", kind);
            tag.putLong("hut", hut);
            tag.putInt("level", level);
            return tag;
        }

        static Broken load(final CompoundTag tag)
        {
            return new Broken(tag.getLong("pos"), tag.getCompound("state"), tag.contains("entity") ? tag.getCompound("entity") : null,
              tag.getInt("kind"), tag.getLong("hut"), tag.getInt("level"));
        }
    }

    public static WarRuinsData get(final ServerLevel level)
    {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** Marks the colony's wall breached, as an assault does (for the GameTests, which have no assault). */
    public static void mark(final MinecraftServer server, final String colonyKey)
    {
        get(server.overworld()).markWallDamaged(colonyKey);
    }

    /** Whether the colony's wall is marked breached. */
    public static boolean marked(final MinecraftServer server, final String colonyKey)
    {
        return get(server.overworld()).isWallDamaged(colonyKey);
    }

    /** A deleted colony's "wall breached" mark goes with it, and so do the blocks it had to put back. */
    public static void forget(final MinecraftServer server, final String colonyKey)
    {
        final WarRuinsData data = get(server.overworld());
        data.clearWallDamaged(colonyKey);
        if (data.broken.remove(colonyKey) != null)
        {
            data.setDirty();
        }
    }

    /** Writes this data and reads it back, as a server restart does (for the GameTests). */
    public static WarRuinsData roundTrip(final MinecraftServer server)
    {
        final HolderLookup.Provider provider = server.registryAccess();
        return FACTORY.deserializer().apply(get(server.overworld()).save(new CompoundTag(), provider), provider);
    }

    void addBroken(final String colonyKey, final Broken block)
    {
        broken.computeIfAbsent(colonyKey, k -> new ArrayList<>()).add(block);
        setDirty();
    }

    /** The blocks of this colony still waiting to be put back, of one kind ({@code hut} only checked for BUILDING). */
    public List<Broken> brokenOf(final String colonyKey, final int kind, final long hut)
    {
        final List<Broken> found = new ArrayList<>();
        for (final Broken block : broken.getOrDefault(colonyKey, List.of()))
        {
            if (block.kind() == kind && (kind != BUILDING || block.hut() == hut))
            {
                found.add(block);
            }
        }
        return found;
    }

    /** Forgets these blocks: put back, or given up. */
    void removeBroken(final String colonyKey, final List<Broken> done)
    {
        final List<Broken> list = broken.get(colonyKey);
        if (list != null && list.removeAll(done))
        {
            if (list.isEmpty())
            {
                broken.remove(colonyKey);
            }
            setDirty();
        }
    }

    boolean isRuined(final BlockPos hut)
    {
        return ruined.contains(hut);
    }

    void markRuined(final BlockPos hut)
    {
        ruined.add(hut);
        setDirty();
    }

    void clearRuined(final BlockPos hut)
    {
        ruined.remove(hut);
        setDirty();
    }

    boolean isWallDamaged(final String colonyKey)
    {
        return damagedWalls.contains(colonyKey);
    }

    void markWallDamaged(final String colonyKey)
    {
        if (damagedWalls.add(colonyKey))
        {
            setDirty();
        }
    }

    void clearWallDamaged(final String colonyKey)
    {
        if (damagedWalls.remove(colonyKey))
        {
            setDirty();
        }
    }

    @NotNull
    @Override
    public CompoundTag save(@NotNull final CompoundTag tag, @NotNull final HolderLookup.Provider provider)
    {
        final ListTag list = new ListTag();
        for (final BlockPos pos : ruined)
        {
            list.add(LongTag.valueOf(pos.asLong()));
        }
        tag.put("huts", list);
        final ListTag walls = new ListTag();
        for (final String key : damagedWalls)
        {
            walls.add(StringTag.valueOf(key));
        }
        tag.put("walls", walls);
        final CompoundTag all = new CompoundTag();
        for (final Map.Entry<String, List<Broken>> entry : broken.entrySet())
        {
            final ListTag blocks = new ListTag();
            for (final Broken block : entry.getValue())
            {
                blocks.add(block.save());
            }
            all.put(entry.getKey(), blocks);
        }
        tag.put("broken", all);
        return tag;
    }
}
