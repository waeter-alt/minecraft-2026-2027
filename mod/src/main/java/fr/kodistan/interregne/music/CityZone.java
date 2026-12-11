package fr.kodistan.interregne.music;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * The imperial city as the music sees it: a square around a centre, on every height, in one dimension.
 * A square rather than a disc because the citadel is laid out as a square ({@code Citadel}), walls included.
 *
 * @param dimension the dimension's id ({@code minecraft:overworld})
 * @param x         centre, in blocks
 * @param z         centre, in blocks
 * @param radius    half the side, in blocks
 */
public record CityZone(String dimension, int x, int z, int radius)
{
    /**
     * How far outside the walls the theme already plays, so it starts before the gate rather than behind it.
     */
    public static final int MARGIN = 6;
    /**
     * Once inside, the player has to walk this far past the edge to be counted outside: stepping over the line
     * does not make the theme fade in and out.
     */
    public static final int HYSTERESIS = 8;

    private static final String TAG_DIMENSION = "dimension";
    private static final String TAG_X = "x";
    private static final String TAG_Z = "z";
    private static final String TAG_RADIUS = "radius";

    /**
     * The smallest square holding a box (world blocks, inclusive), plus {@link #MARGIN}. The imperial city's walls are
     * not centred on the fountain (the north bastion reaches twice as far as the south gate), so the square is centred
     * on the box rather than on the fountain: centred on the fountain it would also cover a wide strip of countryside.
     */
    public static CityZone around(final String dimension, final double minX, final double minZ, final double maxX, final double maxZ)
    {
        final int x = (int) Math.floor((minX + maxX) / 2);
        final int z = (int) Math.floor((minZ + maxZ) / 2);
        final double half = Math.max(Math.max(maxX - x, x - minX), Math.max(maxZ - z, z - minZ));
        return new CityZone(dimension, x, z, (int) Math.ceil(half) + MARGIN);
    }

    /**
     * Whether a position is inside, given whether the previous check already was.
     */
    public boolean contains(final String dim, final double px, final double pz, final boolean wasInside)
    {
        if (!dimension.equals(dim))
        {
            return false;
        }
        final double reach = radius + (wasInside ? HYSTERESIS : 0);
        return Math.abs(px - x) <= reach && Math.abs(pz - z) <= reach;
    }

    /**
     * For the world's saved data, so the zone survives a restart.
     */
    public CompoundTag save()
    {
        final CompoundTag tag = new CompoundTag();
        tag.putString(TAG_DIMENSION, dimension);
        tag.putInt(TAG_X, x);
        tag.putInt(TAG_Z, z);
        tag.putInt(TAG_RADIUS, radius);
        return tag;
    }

    /**
     * Reads what {@link #save()} wrote; null for a missing or incomplete tag (a world saved before the zone was kept).
     */
    @Nullable
    public static CityZone load(@Nullable final CompoundTag tag)
    {
        if (tag == null || !tag.contains(TAG_DIMENSION, Tag.TAG_STRING) || !tag.contains(TAG_RADIUS, Tag.TAG_INT) || tag.getInt(TAG_RADIUS) <= 0)
        {
            return null;
        }
        return new CityZone(tag.getString(TAG_DIMENSION), tag.getInt(TAG_X), tag.getInt(TAG_Z), tag.getInt(TAG_RADIUS));
    }
}
