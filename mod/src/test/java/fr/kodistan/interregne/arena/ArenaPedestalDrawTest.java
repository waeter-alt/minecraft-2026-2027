package fr.kodistan.interregne.arena;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pedestals' families (docs/oneshot/arenes-retours-2-conception.md, 7.3): each type draws only its families, at the
 * weights of its table, one colour per family, Life and Hunger left to those who do not need them, nothing that is
 * ammunition. Fixed seeds: never a test that fails one time in a hundred.
 */
class ArenaPedestalDrawTest
{
    private static final long SEED = 20261211L;
    private static final int DRAWS = 20_000;

    @Test
    void eachTypeDrawsItsFamiliesAtTheirWeights()
    {
        final RandomSource random = RandomSource.create(SEED);
        for (final Map.Entry<String, List<ArenaPedestalDraw.Share>> table : ArenaPedestalDraw.TABLES.entrySet())
        {
            assertEquals(100, table.getValue().stream().mapToInt(ArenaPedestalDraw.Share::percent).sum(), table.getKey());
            final Map<ArenaPedestalDraw.Family, Integer> counts = new EnumMap<>(ArenaPedestalDraw.Family.class);
            final Map<String, Integer> contents = new java.util.HashMap<>();
            for (int i = 0; i < DRAWS; i++)
            {
                final String content = ArenaPedestalDraw.draw(table.getKey(), random);
                final ArenaPedestalDraw.Family family = ArenaPedestalDraw.family(content);
                assertNotNull(family, table.getKey() + " : " + content);
                counts.merge(family, 1, Integer::sum);
                contents.merge(content, 1, Integer::sum);
            }
            for (final ArenaPedestalDraw.Share share : table.getValue())
            {
                final double got = 100.0 * counts.getOrDefault(share.family(), 0) / DRAWS;
                assertTrue(Math.abs(got - share.percent()) <= 2, table.getKey() + " / " + share.family() + " : " + got + " % au lieu de " + share.percent());
                for (final String content : share.contents())
                {
                    // Equal weights inside a family: each at least half of its fair share
                    final double fair = (double) DRAWS * share.percent() / 100 / share.contents().size();
                    assertTrue(contents.getOrDefault(content, 0) >= fair / 2, table.getKey() + " : " + content + " tiré " + contents.get(content) + " fois");
                }
            }
            assertEquals(table.getValue().stream().map(ArenaPedestalDraw.Share::family).collect(java.util.stream.Collectors.toSet()), counts.keySet(),
              table.getKey() + " : une famille étrangère");
        }
    }

    @Test
    void theTablesAreTheConceptionsOnes()
    {
        assertEquals(List.of(40, 10, 25, 25), percents(ArenaPedestalDraw.CRYSTAL_SMALL));
        assertEquals(List.of(30, 30, 40), percents(ArenaPedestalDraw.CRYSTAL_LARGE));
        assertEquals(List.of(75, 25), percents(ArenaPedestalDraw.BONUS_SMALL));
        assertEquals(Set.of("rage", "bouclier"), Set.copyOf(ArenaPedestalDraw.TABLES.get(ArenaPedestalDraw.BONUS_LARGE).getFirst().contents()));
        assertEquals("inconnu", ArenaPedestalDraw.draw("inconnu", RandomSource.create(SEED)), "an unknown type stays itself");
    }

    private static List<Integer> percents(final String type)
    {
        return ArenaPedestalDraw.TABLES.get(type).stream().map(ArenaPedestalDraw.Share::percent).toList();
    }

    @Test
    void eachFamilyHasItsOwnColour()
    {
        final Set<Integer> colours = new HashSet<>();
        for (final ArenaPedestalDraw.Family family : ArenaPedestalDraw.Family.values())
        {
            assertTrue(colours.add(family.color), family + " partage sa couleur");
            assertFalse(family.color == 0xFFC21F, family + " : la couleur du socle doré");
        }
        assertEquals(ArenaPedestalDraw.Family.VIE.color, ArenaPedestalDraw.color(ArenaPedestalDraw.LIFE_LARGE));
        assertEquals(0xFFFFFF, ArenaPedestalDraw.color("cristal_petit"), "an old crystal is no content any more");
    }

    @Test
    void lifeAndHungerWaitForTheNeedy()
    {
        assertFalse(ArenaPedestalDraw.wanted(ArenaPedestalDraw.Family.VIE, true, false));
        assertTrue(ArenaPedestalDraw.wanted(ArenaPedestalDraw.Family.VIE, false, true));
        assertFalse(ArenaPedestalDraw.wanted(ArenaPedestalDraw.Family.FAIM, false, true));
        assertTrue(ArenaPedestalDraw.wanted(ArenaPedestalDraw.Family.FAIM, true, false));
        for (final ArenaPedestalDraw.Family family : List.of(ArenaPedestalDraw.Family.BOOST, ArenaPedestalDraw.Family.BONUS, ArenaPedestalDraw.Family.OBJET,
          ArenaPedestalDraw.Family.GRAND_BONUS))
        {
            assertTrue(ArenaPedestalDraw.wanted(family, true, true), family + " : toujours pris");
        }
    }

    @Test
    void nothingIsAmmunition()
    {
        for (final String content : ArenaPedestalDraw.contents())
        {
            assertNotNull(ArenaPedestalDraw.family(content), content);
            assertFalse(content.startsWith("cristal") || content.contains("arrow") || content.startsWith("runes"), content);
        }
    }

    @Test
    void theFixedAndTheFrenzyGiveTheBoostOfTheirSize()
    {
        final RandomSource random = RandomSource.create(SEED);
        assertEquals(ArenaPedestalDraw.BOOST_SMALL, ArenaPedestalDraw.undrawn(ArenaPedestalDraw.CRYSTAL_SMALL, random));
        assertEquals(ArenaPedestalDraw.BOOST_LARGE, ArenaPedestalDraw.undrawn(ArenaPedestalDraw.CRYSTAL_LARGE, random));
        assertEquals(ArenaPedestalDraw.BOOST_LARGE, ArenaPedestalDraw.refill(ArenaPedestalDraw.CRYSTAL_LARGE));
        assertTrue(Set.of("hate", "bond").contains(ArenaPedestalDraw.undrawn(ArenaPedestalDraw.BONUS_SMALL, random)));
        assertTrue(Set.of("rage", "bouclier").contains(ArenaPedestalDraw.undrawn(ArenaPedestalDraw.BONUS_LARGE, random)));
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
