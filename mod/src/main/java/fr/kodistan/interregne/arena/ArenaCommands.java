package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;

/**
 * /arene rejoindre|quitter for everyone; ouvrir|fermer|auto|importer|verifier : the admins' hand on the arenas (permission 2).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaCommands
{
    private ArenaCommands()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("arene")
          .then(Commands.literal("rejoindre").executes(ArenaCommands::join))
          .then(Commands.literal("quitter").executes(ArenaCommands::leave))
          .then(Commands.literal("ouvrir").requires(ArenaCommands::admin).then(arena().executes(ArenaCommands::open)))
          .then(Commands.literal("fermer").requires(ArenaCommands::admin).executes(ArenaCommands::close))
          .then(Commands.literal("auto").requires(ArenaCommands::admin).executes(ArenaCommands::auto))
          .then(Commands.literal("importer").requires(ArenaCommands::admin).then(arena().executes(ArenaCommands::importArena)))
          .then(Commands.literal("verifier").requires(ArenaCommands::admin).then(arena().executes(ArenaCommands::verify))));
    }

    private static boolean admin(final CommandSourceStack source)
    {
        return source.hasPermission(2);
    }

    private static int join(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        final String refusal = ArenaSessions.enter(context.getSource().getPlayerOrException());
        if (refusal != null)
        {
            context.getSource().sendFailure(Component.literal(refusal));
            return 0;
        }
        return 1;
    }

    private static int leave(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        final ServerPlayer player = context.getSource().getPlayerOrException();
        if (!ArenaSessions.inGame(player))
        {
            context.getSource().sendFailure(Component.literal("Tu n'es pas dans l'arène."));
            return 0;
        }
        if (ArenaSessions.recentlyHit(player))
        {
            context.getSource().sendFailure(Component.literal("Tu as été frappé il y a moins de " + Config.ARENA_COMBAT_LOCK_SECONDS.get()
              + " s : pas de fuite en plein combat."));
            return 0;
        }
        return ArenaSessions.exit(player, true) ? 1 : 0;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> arena()
    {
        return Commands.argument("arene", StringArgumentType.word())
          .suggests((context, builder) -> SharedSuggestionProvider.suggest(Arenas.all().stream().map(ArenaDefinition::id), builder));
    }

    private static ArenaDefinition arena(final CommandContext<CommandSourceStack> context)
    {
        final String id = StringArgumentType.getString(context, "arene");
        final ArenaDefinition arena = Arenas.get(id);
        if (arena == null)
        {
            context.getSource().sendFailure(Component.literal("Arène inconnue : " + id + " (fichier absent ou invalide, voir le journal du serveur)"));
        }
        return arena;
    }

    private static int open(final CommandContext<CommandSourceStack> context)
    {
        final ArenaDefinition arena = arena(context);
        if (arena == null)
        {
            return 0;
        }
        final MinecraftServer server = context.getSource().getServer();
        if (!ArenaRuntime.openable(server, arena.id()))
        {
            context.getSource().sendFailure(Component.literal(arena.name() + " ne peut pas ouvrir : "
              + (arena.openable() ? "sa dimension manque sur le serveur" : "arène inactive ou sans ses 4 apparitions")));
            return 0;
        }
        return force(context, ArenaRotation.Forcing.open(arena.id()), arena.name() + " ouverte jusqu'au prochain /arene auto.");
    }

    private static int close(final CommandContext<CommandSourceStack> context)
    {
        return force(context, ArenaRotation.Forcing.CLOSED, "Toutes les arènes sont fermées jusqu'au prochain /arene auto.");
    }

    private static int auto(final CommandContext<CommandSourceStack> context)
    {
        return force(context, ArenaRotation.Forcing.AUTO, "Retour à la rotation : une arène par jour.");
    }

    private static int force(final CommandContext<CommandSourceStack> context, final ArenaRotation.Forcing forcing, final String message)
    {
        final MinecraftServer server = context.getSource().getServer();
        ArenaState.get(server).setForcing(forcing);
        ArenaRuntime.apply(server);
        context.getSource().sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private static int importArena(final CommandContext<CommandSourceStack> context)
    {
        final ArenaDefinition arena = arena(context);
        if (arena == null)
        {
            return 0;
        }
        final CommandSourceStack source = context.getSource();
        source.sendSuccess(() -> Component.literal(arena.name() + " : pose en cours…").withStyle(ChatFormatting.GRAY), true);
        ArenaRuntime.reimport(source.getServer(), arena, result -> {
            if (result.success())
            {
                source.sendSuccess(() -> Component.literal(arena.name() + " " + result.message()
                  + ". Détail : logs/interregne-arenes-import.txt").withStyle(ChatFormatting.GREEN), true);
            }
            else
            {
                source.sendFailure(Component.literal(arena.name() + " : " + result.message()));
            }
        });
        return 1;
    }

    private static int verify(final CommandContext<CommandSourceStack> context)
    {
        final ArenaDefinition arena = arena(context);
        if (arena == null)
        {
            return 0;
        }
        final CommandSourceStack source = context.getSource();
        final ServerLevel level = ArenaImporter.level(source.getServer(), arena);
        if (level == null)
        {
            source.sendFailure(Component.literal("Dimension " + arena.dimension() + " absente du serveur."));
            return 0;
        }
        if (source.getEntity() instanceof ServerPlayer player)
        {
            final ArenaDefinition.Placement spawn = arena.spawns().getFirst();
            player.teleportTo(level, spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), 0);
        }
        final List<String> problems = ArenaVerifier.check(level, arena);
        if (problems.isEmpty())
        {
            source.sendSuccess(() -> Component.literal(arena.name() + " : toutes les positions sont bonnes.").withStyle(ChatFormatting.GREEN), false);
            return 1;
        }
        source.sendFailure(Component.literal(arena.name() + " : " + problems.size() + " position(s) fautive(s)"));
        problems.forEach(problem -> source.sendSystemMessage(Component.literal(" - " + problem).withStyle(ChatFormatting.RED)));
        return 0;
    }
}
