package fr.kodistan.interregne.client.hut;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DishChainTest
{
    private static DishChain<String> chain(final Map<String, List<String>> recipes)
    {
        return DishChain.of("plat", item -> recipes.getOrDefault(item, List.of()));
    }

    @Test
    void remonteJusquAuxMatieresPremieres()
    {
        final DishChain<String> chain = chain(Map.of("plat", List.of("pate", "oeuf"), "pate", List.of("ble", "oeuf")));
        assertEquals(List.of("plat", "pate"), chain.made());
        assertEquals(List.of("oeuf", "ble"), chain.raw());
    }

    @Test
    void uneRecetteCirculaireSArrete()
    {
        assertEquals(List.of("plat", "beurre"), chain(Map.of("plat", List.of("beurre"), "beurre", List.of("plat"))).made());
    }

    @Test
    void auDelaDuMaximumLeResteEstAFournir()
    {
        final DishChain<String> chain = chain(Map.of("plat", List.of("a"), "a", List.of("b"), "b", List.of("c"), "c", List.of("d"),
          "d", List.of("e"), "e", List.of("f")));
        assertEquals(DishChain.MAX_STEPS, chain.made().size());
        assertEquals(List.of("e"), chain.raw());
    }
}
