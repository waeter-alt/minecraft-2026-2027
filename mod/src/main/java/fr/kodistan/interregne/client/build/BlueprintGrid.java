package fr.kodistan.interregne.client.build;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import fr.kodistan.interregne.colony.DoorSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/**
 * A loaded Structurize {@link Blueprint} seen as a {@link DoorSide.BlockGrid}, for the green door arrow of the build mode.
 * The NBT twin is {@code colony/NbtGrid} (the catalogue test, without a game): both give the door rules the same names
 * and properties. Read the blueprint as it comes from the file, before the ghost turns it: the rotation is applied once,
 * to the side found ({@link DoorSide#rotate}).
 */
final class BlueprintGrid implements DoorSide.BlockGrid
{
    private final int sx;
    private final int sy;
    private final int sz;
    /** Palette indexes, [y][z][x] as Structurize stores them. */
    private final short[][][] structure;
    private final BlockState[] palette;
    private final String[] names;
    private final BlockPos hut;

    BlueprintGrid(final Blueprint blueprint)
    {
        this.sx = blueprint.getSizeX();
        this.sy = blueprint.getSizeY();
        this.sz = blueprint.getSizeZ();
        this.structure = blueprint.getStructure();
        this.palette = blueprint.getPalette();
        this.names = new String[palette.length];
        for (int i = 0; i < palette.length; i++)
        {
            names[i] = BuiltInRegistries.BLOCK.getKey(palette[i].getBlock()).toString();
        }
        this.hut = blueprint.getPrimaryBlockOffset();
    }

    /** The hut block lies inside the box: a plan without one (a decoration) has no door to show. */
    boolean hasHut()
    {
        return hut.getX() >= 0 && hut.getX() < sx && hut.getY() >= 0 && hut.getY() < sy && hut.getZ() >= 0 && hut.getZ() < sz;
    }

    @Override
    public int sizeX()
    {
        return sx;
    }

    @Override
    public int sizeY()
    {
        return sy;
    }

    @Override
    public int sizeZ()
    {
        return sz;
    }

    @Override
    public String name(final int x, final int y, final int z)
    {
        return names[structure[y][z][x] & 0xFFFF];
    }

    @Nullable
    @Override
    public String property(final int x, final int y, final int z, final String key)
    {
        final BlockState state = palette[structure[y][z][x] & 0xFFFF];
        for (final Property<?> property : state.getProperties())
        {
            if (property.getName().equals(key))
            {
                return value(state, property);
            }
        }
        return null;
    }

    private static <T extends Comparable<T>> String value(final BlockState state, final Property<T> property)
    {
        // Same spelling as the blueprint's NBT ("north", "lower"): what NbtGrid reads
        return property.getName(state.getValue(property));
    }

    @Override
    public BlockPos hut()
    {
        return hut;
    }
}
