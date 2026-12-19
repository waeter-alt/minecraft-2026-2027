package fr.kodistan.interregne.politics.membres;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.CommandEvent;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Set;

/**
 * The other ways MineColonies had to change who belongs to a town, shut for anyone but an operator: the old
 * Permissions packets, abandoning or deleting one's colony (see {@code MembresPortesMixin}) and the
 * {@code /mc colony addOfficer|setowner|setAbandoned|setRank|delete} commands (and their {@code minecolonies} alias).
 * A refused command gets Minecraft's standard « unknown command » answer, nothing of ours.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PortesFermees
{
    private static final String PERMISSIONS = "com.minecolonies.core.network.messages.PermissionsMessage$";
    private static final Set<String> MESSAGES = Set.of(
      "com.minecolonies.core.network.messages.server.colony.ColonyAbandonOwnMessage",
      "com.minecolonies.core.network.messages.server.colony.ColonyDeleteOwnMessage");
    private static final Set<String> COMMANDES = Set.of("addofficer", "setowner", "setabandoned", "setrank", "delete");

    private PortesFermees()
    {
    }

    /** Whether this MineColonies packet from this player is dropped. */
    public static boolean refuse(final Object message, @Nullable final ServerPlayer player)
    {
        if (player == null || player.hasPermissions(2))
        {
            return false;
        }
        final String name = message.getClass().getName();
        return name.startsWith(PERMISSIONS) || MESSAGES.contains(name);
    }

    /** Whether this command line is one of the shut MineColonies commands. */
    public static boolean commandeFermee(final String ligne)
    {
        final String[] mots = ligne.trim().replaceFirst("^/", "").split("\\s+");
        if (mots.length < 3)
        {
            return false;
        }
        final String racine = mots[0].toLowerCase(Locale.ROOT);
        return (racine.equals("mc") || racine.equals("minecolonies")) && mots[1].equalsIgnoreCase("colony") && COMMANDES.contains(mots[2].toLowerCase(Locale.ROOT));
    }

    @SubscribeEvent
    public static void onCommand(final CommandEvent event)
    {
        final CommandSourceStack source = event.getParseResults().getContext().getSource();
        if (source.hasPermission(2) || !(source.getEntity() instanceof ServerPlayer))
        {
            return;
        }
        if (commandeFermee(event.getParseResults().getReader().getString()))
        {
            event.setException(CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().create());
            event.setCanceled(true);
        }
    }
}
