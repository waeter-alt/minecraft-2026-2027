package fr.kodistan.interregne.client.catalogue;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import fr.kodistan.interregne.client.ClientConfig;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Which Structurize packs are offered to the player as styles.
 */
public final class StylePacks
{
    /**
     * Owner Structurize gives to the packs of the game's own blueprints folder: the ones created for the player's scans.
     */
    static final String LOCAL_OWNER = "Local";

    /**
     * Description Structurize writes in the pack it creates for every player, kept as a second clue in case the owner differs.
     */
    static final String LOCAL_DESC = "This is your local Structurepack. This is where all your scans go.";

    /**
     * Styles left out of the catalogue by choice: underground, perched in trees, made for the Nether or set in space, they
     * don't fit the game's open-air medieval kingdoms. Keep merge_farms.py's EXCLUDED in step: their farms are not rewritten.
     */
    static final Set<String> EXCLUDED = Set.of("Cavern", "Stalactite Caves", "Jungle Treehouse", "Dark Oak Treehouse", "Warped Netherlands", "Space Wars");

    private StylePacks()
    {
    }

    /**
     * Whether a pack is a player's own scan folder rather than a style shipped with the game. Recognised by what Structurize
     * records about it, never by its name: every contributor has one under their own name.
     */
    public static boolean isLocal(final StructurePackMeta pack)
    {
        return (LOCAL_OWNER.equals(pack.getOwner()) && !pack.isImmutable()) || LOCAL_DESC.equals(pack.getDesc());
    }

    /**
     * Whether the catalogue offers this pack as a style.
     */
    public static boolean isOffered(final StructurePackMeta pack, final boolean showLocal)
    {
        return !pack.isDisabled() && !CatalogueIndex.SHARED_PACK.equals(pack.getName()) && !EXCLUDED.contains(pack.getName())
          && (showLocal || !isLocal(pack));
    }

    public static boolean isOffered(final StructurePackMeta pack)
    {
        return isOffered(pack, ClientConfig.showLocalStylePacks());
    }

    /**
     * Puts back the style the player chose ({@link ChoixStyle}); then, if the selection is still a hidden pack (Structurize
     * picks the first selection at random among every pack), moves it to a pack the catalogue offers.
     */
    public static void ensureOfferedSelection()
    {
        // The player's own style (or his town's) first: Structurize's draw at each start is never what he chose
        ChoixStyle.appliquer();
        final StructurePackMeta selected = StructurePacks.getSelectedPack();
        if (selected != null && isOffered(selected))
        {
            return;
        }
        final List<StructurePackMeta> offered = StructurePacks.getPackMetas().stream().filter(StylePacks::isOffered)
          .sorted(Comparator.comparing(StructurePackMeta::getName)).toList();
        if (!offered.isEmpty())
        {
            StructurePacks.switchSelectedPack(offered.get(0));
        }
    }
}
