package fr.kodistan.interregne.cite.build;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

/**
 * Something a structure asks the "pnj" layer to bring to life at a block of its canvas:
 * <ul>
 *   <li>{@link Kind#PNJ}: a vendor ({@code id} = vendor id, see {@link fr.kodistan.interregne.cite.shop.Vendors}) standing on
 *   this block and looking toward {@code facing};</li>
 *   <li>{@link Kind#COMPTOIR}: a working block ({@code id} = block id, e.g. interregne:guichet_imperial) turned toward {@code facing};</li>
 *   <li>{@link Kind#ANIMAL}: an animal of the place ({@code id} = entity type, e.g. minecraft:cat).</li>
 * </ul>
 * {@code key} tells markers of the same structure apart; with the structure and element it makes the identity that keeps
 * a regenerated layer from spawning the same vendor twice.
 */
public record Marker(Kind kind, int x, int y, int z, Direction facing, String id, String key)
{
    public enum Kind
    {
        PNJ, COMPTOIR, ANIMAL
    }

    public static Marker vendor(final int x, final int y, final int z, final Direction facing, final String vendor)
    {
        return new Marker(Kind.PNJ, x, y, z, facing, vendor, vendor);
    }

    public static Marker counter(final int x, final int y, final int z, final Direction facing, final String block)
    {
        return new Marker(Kind.COMPTOIR, x, y, z, facing, block, block + "@" + x + "," + y + "," + z);
    }

    public static Marker animal(final int x, final int y, final int z, final String entity, final String key)
    {
        return new Marker(Kind.ANIMAL, x, y, z, Direction.SOUTH, entity, key);
    }

    Marker moved(final int nx, final int ny, final int nz, final Rotation rotation)
    {
        return new Marker(kind, nx, ny, nz, rotation.rotate(facing), id, key);
    }

    public Marker withKey(final String prefix)
    {
        return new Marker(kind, x, y, z, facing, id, prefix + "/" + key);
    }
}
