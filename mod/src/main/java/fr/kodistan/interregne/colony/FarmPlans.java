package fr.kodistan.interregne.colony;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

/**
 * Farms with their field drawn in (mod/tools/merge_farms.py), served in place of MineColonies' farms of the same path, the
 * way {@code Caserne} serves the merged barracks. Not a Structurize pack, so nothing here reaches the catalogue on its own.
 */
public final class FarmPlans
{
    private static final String RESOURCES = "/interregne_fermes/";

    /**
     * Every rewritten farm, as listed by merge_farms.py in {@code index.txt}: the path in the pack without the level, e.g.
     * {@code medievaloak/agriculture/horticulture/altfarmer} or {@code cavern/agriculture/horticulture/megahall/farmer}.
     */
    public static final List<String> VARIANTS = readIndex();

    private FarmPlans()
    {
    }

    /**
     * The rewritten blueprint to read in place of this file of a style pack, or null: {@code farmerN.blueprint},
     * {@code altfarmerN}, {@code alfarmerN} (Caledonia spells it without the t) or {@code farmN} (Ancient Athens, Colonial,
     * Desert Oasis, Shire) of a pack path listed in {@link #VARIANTS}.
     */
    @Nullable
    public static String override(final Path path)
    {
        final Path name = path.getFileName();
        if (name == null || !name.toString().matches("((alt|al)?farmer|farm)[1-5]\\.blueprint"))
        {
            return null;
        }
        final StringBuilder joined = new StringBuilder();
        for (final Path part : path)
        {
            joined.append('/').append(part.toString().replace("/", ""));
        }
        // ".../horticulture/alfarmer3.blueprint" -> key ".../horticulture/alfarmer", level "3"
        final int cut = joined.length() - "3.blueprint".length();
        final String key = joined.substring(0, cut);
        final String level = joined.substring(cut, cut + 1);
        for (final String variant : VARIANTS)
        {
            if (key.endsWith("/" + variant))
            {
                return RESOURCES + variant + level + ".blueprint";
            }
        }
        return null;
    }

    /**
     * Whether this farm blueprint is served from our jar (its rewritten file ships).
     */
    public static boolean served(final Path path)
    {
        final String override = override(path);
        return override != null && FarmPlans.class.getResource(override) != null;
    }

    private static List<String> readIndex()
    {
        try (var in = FarmPlans.class.getResourceAsStream(RESOURCES + "index.txt"))
        {
            if (in == null)
            {
                return List.of();
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
        }
        catch (final IOException e)
        {
            return List.of();
        }
    }
}
