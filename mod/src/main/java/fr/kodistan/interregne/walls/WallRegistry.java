package fr.kodistan.interregne.walls;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.economy.RegionalTreasury;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Each colony's wall, saved with the world: its trace, gates and level, the ground it was built on (so it can be laid
 * out again over itself) and every block it placed (so an upgrade or a retrace removes what is no longer part of it).
 */
public final class WallRegistry extends SavedData
{
    private static final String NAME = "interregne_walls";

    /**
     * A colony's wall.
     *
     * @param ground the terrain under its footprint before it was built, by cell (see {@link #cell})
     * @param placed every block position it set, as BlockPos longs
     * @param spent  Couronnes paid for it in all (building, retouches, upgrades); -1 for a wall saved before this was kept
     * @param trace  the player's own drawing, before the roads were let through ({@link WallLayout#accommoder}): what
     *               the planner loads back and an upgrade sends again; {@code points} and {@code gates} are what stands
     * @param userGates the gates the player set himself, the roads' left out
     */
    public record Wall(List<WallTrace.Point> points, List<WallTrace.Point> gates, boolean closed, int level, Map<Long, Terrain.Probe> ground,
                       long[] placed, long spent, List<WallTrace.Point> trace, List<WallTrace.Point> userGates)
    {
        /** A wall whose drawing is what stands (tests, scenarios). */
        public Wall(final List<WallTrace.Point> points, final List<WallTrace.Point> gates, final boolean closed, final int level,
          final Map<Long, Terrain.Probe> ground, final long[] placed, final long spent)
        {
            this(points, gates, closed, level, ground, placed, spent, points, gates);
        }
    }

    private final Map<String, Wall> walls = new HashMap<>();

    /** Colonies whose wall site was launched but never finished (the server stopped mid-build). */
    private final java.util.Set<String> unfinished = new java.util.HashSet<>();

    /**
     * Towns whose first wall, the one given for free, has been launched. Kept apart from the walls: tearing the wall
     * down must not bring the gift back, only the town's deletion does ({@link #forget}).
     */
    private final java.util.Set<String> offerUsed = new java.util.HashSet<>();

    /** By dimension, worked out again once a wall has changed. */
    private final Map<String, WallFootprint> emprises = new HashMap<>();

