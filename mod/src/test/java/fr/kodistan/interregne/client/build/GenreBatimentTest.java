package fr.kodistan.interregne.client.build;

import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.buildings.registry.IBuildingRegistry;
import fr.kodistan.interregne.client.tutorial.conseils.Monde;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GenreBatimentTest
{
    private static Set<String> types() throws IllegalAccessException
    {
        final Set<String> types = new TreeSet<>();
        IBuildingRegistry.getInstance().stream().forEach(entry -> types.add(entry.getRegistryName().getPath()));
        assertTrue(types.contains("residence") && types.contains("mine_couronnes"), "registre des bâtiments vide ou sans les nôtres : " + types);
        // Et ce que le registre n'a pas, mais que le catalogue ou MineColonies nomme
        for (final Field champ : ModBuildings.class.getFields())
        {
            if (champ.getType() == String.class && champ.getName().endsWith("_ID"))
            {
                types.add((String) champ.get(null));
            }
        }
        BuildingUnlocks.rules().forEach(rule -> types.add(rule.id()));
        return types;
    }

    @Test
    void toutTypeDuRegistreEstClasse() throws IllegalAccessException
    {
        final Set<String> oublies = new TreeSet<>(types());
        oublies.removeIf(GenreBatiment::classe);
        assertEquals(Set.of(), oublies, "bâtiments sans genre, ou dans les deux listes");
    }

    /** Le tutoriel nomme une quinzaine de bâtiments avec leur article : les deux tables ne se contredisent pas. */
    @Test
    void lesArticlesDuTutorielSontDAccord() throws IllegalAccessException
    {
        for (final String type : types())
        {
            final String nom = Monde.nom(type);
            if (!nom.equals("le bâtiment") && !nom.startsWith("l'"))
            {
                assertEquals(nom.startsWith("la "), GenreBatiment.feminin(type), type + " : " + nom);
            }
        }
    }

    @Test
    void leBandeauSAccorde()
    {
        assertEquals("Habitation déplacée", GenreBatiment.bandeau("residence", "Habitation"));
        assertEquals("Entrepôt déplacé", GenreBatiment.bandeau("warehouse", "Entrepôt"));
    }
}
