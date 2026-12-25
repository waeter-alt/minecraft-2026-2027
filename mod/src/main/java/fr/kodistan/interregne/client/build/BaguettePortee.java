package fr.kodistan.interregne.client.build;

import com.ldtteam.structurize.items.ItemBuildTool;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.util.ColonyUtils;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.colony.ClientFondation;
import fr.kodistan.interregne.client.colony.VilleJoueur;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.music.CityZone;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

/**
 * {@link RegleBaguette} for the player where he stands. The client's word is enough: the server refuses on its own whatever
 * is placed out of a town.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class BaguettePortee
{
    private BaguettePortee()
    {
    }

    /** Whether the wand opens here; when it does not, the line over the hotbar says why. */
    public static boolean ouvre()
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
        final CityZone cite = ClientMusic.cityZone();
        final FondationLimites.Refus fondation = ville ? null : ClientFondation.refus(minecraft.level, ici.getX(), ici.getZ());
        return RegleBaguette.refus(new RegleBaguette.Lieu(minecraft.player.isCreative(), ville, constructible(ici.getX(), ici.getZ()),
          cite != null && cite.contains(minecraft.level.dimension().location().toString(), ici.getX(), ici.getZ(), false),
          ville(ici.getX(), ici.getZ()) != null, fondation == null ? null : fondation.phrase()));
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

    /**
     * The town the wand works for from {@code at}: the one he stands in when he may build there (an admin may anywhere), else
     * his own, or null. Never merely the closest: a player without a town who had once crossed another's saw « Bâti » on the
     * town hall, wherever he went, and could not found his own.
     */
    @Nullable
    public static IColonyView villeDe(final BlockPos at)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null)
        {
            return null;
        }
        if (minecraft.player.isCreative() || droit(at.getX(), at.getZ()))
        {
            final IColonyView ici = ville(at.getX(), at.getZ());
            if (ici != null)
            {
                return ici;
            }
        }
        return VilleJoueur.ville() instanceof final IColonyView sienne ? sienne : null;
    }

    /** Whether a player without a town may look at this column from above: not at another town. */
    static boolean survolable(final double x, final double z)
    {
        return ville((int) Math.floor(x), (int) Math.floor(z)) == null;
    }

    private static boolean droit(final int x, final int z)
    {
        final IColonyView colony = ville(x, z);
        return colony != null && colony.getPermissions().hasPermission(Minecraft.getInstance().player, Action.PLACE_BLOCKS);
    }

    /**
     * The town owning this column, or null for none or for a chunk that is not loaded. The view decides: the client never
     * forgets the lands of a town that is gone. (And not getColonyByWorld: it only answers on the server.)
     */
    @Nullable
    private static IColonyView ville(final int x, final int z)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.level.hasChunk(x >> 4, z >> 4))
        {
            return null;
        }
        final int id = ColonyUtils.getOwningColony(minecraft.level.getChunk(x >> 4, z >> 4));
        return id == 0 ? null : IColonyManager.getInstance().getColonyView(id, minecraft.level.dimension());
    }

    /**
     * On a block of another town MineColonies refuses the click before the wand is used, in singleplayer on the client too:
     * the wand answers all the same. What a mod of ours already opened with this click is a success, and stays.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onBlocRefuse(final PlayerInteractEvent.RightClickBlock event)
    {
        if (event.isCanceled() && event.getLevel().isClientSide() && event.getHand() == InteractionHand.MAIN_HAND
              && event.getCancellationResult() != InteractionResult.SUCCESS && event.getItemStack().getItem() instanceof ItemBuildTool
              && ville(event.getPos().getX(), event.getPos().getZ()) != null)
        {
            BuildMode.open();
        }
    }
}
