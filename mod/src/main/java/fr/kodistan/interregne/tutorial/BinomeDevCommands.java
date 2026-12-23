package fr.kodistan.interregne.tutorial;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.membres.JoueursVus;
import fr.kodistan.interregne.politics.membres.Membres;
import fr.kodistan.interregne.politics.membres.MembresData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;
import java.util.UUID;

/**
 * {@code /interregne dev binome creer|accepter <nom>}, ops only, for the games a referee plays with a naive player (one
 * client only, so no real second player): a stand-in player of that name, offline profile, becomes « seen » by the server
 * so he is in the list of players to invite; {@code accepter} also makes him accept the invitation waiting for him. The
 * answer goes to whoever typed it, never to the player (the referee's tool runs it with its output suppressed).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class BinomeDevCommands
{
    private BinomeDevCommands()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("interregne")
          .then(Commands.literal("dev").requires(source -> source.hasPermission(2))
            .then(Commands.literal("binome")
              .then(Commands.literal("creer").then(Commands.argument("nom", StringArgumentType.word()).executes(c -> creer(c, false))))
              .then(Commands.literal("accepter").then(Commands.argument("nom", StringArgumentType.word()).executes(c -> creer(c, true)))))));
    }

    private static int creer(final CommandContext<CommandSourceStack> context, final boolean accepter)
    {
        final CommandSourceStack source = context.getSource();
        final String nom = StringArgumentType.getString(context, "nom");
        final MinecraftServer server = source.getServer();
        final GameProfile profil = vu(server, nom);
        if (!accepter)
        {
            source.sendSuccess(() -> Component.literal(nom + " est un joueur vu."), false);
            return 1;
        }
        final String refus = accepter(server, profil);
        if (refus != null)
        {
            source.sendFailure(Component.literal(nom + " : " + refus));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(nom + " a accepté l'invitation."), false);
        return 1;
    }

    /**
     * The stand-in player of this name, added to the players seen (an offline profile: the same name, the same uuid).
     */
    public static GameProfile vu(final MinecraftServer server, final String nom)
    {
        final GameProfile profil = new GameProfile(UUIDUtil.createOfflinePlayerUUID(nom), nom);
        JoueursVus.get(server).vu(profil, Membres.now());
        return profil;
    }

    /**
     * The stand-in player accepts the first invitation waiting for him.
     *
     * @return why not, or null once he is a member.
     */
    public static String accepter(final MinecraftServer server, final GameProfile profil)
    {
        final UUID uuid = profil.getId();
        final List<MembresData.Invitation> recues = MembresData.get(server).recues(uuid, Membres.now());
        if (recues.isEmpty())
        {
            return "aucune invitation en attente.";
        }
        final ServerPlayer joueur = FakePlayerFactory.get(server.overworld(), profil);
        return Membres.accepter(joueur, recues.get(0).id);
    }
}
