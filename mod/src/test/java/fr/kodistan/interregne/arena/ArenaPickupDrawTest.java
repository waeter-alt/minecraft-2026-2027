package fr.kodistan.interregne.arena;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pedestals' draw (retours 1, point 10, mod/docs/arenes-retours-1/10-socles-objets.md): one draw in two an item or
 * an effect among ten at equal weights, ammunition of the pedestal's size otherwise; the big bonuses untouched; the
 * {@code "fixe"} field of the arena files. Fixed seeds: never a test that fails one time in a hundred.
 */
class ArenaPickupDrawTest
{
    private static final long SEED = 20261211L;

    @Test
    void aThousandDrawsGiveHalfItemsAndEveryOneOfTheTen()
    {
        final RandomSource random = RandomSource.create(SEED);
        for (final String type : List.of(ArenaPickups.CRYSTAL_SMALL, ArenaPickups.CRYSTAL_LARGE, ArenaPickups.BONUS_SMALL))
        {
            final Map<String, Integer> counts = new HashMap<>();
            int items = 0;
            for (int i = 0; i < 1000; i++)
            {
                final String content = ArenaPickups.draw(type, random, 0.5);
                if (ArenaPickups.DRAWS.contains(content))
                {
                    items++;
                    counts.merge(content, 1, Integer::sum);
                }
                else
                {
                    assertEquals(ArenaPickups.CRYSTAL_LARGE.equals(type) ? ArenaPickups.CRYSTAL_LARGE : ArenaPickups.CRYSTAL_SMALL, content, type);
                }
            }
            assertTrue(items >= 440 && items <= 560, type + " : " + items + " objets ou effets sur 1 000");
            for (final String content : ArenaPickups.DRAWS)
            {
                assertTrue(counts.getOrDefault(content, 0) >= 25, type + " : " + content + " tiré " + counts.getOrDefault(content, 0) + " fois");
            }
        }
    }

    @Test
    void theTenAreFiveItemsAndFiveEffects()
    {
        assertEquals(10, Set.copyOf(ArenaPickups.DRAWS).size());
        assertEquals(5, ArenaPickups.DRAWS.stream().filter(content -> content.startsWith(ArenaPickups.ITEM_PREFIX)).count());
        assertTrue(ArenaPickups.DRAWS.containsAll(List.of("invisibilite", "vampirisme", "peau_de_fer", "hate", "bond")));
    }

    @Test
    void theShareIsTheConfigsOne()
    {
        final RandomSource random = RandomSource.create(SEED);
        for (int i = 0; i < 200; i++)
        {
            assertEquals(ArenaPickups.CRYSTAL_SMALL, ArenaPickups.draw(ArenaPickups.CRYSTAL_SMALL, random, 0));
            assertTrue(ArenaPickups.DRAWS.contains(ArenaPickups.draw(ArenaPickups.CRYSTAL_LARGE, random, 1)));
        }
    }

    @Test
    void bigBonusesStayRageOrShield()
    {
        final RandomSource random = RandomSource.create(SEED);
        final Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < 1000; i++)
        {
            counts.merge(ArenaPickups.draw(ArenaPickups.BONUS_LARGE, random, 1), 1, Integer::sum);
        }
        assertEquals(Set.of("rage", "bouclier"), counts.keySet());
    }

    @Test
    void theFixedFieldOfAFileIsRead()
    {
        final Set<BlockPos> fixed = ArenaPickups.fixedOf(JsonParser.parseString("""
          {"socles": [
            {"pos": [1, 2, 3], "type": "cristal_petit", "fixe": true},
            {"pos": [4, 5, 6], "type": "cristal_gros"},
            {"pos": [7, 8, 9], "type": "bonus_petit", "fixe": false},
            {"pos": "abîmé", "type": "cristal_petit", "fixe": true}
          ]}"""));
        assertEquals(Set.of(new BlockPos(1, 2, 3)), fixed);
        assertTrue(ArenaPickups.fixedOf(JsonParser.parseString("{}")).isEmpty());
    }
}
