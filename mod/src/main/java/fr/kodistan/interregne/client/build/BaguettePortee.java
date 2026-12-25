package fr.kodistan.interregne.client.build;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.util.ColonyUtils;
import fr.kodistan.interregne.client.colony.ClientFondation;
import fr.kodistan.interregne.client.colony.VilleJoueur;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.music.CityZone;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * {@link RegleBaguette} for the player where he stands. The client's word is enough: the server refuses on its own whatever
 * is placed out of a town.
 */
public final class BaguettePortee
{
    private BaguettePortee()
    {
    }

    /** Whether the wand opens here; when it does not, the line over the hotbar says why. */
    static boolean ouvre()
    {
        final String refus = refus();
        if (refus == null)
        {
            return true;
        }
        Minecraft.getInstance().player.displayClientMessage(Component.literal(refus), true);
        return false;
    }

    /** Why the wand stays closed where the player stands, or null. */
    @Nullable
    public static String refus()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
        {
            return null;
        }
        final BlockPos ici = minecraft.player.blockPosition();
        final boolean ville = VilleJoueur.aUneVille();
        final IColony sienne = ville ? VilleJoueur.ville() : null;
        final boolean memeMonde = sienne != null && sienne.getDimension().equals(minecraft.level.dimension());
        final BlockPos centre = memeMonde ? sienne.getCenter() : null;
        final CityZone cite = ClientMusic.cityZone();
        final FondationLimites.Refus fondation = ville ? null : ClientFondation.refus(minecraft.level, ici.getX(), ici.getZ());
        return RegleBaguette.refus(new RegleBaguette.Lieu(minecraft.player.isCreative(), ville ? nom(sienne) : null, constructible(ici.getX(), ici.getZ()),
          centre == null ? null : (int) Math.round(Math.hypot(ici.getX() - centre.getX(), ici.getZ() - centre.getZ())),
          cite != null && cite.contains(minecraft.level.dimension().location().toString(), ici.getX(), ici.getZ(), false),
          proprietaire(ici.getX(), ici.getZ()) != 0, fondation == null ? null : fondation.phrase()));
    }

    private static String nom(@Nullable final IColony sienne)
    {
        final String nom = ClientTutorial.nomVille();
        return !nom.isEmpty() || sienne == null ? nom : sienne.getName();
    }

    /** Whether this column, or one {@link RegleBaguette#MARGE} blocks around it, is land where the player may build. */
    static boolean constructible(final double x, final double z)
    {
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                if (droit((int) Math.floor(x) + dx * RegleBaguette.MARGE, (int) Math.floor(z) + dz * RegleBaguette.MARGE))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean droit(final int x, final int z)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final int id = proprietaire(x, z);
        final IColony colony = id == 0 ? null : IColonyManager.getInstance().getColonyByWorld(id, minecraft.level);
        return colony != null && colony.getPermissions().hasPermission(minecraft.player, Action.PLACE_BLOCKS);
    }

    /** The town owning this column, 0 for none or for a chunk that is not loaded. */
    private static int proprietaire(final int x, final int z)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level.hasChunk(x >> 4, z >> 4) ? ColonyUtils.getOwningColony(minecraft.level.getChunk(x >> 4, z >> 4)) : 0;
    }
}