    public static WallRegistry get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(WallRegistry::new, WallRegistry::load, null), NAME);
    }

    public static long cell(final int x, final int z)
    {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    @Nullable
    public Wall of(final IColony colony)
    {
        return walls.get(RegionalTreasury.keyOf(colony));
    }

    public Map<String, Wall> all()
    {
        return walls;
    }

    public WallFootprint emprise(final net.minecraft.server.level.ServerLevel level)
    {
        return emprises.computeIfAbsent(level.dimension().location().toString(), key -> WallFootprint.of(level, walls));
    }

    public void put(final IColony colony, final Wall wall)
    {
        emprises.clear();
        walls.put(RegionalTreasury.keyOf(colony), wall);
        setDirty();
    }

    public void remove(final IColony colony)
    {
        emprises.clear();
        walls.remove(RegionalTreasury.keyOf(colony));
        unfinished.remove(RegionalTreasury.keyOf(colony));
        setDirty();
    }

    /** A deleted colony's wall is forgotten (by key): a town founded later under the same id must not demolish it for a refund. */
    public void forget(final String key)
    {
        emprises.clear();
        final boolean offer = offerUsed.remove(key);
        if (walls.remove(key) != null | unfinished.remove(key) | offer)
        {
            setDirty();
        }
        if (offer)
        {
            // The next town founded under this id gets its own free first wall, and its planner must say so
            Walls.syncOffers(this);
        }
    }

    /**
     * Whether this town's first wall is still to come: it costs nothing, whatever its size and its gates.
     */
    public boolean firstWallOffered(final String key)
    {
        return !offerUsed.contains(key) && !walls.containsKey(key);
    }

    /**
     * The town's first wall site has started: every later wall is paid.
     *
     * @return whether this changed anything
     */
    public boolean useOffer(final String key)
    {
        if (!offerUsed.add(key))
        {
            return false;
        }
        setDirty();
        return true;
    }

    /** The towns (keys) that no longer have a free first wall, a standing wall counting as one. */
    public java.util.Set<String> offersUsed()
    {
        final java.util.Set<String> used = new java.util.HashSet<>(offerUsed);
        used.addAll(walls.keySet());
        return used;
    }

    public boolean unfinished(final String key)
    {
        return unfinished.contains(key);
    }

    public void unfinished(final IColony colony, final boolean value)
    {
        if (value ? unfinished.add(RegionalTreasury.keyOf(colony)) : unfinished.remove(RegionalTreasury.keyOf(colony)))
        {
            setDirty();
        }
    }

    private static List<WallTrace.Point> points(final int[] xs, final int[] zs)
    {
        final List<WallTrace.Point> points = new ArrayList<>();
        for (int i = 0; i < Math.min(xs.length, zs.length); i++)
        {
            points.add(new WallTrace.Point(xs[i], zs[i]));
        }
        return points;
    }

    static WallRegistry load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final WallRegistry registry = new WallRegistry();
        final CompoundTag all = tag.getCompound("walls");
        for (final String key : all.getAllKeys())
        {
            final CompoundTag entry = all.getCompound(key);
            final Map<Long, Terrain.Probe> ground = new HashMap<>();
            final long[] cells = entry.getLongArray("cells");
            final int[] grounds = entry.getIntArray("grounds");
            for (int i = 0; i < Math.min(cells.length, grounds.length); i++)
            {
                final boolean water = (grounds[i] & (1 << 20)) != 0;
                ground.put(cells[i], new Terrain.Probe((grounds[i] & 0xFFFFF) - 4096, false, water, true));
            }
            final List<WallTrace.Point> points = points(entry.getIntArray("x"), entry.getIntArray("z"));
            final List<WallTrace.Point> gates = points(entry.getIntArray("gx"), entry.getIntArray("gz"));
            // No compatibility kept: a wall saved without the drawing takes what stands, only so as not to break
            registry.walls.put(key, new Wall(points, gates, entry.getBoolean("closed"), Math.max(1, entry.getInt("level")), ground, entry.getLongArray("placed"),
              entry.contains("spent") ? entry.getLong("spent") : -1,
              entry.contains("tx") ? points(entry.getIntArray("tx"), entry.getIntArray("tz")) : points,
              entry.contains("ugx") ? points(entry.getIntArray("ugx"), entry.getIntArray("ugz")) : gates));
        }
        for (final net.minecraft.nbt.Tag key : tag.getList("unfinished", net.minecraft.nbt.Tag.TAG_STRING))
        {
            registry.unfinished.add(key.getAsString());
        }
        for (final net.minecraft.nbt.Tag key : tag.getList("offerUsed", net.minecraft.nbt.Tag.TAG_STRING))
        {
            registry.offerUsed.add(key.getAsString());
        }
        // A town that already has a wall has had its first one
        registry.offerUsed.addAll(registry.walls.keySet());
        return registry;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final CompoundTag all = new CompoundTag();
        for (final Map.Entry<String, Wall> entry : walls.entrySet())
        {
            final Wall value = entry.getValue();
            final CompoundTag wall = new CompoundTag();
            wall.putIntArray("x", value.points().stream().mapToInt(WallTrace.Point::x).toArray());
            wall.putIntArray("z", value.points().stream().mapToInt(WallTrace.Point::z).toArray());
            wall.putIntArray("gx", value.gates().stream().mapToInt(WallTrace.Point::x).toArray());
            wall.putIntArray("gz", value.gates().stream().mapToInt(WallTrace.Point::z).toArray());
            wall.putIntArray("tx", value.trace().stream().mapToInt(WallTrace.Point::x).toArray());
            wall.putIntArray("tz", value.trace().stream().mapToInt(WallTrace.Point::z).toArray());
            wall.putIntArray("ugx", value.userGates().stream().mapToInt(WallTrace.Point::x).toArray());
            wall.putIntArray("ugz", value.userGates().stream().mapToInt(WallTrace.Point::z).toArray());
            wall.putBoolean("closed", value.closed());
            wall.putInt("level", value.level());
            final long[] cells = new long[value.ground().size()];
            final int[] grounds = new int[cells.length];
            int i = 0;
            for (final Map.Entry<Long, Terrain.Probe> probe : value.ground().entrySet())
            {
                cells[i] = probe.getKey();
                grounds[i] = (probe.getValue().ground() + 4096) | (probe.getValue().water() ? 1 << 20 : 0);
                i++;
            }
            wall.putLongArray("cells", cells);
            wall.putIntArray("grounds", grounds);
            wall.putLongArray("placed", value.placed());
            wall.putLong("spent", value.spent());
            all.put(entry.getKey(), wall);
        }
        tag.put("walls", all);
        final net.minecraft.nbt.ListTag open = new net.minecraft.nbt.ListTag();
        for (final String key : unfinished)
        {
            open.add(net.minecraft.nbt.StringTag.valueOf(key));
        }
        tag.put("unfinished", open);
        final net.minecraft.nbt.ListTag used = new net.minecraft.nbt.ListTag();
        for (final String key : offerUsed)
        {
            used.add(net.minecraft.nbt.StringTag.valueOf(key));
        }
        tag.put("offerUsed", used);
        return tag;
    }
}
