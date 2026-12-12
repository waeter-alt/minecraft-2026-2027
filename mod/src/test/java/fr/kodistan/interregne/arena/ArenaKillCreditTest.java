package fr.kodistan.interregne.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Who gets the kill (the player behind the deadly damage, else the last hitter within the window, else nobody), and
 * the spawn preselected on the respawn screen (the one farthest from the enemies).
 */
class ArenaKillCreditTest
{
    private static final UUID VICTIM = UUID.randomUUID();
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final int WINDOW = 200;

    @Test
    void theAuthorOfTheDeadlyDamageWins()
    {
        assertEquals(A, ArenaKillCredit.credit(VICTIM, A, new ArenaKillCredit.Hit(B, 990), 1000, WINDOW));
    }

    @Test
    void aDeathWithoutAuthorGoesToARecentHitter()
    {
        assertEquals(B, ArenaKillCredit.credit(VICTIM, null, new ArenaKillCredit.Hit(B, 1000 - 100), 1000, WINDOW), "5 s after the hit");
        assertEquals(B, ArenaKillCredit.credit(VICTIM, null, new ArenaKillCredit.Hit(B, 1000 - WINDOW + 1), 1000, WINDOW), "just inside");
    }

    @Test
    void anOldHitOrNoHitIsNobodys()
    {
        assertNull(ArenaKillCredit.credit(VICTIM, null, new ArenaKillCredit.Hit(B, 1000 - 300), 1000, WINDOW), "15 s after the hit");
        assertNull(ArenaKillCredit.credit(VICTIM, null, new ArenaKillCredit.Hit(B, 1000 - WINDOW), 1000, WINDOW), "window over");
        assertNull(ArenaKillCredit.credit(VICTIM, null, null, 1000, WINDOW), "never hit");
    }

    @Test
    void oneselfNeverGetsTheKill()
    {
        assertEquals(B, ArenaKillCredit.credit(VICTIM, VICTIM, new ArenaKillCredit.Hit(B, 950), 1000, WINDOW), "own arrow, then the last hitter");
        assertNull(ArenaKillCredit.credit(VICTIM, VICTIM, new ArenaKillCredit.Hit(VICTIM, 950), 1000, WINDOW));
    }

    private static final List<BlockPos> SPAWNS = List.of(new BlockPos(45, 87, 0), new BlockPos(-15, 87, 43), new BlockPos(-45, 87, 0),
      new BlockPos(-14, 87, -43));

    @Test
    void theSpawnFarthestFromTheEnemiesIsPreselected()
    {
        assertEquals(2, ArenaDeath.farthest(SPAWNS, List.of(new Vec3(40, 87, 2)), 0), "one enemy at the east spawn");
        assertEquals(3, ArenaDeath.farthest(SPAWNS, List.of(new Vec3(40, 87, 2), new Vec3(-20, 87, 40), new Vec3(-40, 87, 5)), 0),
          "east, south and west taken: north");
        assertEquals(1, ArenaDeath.farthest(SPAWNS, List.of(), 1), "no enemy: the fallback");
    }
}
