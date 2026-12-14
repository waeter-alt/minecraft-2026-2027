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
 * The pedestals' families (mod/docs/arenes-retours-3/coeurs.md): each type draws only its families, at the weights of
 * its table, the hearts with their golden share, one colour per family, nothing that is ammunition. Fixed seeds: never a
 * test that fails one time in a hundred.
 */
class ArenaPedestalDrawTest
{
    private static final long SEED = 20261211L;
    private static final int DRAWS = 20_000;
    private static final int GOLD = 25;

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
                final String content = ArenaPedestalDraw.draw(table.getKey(), random, GOLD);
                final ArenaPedestalDraw.Family family = ArenaPedestalDraw.family(content);
                assertNotNull(family, table.getKey() + " : " + content);
                counts.merge(family, 1, Integer::sum);
                contents.merge(content, 1, Integer::sum);
            }
            for (final ArenaPedestalDraw.Share share : table.getValue())
            {
                final double got = 100.0 * counts.getOrDefault(share.family(), 0) / DRAWS;
                assertTrue(Math.abs(got - share.percent()) <= 2, table.getKey() + " / " + share.family() + " : " + got + " % au lieu de " + share.percent());
                // The hearts have their own shares: red and golden, checked apart
                for (final String content : share.family() == ArenaPedestalDraw.Family.COEUR ? List.<String>of() : share.contents())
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
        assertEquals(List.of(75, 25), percents(ArenaPedestalDraw.CRYSTAL_SMALL));
        assertEquals(List.of(60, 40), percents(ArenaPedestalDraw.CRYSTAL_LARGE));
        assertEquals(List.of(75, 25), percents(ArenaPedestalDraw.BONUS_SMALL));
        assertEquals(Set.of("rage", "bouclier"), Set.copyOf(ArenaPedestalDraw.TABLES.get(ArenaPedestalDraw.BONUS_LARGE).getFirst().contents()));
        assertEquals("inconnu", ArenaPedestalDraw.draw("inconnu", RandomSource.create(SEED), GOLD), "an unknown type stays itself");
    }

    /** The golden heart is the given share of the hearts, not of the pedestal's draws. */
    @Test
    void theGoldenHeartIsItsShareOfTheHearts()
    {
        for (final int percent : List.of(0, 8, 25, 100))
        {
            final RandomSource random = RandomSource.create(SEED);
            int red = 0;
            int golden = 0;
            for (int i = 0; i < DRAWS; i++)
            {
                final String content = ArenaPedestalDraw.draw(ArenaPedestalDraw.CRYSTAL_LARGE, random, percent);
                red += ArenaPedestalDraw.HEART.equals(content) ? 1 : 0;
                golden += ArenaPedestalDraw.GOLDEN_HEART.equals(content) ? 1 : 0;
            }
            final double got = 100.0 * golden / (red + golden);
            assertTrue(Math.abs(got - percent) <= 1, got + " % de cœurs dorés au lieu de " + percent);
        }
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
        assertEquals(ArenaPedestalDraw.Family.COEUR.color, ArenaPedestalDraw.color(ArenaPedestalDraw.HEART));
        final int golden = ArenaPedestalDraw.color(ArenaPedestalDraw.GOLDEN_HEART);
        assertTrue(!colours.contains(golden) && golden != 0xFFC21F, "the golden heart is yellow, its own");
        for (final String gone : List.of("cristal_petit", "vie_petite", "vie_grande", "ration", "boost_petit", "boost_gros"))
        {
            assertEquals(null, ArenaPedestalDraw.family(gone), gone + " is no content any more");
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
    void theFixedAndTheFrenzyGiveARedHeart()
    {
        final RandomSource random = RandomSource.create(SEED);
        for (final String type : List.of(ArenaPedestalDraw.CRYSTAL_SMALL, ArenaPedestalDraw.CRYSTAL_LARGE))
        {
            assertEquals(ArenaPedestalDraw.HEART, ArenaPedestalDraw.undrawn(type, random));
            assertEquals(ArenaPedestalDraw.HEART, ArenaPedestalDraw.refill(type));
        }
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
