package fr.kodistan.interregne.client.colony;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

/**
 * The player's own town, as the client knows it: the reference town the server named (owner or member), else the one he
 * owns. What hides the gold HUD and decides the default style of a player without a town.
 */
public final class VilleJoueur
{
    private VilleJoueur()
    {
    }

    @Nullable
    public static IColony ville()
    {
        final IColony reference = ClientTutorial.colony();
        if (reference != null)
        {
            return reference;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
        {
            return null;
        }
        try
        {
            return IColonyManager.getInstance().getIColonyByOwner(minecraft.level, minecraft.player);
        }
        catch (final RuntimeException e)
        {
            return null;
        }
    }

    /** UiShot only: shows the screens as for a player without a town, in a test world where he has one. */
    public static boolean sansVillePourUiShot;

    public static boolean aUneVille()
    {
        return !sansVillePourUiShot && (ClientTutorial.villeFondee() || ville() != null);
    }

    /**
     * The style (Structurize pack name) of his town, or null without a town.
     */
    @Nullable
    public static String style()
    {
        final IColony ville = ville();
        final String pack = ville == null ? null : ville.getStructurePack();
        return pack == null || pack.isBlank() ? null : pack;
    }
}
