package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.client.arena.parts.GrenadeFx;
import fr.kodistan.interregne.client.arena.parts.GrenadeFx.Debris;
import fr.kodistan.interregne.client.arena.parts.GrenadeFx.Probe;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The grenade made felt (retours 2, conception 1.2): its shake by distance, its power untouched, its debris. */
class GrenadeFxTest
{
    private static final Probe AIR = new Probe(true, false, false, false);
    private static final Probe GRASS = new Probe(false, true, false, false);
    private static final Probe BARRIER = new Probe(false, false, true, false);
    private static final Probe WATER = new Probe(false, false, false, true);
    /** A chest, a sign: solid, drawn otherwise than as a model. */
    private static final Probe ENTITY_BLOCK = new Probe(false, false, false, false);

    @BeforeAll
    static void boot()
    {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theShakeFadesFromItsMaximumToNothingAtFourteenBlocks()
    {
        assertEquals(ArenaItemParts.GRENADE_SHAKE_MAX, ArenaItemParts.grenadeShake(0), 1e-6);
        assertEquals(2.2F, ArenaItemParts.GRENADE_SHAKE_MAX, 1e-6);
        assertEquals(14, ArenaItemParts.GRENADE_SHAKE_RANGE, 1e-9);
        float last = Float.MAX_VALUE;
        for (double d = 0; d <= 16; d += 0.5)
        {
            final float shake = ArenaItemParts.grenadeShake(d);
            assertTrue(shake <= last, "la secousse remonte à " + d + " blocs");
            assertTrue(shake >= 0);
            last = shake;
        }
        assertEquals(ArenaItemParts.GRENADE_SHAKE_MAX / 2, ArenaItemParts.grenadeShake(7), 1e-6);
        assertEquals(0, ArenaItemParts.grenadeShake(14));
        assertEquals(0, ArenaItemParts.grenadeShake(20));
    }

    /** Damage and radius come from explode's power: not to be changed without Duncan's say. */
    @Test
    void thePowerIsUnchanged()
    {
        assertEquals(2.5F, ArenaItemParts.GRENADE_POWER);
    }

    @Test
    void theDebrisAreTheFirstSolidBlockUnderTheImpact()
    {
        assertEquals(new GrenadeFx.Pick(Debris.BLOCK, 1), GrenadeFx.debrisKind(false, List.of(AIR, GRASS, GRASS)));
        assertEquals(new GrenadeFx.Pick(Debris.BLOCK, 0), GrenadeFx.debrisKind(false, List.of(GRASS, AIR)));
        assertEquals(new GrenadeFx.Pick(Debris.BLOCK, 3), GrenadeFx.debrisKind(false, List.of(AIR, ENTITY_BLOCK, AIR, GRASS)));
    }

    @Test
    void airBarrierAndNothingWithinThreeBlocksGiveStone()
    {
        assertEquals(Debris.STONE, GrenadeFx.debrisKind(false, List.of(AIR, AIR, AIR, AIR)).debris());
        assertEquals(Debris.STONE, GrenadeFx.debrisKind(false, List.of(AIR, BARRIER, BARRIER, BARRIER)).debris());
        assertEquals(Debris.STONE, GrenadeFx.debrisKind(false, List.of(AIR, AIR, AIR, AIR, GRASS)).debris(), "plus de 3 blocs sous l'impact");
        assertEquals(Debris.STONE, GrenadeFx.debrisKind(false, List.of(WATER, WATER)).debris());
        assertEquals(Debris.STONE, GrenadeFx.debrisKind(false, List.of()).debris());
    }

    @Test
    void inWaterThereAreBubblesNotDebris()
    {
        assertEquals(new GrenadeFx.Pick(Debris.WATER, -1), GrenadeFx.debrisKind(true, List.of(WATER, GRASS)));
    }
}
