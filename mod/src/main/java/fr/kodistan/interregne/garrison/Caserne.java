package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The barracks is one building (point 15 of the Ariuk playtest week): it houses the guards itself, its four towers are
 * part of its blueprint from level 1, and no tower is ever a building the player sees. See {@link BuildingCaserne}.
 *
 * <p>Every value below is a default waiting for Duncan's word (docs/caserne-unique-exploration.md, « Ce qui a été fait »):
 * change it here, nowhere else.
 */
public final class Caserne
{
    /** MineColonies' registry name of the barracks, whose building class we swap ({@code BuildingEntryMixin}). */
    public static final String ID = "barracks";

    /** Guard places per barracks level, shared by légionnaires and archères: 8, 16, 24, 32, 40. */
    public static final int PLACES_PAR_NIVEAU = 8;

    /**
     * Price of a barracks order: the price of any building of that level ({@code BuildCosts.forLevel}) times this. The barracks
     * and its four towers used to cost about five buildings; one order now builds them all.
     */
    public static final int MULTIPLICATEUR_PRIX = 3;

    /** Claim radius in chunks by level (1 to 5), fixed by the level only (it used to follow the towers' levels). */
    public static final int[] RAYON_REVENDICATION = {3, 3, 3, 4, 4};

    /**
     * Town hall level from which the barracks can be built. Applied by the catalogue's unlock table on its own branch
     * (feature/catalogue-refonte, decided there: level 2); kept here so the value is in one place for the barracks.
     */
    public static final int NIVEAU_HOTEL_DE_VILLE = 2;

    /** In an assault, the barracks takes this many times the structure points of a building of its level. */
    public static final int MULTIPLICATEUR_POINTS_DE_STRUCTURE = 3;

    /** Merged blueprints, at their path in the style pack; not a Structurize pack, so nothing here reaches the catalogue. */
    private static final String RESOURCES = "/interregne_caserne/";

    /**
     * Every barracks with its towers merged in, as written by mod/tools/merge_barracks.py in {@code index.txt}: the path in
     * the pack without the level, e.g. {@code medievalspruce/military/barracks} or {@code cavern/military/default/barracks}.
     * Read from the files so a style is offered exactly when its merged blueprints ship; elsewhere the barracks would still
     * put down tower huts, so it is not offered.
     */
    public static final List<String> VARIANTS = readIndex();

    /** MineColonies style folders with at least one converted barracks. */
    public static final Set<String> STYLES = VARIANTS.stream().map(v -> v.substring(0, v.indexOf('/'))).collect(Collectors.toUnmodifiableSet());

    private Caserne()
    {
    }

    public static boolean is(@Nullable final IBuilding building)
    {
        return building != null && ID.equals(building.getBuildingType().getRegistryName().getPath());
    }

    public static boolean is(@Nullable final IBuildingView building)
    {
        return building != null && ID.equals(building.getBuildingType().getRegistryName().getPath());
    }

    public static int places(final int level)
    {
        return PLACES_PAR_NIVEAU * Math.max(0, Math.min(level, RAYON_REVENDICATION.length));
    }

    public static int claimRadius(final int level)
    {
        return level <= 0 ? 0 : RAYON_REVENDICATION[Math.min(level, RAYON_REVENDICATION.length) - 1];
    }

    /**
     * The merged blueprint to read in place of this file of a style pack, or null: {@code barracksN.blueprint} (or
     * {@code altbarracksN}) of a pack path listed in {@link #VARIANTS}.
     */
    @Nullable
    public static String override(final Path path)
    {
        final Path name = path.getFileName();
        if (name == null || !name.toString().matches("(alt)?barracks[1-5]\\.blueprint"))
        {
            return null;
        }
        final StringBuilder joined = new StringBuilder();
        for (final Path part : path)
        {
            joined.append('/').append(part.toString().replace("/", ""));
        }
        // ".../military/altbarracks3.blueprint" -> key ".../military/altbarracks", level "3"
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

    private static List<String> readIndex()
    {
        try (var in = Caserne.class.getResourceAsStream(RESOURCES + "index.txt"))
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

    /**
     * Whether a barracks blueprint of the catalogue has its towers merged in (so it may be offered).
     */
    public static boolean converted(final Path path)
    {
        return override(path) != null && Caserne.class.getResource(override(path)) != null;
    }
}
