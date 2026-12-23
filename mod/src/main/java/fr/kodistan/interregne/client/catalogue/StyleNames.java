package fr.kodistan.interregne.client.catalogue;

import com.ldtteam.structurize.storage.StructurePackMeta;

import java.util.HashMap;
import java.util.Map;

/**
 * French names of the styles, and the one description that changes where to settle; packs we don't know keep their own name.
 */
public final class StyleNames
{
    private record Style(String name, String desc)
    {
    }

    private static final Map<String, Style> STYLES = new HashMap<>();

    static
    {
        put("Minecolonies Original", "Original", "");
        put("Colonial", "Colonial", "");
        put("Medieval Oak", "Médiéval en chêne", "");
        put("Medieval Spruce", "Médiéval en sapin", "");
        put("Medieval Birch", "Médiéval en bouleau", "");
        put("Medieval Dark Oak", "Médiéval en chêne noir", "");
        put("Urban Birch", "Bouleau urbain", "");
        put("Urban Savanna", "Savane urbaine", "");
        put("Ancient Athens", "Athènes antique", "");
        put("Desert Oasis", "Oasis du désert", "");
        put("Shire", "La Comté", "");
        put("Incan", "Inca", "Les bâtiments se posent sur les flancs des montagnes, voire dedans.");
        put("Stalactite Caves", "Grottes à stalactites", "");
        put("Caledonia", "Calédonie", "");
        put("Jungle Treehouse", "Cabanes de la jungle", "");
        put("Pagoda", "Japon médiéval", "");
        put("Cavern", "Caverne", "");
        put("Fortress", "Forteresse", "");
        put("Space Wars", "Guerres spatiales", "");
        put("Lost Mesa City", "Cité perdue des mesas", "");
        put("Nordic Spruce", "Nordique en sapin", "");
        put("Dark Oak Treehouse", "Cabanes en chêne noir", "");
        put("Warped Netherlands", "Terres biscornues du Nether", "");
    }

    private StyleNames()
    {
    }

    private static void put(final String pack, final String name, final String desc)
    {
        STYLES.put(pack, new Style(name, desc));
    }

    public static String name(final StructurePackMeta pack)
    {
        final Style style = STYLES.get(pack.getName());
        return style != null ? style.name() : pack.getName();
    }

    public static String desc(final StructurePackMeta pack)
    {
        final Style style = STYLES.get(pack.getName());
        return style != null ? style.desc() : "";
    }
}
