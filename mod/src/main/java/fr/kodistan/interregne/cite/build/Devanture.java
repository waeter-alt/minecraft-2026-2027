package fr.kodistan.interregne.cite.build;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The big shop-front signs of the city, one per trade (kit blocks {@code devanture_<trade>}, modelled in Blockbench). Each one is
 * drawn larger than its cell: about 1.75 blocks wide and 2 high around the cell it is placed in, so the cells next to it (one
 * either side, one above, one below) must stay empty, and the wall it hangs from is right behind it ({@code out} points to the street).
 * The vanilla stand-in, used when the kit is not registered, is an observer: a block the city uses nowhere else.
 */
public final class Devanture
{
    private Devanture()
    {
    }

    public static Mat of(final String trade)
    {
        return Mat.kit("devanture_" + trade, Blocks.OBSERVER);
    }

    /** The sign of {@code trade} in the cell {@code (x, y, z)}, back to the wall behind it, front toward {@code out}. */
    public static void put(final Canvas c, final int x, final int y, final int z, final Direction out, final String trade)
    {
        c.set(x, y, z, of(trade).facing(out));
    }

    /** Whether this state is a sign (or its stand-in, when the kit is not registered). */
    public static boolean isSign(final BlockState state)
    {
        return state.is(Blocks.OBSERVER) || BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().startsWith("devanture_");
    }

    /** The side of a sign that faces the street. */
    public static Direction facingOf(final BlockState state)
    {
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : state.getValue(BlockStateProperties.FACING);
    }
}
