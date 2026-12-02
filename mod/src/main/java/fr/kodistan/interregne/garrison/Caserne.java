package fr.kodistan.interregne.garrison;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Set;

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

    /**
     * MineColonies style folders whose barracks has its towers merged in (mod/tools/merge_barracks.py, files under
     * resources/interregne_caserne/). The barracks is only offered in these styles: elsewhere its blueprint would still put
     * down tower huts.
     */
    public static final Set<String> STYLES = Set.of("medievalspruce", "medievaloak", "medievalbirch", "medievaldarkoak");

    /** Merged blueprints, by style folder and file name; not a Structurize pack, so nothing here reaches the catalogue. */
    private static final String RESOURCES = "/interregne_caserne/";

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
     * The merged blueprint to read in place of this file of a style pack, or null: {@code <style>/military/barracksN.blueprint}
     * and its {@code altbarracksN} variant, for the converted styles.
     */
    @Nullable
    public static String override(final Path path)
    {
        final Path name = path.getFileName();
        if (name == null || !name.toString().matches("(alt)?barracks[1-5]\\.blueprint"))
        {
            return null;
        }
        for (final Path part : path)
        {
            final String folder = part.toString().replace("/", "");
            if (STYLES.contains(folder))
            {
                return RESOURCES + folder + "/" + name;
            }
        }
        return null;
    }

    /**
     * Whether a barracks blueprint of the catalogue has its towers merged in (so it may be offered).
     */
    public static boolean converted(final Path path)
    {
        return override(path) != null && Caserne.class.getResource(override(path)) != null;
    }
}
