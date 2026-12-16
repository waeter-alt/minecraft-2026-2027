package fr.kodistan.interregne.warehouse;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tour 1, E1: the warehouse's register answers a player inside it or up to 8 blocks from its walls (he had clicked the
 * walls from outside and « Prendre » did nothing five times).
 */
class TerminalPorteeTest
{
    private static final BlockPos A = new BlockPos(100, 64, -20);
    private static final BlockPos B = new BlockPos(110, 70, -10);

    @Test
    void insideAndJustOutsideTheWallsWork()
    {
        assertTrue(Terminal.aPortee(A, B, new Vec3(105, 65, -15)));
        assertTrue(Terminal.aPortee(A, B, new Vec3(98.5, 64, -15)));
    }

    @Test
    void eightBlocksFromTheWallsStillWork()
    {
        assertTrue(Terminal.aPortee(A, B, new Vec3(118.9, 64, -15)));
        assertTrue(Terminal.aPortee(A, B, new Vec3(105, 64, -27.5)));
    }

    @Test
    void fartherDoesNot()
    {
        assertFalse(Terminal.aPortee(A, B, new Vec3(119.5, 64, -15)));
        assertFalse(Terminal.aPortee(A, B, new Vec3(105, 64, -29)));
    }
}
