package fr.kodistan.interregne.client.arena;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which sounds the arena drops (ArenaBreakSoundFilter).
 */
class ArenaBreakSoundFilterTest
{
    private static boolean silences(final String sound, final boolean inArena)
    {
        return ArenaBreakSoundFilter.silences(ResourceLocation.parse(sound), inArena);
    }

    @Test
    void breakingIsNeverHeardInAnArena()
    {
        assertTrue(silences("minecraft:entity.item.break", true));
        assertTrue(silences("minecraft:item.shield.break", true));
    }

    @Test
    void breakingIsHeardOutOfTheArenas()
    {
        assertFalse(silences("minecraft:entity.item.break", false));
        assertFalse(silences("minecraft:item.shield.break", false));
    }

    @Test
    void otherSoundsStay()
    {
        assertFalse(silences("minecraft:item.shield.block", true));
        assertFalse(silences("minecraft:entity.item.pickup", true));
        assertFalse(silences("minecraft:block.glass.break", true));
        assertFalse(silences("interregne:arene.bouclier.brise", true));
    }
}
