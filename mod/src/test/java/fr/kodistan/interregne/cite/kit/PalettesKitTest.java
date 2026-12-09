package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No vanilla palette left: every kit material the city asks for by name exists in the kit, with its resources. Disabled
 * until the Blockbench task that models the last palettes (T5) turns it on.
 */
@Disabled("rallumé par T5, une fois les 10 palettes faites dans Blockbench")
class PalettesKitTest
{
    private static final List<String> HOLDERS = List.of("fr.kodistan.interregne.cite.build.Palettes", "fr.kodistan.interregne.cite.centre.Detail",
      "fr.kodistan.interregne.cite.decor.Mats", "fr.kodistan.interregne.cite.jeux.Deco", "fr.kodistan.interregne.cite.eglise.EgliseMats");

    @Test
    void everyNamedMaterialIsInTheKit() throws ReflectiveOperationException
    {
        final Set<String> kit = new HashSet<>();
        KitCatalog.load().forEach(e -> kit.add(e.id()));
        final Field name = Mat.class.getDeclaredField("kit");
        name.setAccessible(true);
        final Set<String> missing = new TreeSet<>();
        for (final String holder : HOLDERS)
        {
            for (final Field f : Class.forName(holder).getDeclaredFields())
            {
                if (!Modifier.isStatic(f.getModifiers()))
                {
                    continue;
                }
                f.setAccessible(true);
                for (final Mat m : mats(f.get(null)))
                {
                    final String id = (String) name.get(m);
                    if (id != null && !id.contains(":") && !m.fromKit())
                    {
                        missing.add(id + " (" + holder.substring(holder.lastIndexOf('.') + 1) + "." + f.getName() + ")");
                    }
                    if (id != null && !id.contains(":") && kit.contains(id))
                    {
                        assertTrue(PalettesKitTest.class.getResource("/assets/interregne/blockstates/" + id + ".json") != null, id + " blockstate");
                    }
                }
            }
        }
        assertEquals(new TreeSet<>(), missing, "materials still on their vanilla stand-in");
    }

    private static List<Mat> mats(final Object value) throws ReflectiveOperationException
    {
        final List<Mat> mats = new ArrayList<>();
        if (value instanceof Mat m)
        {
            mats.add(m);
        }
        else if (value instanceof Palette || value instanceof Palette.Roof)
        {
            for (final RecordComponent c : value.getClass().getRecordComponents())
            {
                if (c.getType() == Mat.class)
                {
                    mats.add((Mat) c.getAccessor().invoke(value));
                }
            }
        }
        return mats;
    }
}
