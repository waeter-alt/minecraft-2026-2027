package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The masonry of the ramparts. Wear comes in patches a few blocks wide (moss low down and in the damp, a repaired
 * stretch, a cracked one) and in courses, never block by block, so a wall reads as laid by hand and not as noise.
 */
public final class Pierre
{
    public static final Mat MERLON = Mat.kit("merlon_cite", Blocks.STONE_BRICKS);
    public static final Mat BANNIERE = Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
    public static final Mat GIROUETTE = Mat.kit("girouette", Blocks.LIGHTNING_ROD);

    /** Dark footing of a wall: a strong line between the earth and the masonry. */
    public static final Mat SOCLE = Mat.of(Blocks.DEEPSLATE_BRICKS);
    /** Cream limestone for cordons and repairs: warm against the grey, the colour of the city's plaster. */
    public static final Mat CORDON = Mat.of(Blocks.SMOOTH_SANDSTONE);
    public static final Mat REPRISE = Mat.of(Blocks.CUT_SANDSTONE);

    private Pierre()
    {
    }

    /** A dark footing block. */
    public static BlockState socle()
    {
        return SOCLE.get();
    }

    /** A cream cordon block: the string course that divides a wall into storeys. */
    public static BlockState cordon()
    {
        return CORDON.get();
    }

    /** A value in [0, 1) that is the same for every block of the same cell of size sx × sy × sz. */
    private static double patch(final long seed, final int x, final int y, final int z, final int sx, final int sy, final int sz, final int salt)
    {
        return Brush.noise(seed * 31 + salt, Math.floorDiv(x, sx), Math.floorDiv(y, sy), Math.floorDiv(z, sz));
    }

    /**
     * The face of a wall, {@code above} blocks over the ground.
     */
    public static BlockState face(final long seed, final int x, final int y, final int z, final int above)
    {
        final double damp = above < 3 ? 0.6 : above < 7 ? 0.32 : above < 12 ? 0.14 : 0.05;
        if (patch(seed, x, y, z, 4, 3, 4, 1) < damp)
        {
            return Palettes.PIERRE_USEE.get();
        }
        if (patch(seed, x, y, z, 3, 2, 3, 2) < 0.1)
        {
            return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        }
        if (patch(seed, x, y, z, 6, 4, 6, 3) < 0.07)
        {
            return Blocks.ANDESITE.defaultBlockState();
        }
        if (above >= 4 && patch(seed, x, y, z, 5, 4, 5, 4) < 0.08)
        {
            return REPRISE.get();
        }
        if (above >= 3 && patch(seed, x, y, z, 7, 3, 7, 5) < 0.09)
        {
            return Blocks.TUFF_BRICKS.defaultBlockState();
        }
        return Palettes.PIERRE.get();
    }

    /** A vine growing on the face of the wall that lies toward {@code wall} from this block. */
    public static BlockState vine(final net.minecraft.core.Direction wall)
    {
        return Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.getPropertyForFace(wall), true);
    }

    /** A stone course, plinth or cordon: smoother and lighter than the wall. */
    public static BlockState course()
    {
        return Palettes.PIERRE_CHAINE.get();
    }

    /** The hidden heart of a thick wall. */
    public static BlockState core()
    {
        return Blocks.STONE.defaultBlockState();
    }
}
