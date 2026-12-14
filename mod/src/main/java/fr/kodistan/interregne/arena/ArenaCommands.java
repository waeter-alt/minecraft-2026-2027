package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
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
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.Supplier;

/**
 * /arene rejoindre|quitter for everyone; ouvrir|fermer|auto|importer|verifier : the admins' hand on the arenas (permission 2);
 * gimmick|largage|freekit : the admins' hand on the game under way (permission 2, logged).
 * /arene dev …: the development commands of the lot 2-4 features (permission 2, logged), each subcommand added by its
 * feature with {@link #addDev}, so that the features never edit this file.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaCommands
{
    /** Subcommands of /arene dev, by name: each makes its own literal (with its arguments) when the commands register. */
    private static final Map<String, Supplier<ArgumentBuilder<CommandSourceStack, ?>>> DEV = new ConcurrentSkipListMap<>();

    private ArenaCommands()
    {
    }

    /**
     * A subcommand of /arene dev. Called from a feature's parts, before the server starts.
     *
     * @param name    the word after {@code dev}
     * @param command a new {@code Commands.literal(name)} with its arguments and executes, at each registration
     */
    public static void addDev(final String name, final Supplier<ArgumentBuilder<CommandSourceStack, ?>> command)
    {
        DEV.put(name, command);
    }

    /** What a dev subcommand does goes to the server log, with who did it. */
    public static void devLog(final CommandSourceStack source, final String what)
    {
        InterregneMod.LOGGER.info("Arène, commande de développement par {} : {}", source.getTextName(), what);
    }

    /** The player who typed a dev subcommand, in an arena game; null after telling them why not. */
    @org.jetbrains.annotations.Nullable
    public static ServerPlayer devPlayer(final CommandContext<CommandSourceStack> context)
    {
        final ServerPlayer player = context.getSource().getPlayer();
        if (player == null || !ArenaSessions.inGame(player))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.not_in_game"));
            return null;
        }
        return player;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> dev()
    {
        final LiteralArgumentBuilder<CommandSourceStack> dev = Commands.literal("dev").requires(ArenaCommands::admin)
          .executes(context -> {
              context.getSource().sendSuccess(() -> DEV.isEmpty() ? Component.translatable("interregne.arena.dev.none")
                : Component.translatable("interregne.arena.dev.list", String.join(", ", DEV.keySet())), false);
              return DEV.size();
          });
        for (final Map.Entry<String, Supplier<ArgumentBuilder<CommandSourceStack, ?>>> entry : DEV.entrySet())
        {
            try
            {
                dev.then(entry.getValue().get());
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : commande de développement {} non enregistrée", entry.getKey(), e);
            }
        }
        return dev;
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("arene")
          .then(Commands.literal("rejoindre").executes(ArenaCommands::join))
          .then(Commands.literal("quitter").executes(ArenaCommands::leave))
          .then(Commands.literal("aide").requires(ArenaCommands::admin).executes(ArenaTestCommands::help))
          .then(Commands.literal("ouvrir").requires(ArenaCommands::admin).then(arena().executes(ArenaCommands::open)))
          .then(Commands.literal("fermer").requires(ArenaCommands::admin).executes(ArenaCommands::close))
          .then(Commands.literal("auto").requires(ArenaCommands::admin).executes(ArenaCommands::auto))
          .then(Commands.literal("importer").requires(ArenaCommands::admin).then(arena().executes(ArenaCommands::importArena)))
          .then(Commands.literal("verifier").requires(ArenaCommands::admin).then(arena().executes(ArenaCommands::verify)))
          .then(Commands.literal("gimmick").requires(ArenaCommands::admin).executes(ArenaCommands::gimmick))
          .then(Commands.literal("largage").requires(ArenaCommands::admin).executes(ArenaCommands::airdrop))
          .then(Commands.literal("freekit").requires(ArenaCommands::admin).executes(ArenaCommands::freeKits))
          .then(dev()));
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
            if (ArenaSessions.rescue(player))
            {
                context.getSource().sendSuccess(() -> Component.literal("Tu n'étais pas dans une partie : te voilà ramené hors de l'arène."), false);
                return 1;
            }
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

    /** The open arena the player is playing in; null after telling them why not. */
    @org.jetbrains.annotations.Nullable
    private static ArenaDefinition playedArena(final CommandContext<CommandSourceStack> context)
    {
        final ServerPlayer player = devPlayer(context);
        if (player == null)
        {
            return null;
        }
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        if (arena == null || !arena.id().equals(ArenaSessions.arenaOf(player)))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return null;
        }
        return arena;
    }

    static int gimmick(final CommandContext<CommandSourceStack> context)
    {
        final ArenaDefinition arena = playedArena(context);
        if (arena == null)
        {
            return 0;
        }
        final String event = ArenaEvents.startGimmick(context.getSource().getPlayer().serverLevel(), arena);
        if (event == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.command.no_gimmick"));
            return 0;
        }
        devLog(context.getSource(), "gimmick " + event + " dans " + arena.id());
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.command.gimmick",
          Component.translatable("interregne.arena.event." + event)), false);
        return 1;
    }

    /** An airdrop now in an open arena; a golden pedestal in a closed one, where the rare items come that way. */
    static int airdrop(final CommandContext<CommandSourceStack> context)
    {
        final ArenaDefinition arena = playedArena(context);
        if (arena == null)
        {
            return 0;
        }
        final ServerLevel level = context.getSource().getPlayer().serverLevel();
        final String done;
        if (arena.kind() == ArenaDefinition.Kind.OUVERTE)
        {
            done = ArenaAirdrops.launch(level, arena) == null ? null : "interregne.arena.dev.airdrop";
        }
        else if (ArenaPickups.hasGolden(arena))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.command.golden_already"));
            return 0;
        }
        else
        {
            done = ArenaPickups.forceGold(level, arena) ? "interregne.arena.gold_pedestal" : null;
        }
        if (done == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.command.no_airdrop"));
            return 0;
        }
        devLog(context.getSource(), "largage dans " + arena.id());
        context.getSource().sendSuccess(() -> Component.translatable(done), false);
        return 1;
    }

    /** Every kit free for everyone, until the arena closes or the command is typed again. */
    static int freeKits(final CommandContext<CommandSourceStack> context)
    {
        final String open = ArenaRuntime.open();
        if (open == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return 0;
        }
        final MinecraftServer server = context.getSource().getServer();
        final boolean free = !ArenaLoadout.freeKits();
        ArenaLoadout.setFreeKits(server, free);
        final Component message = Component.translatable(free ? "interregne.arena.command.freekit_on" : "interregne.arena.command.freekit_off");
        ArenaSessions.playersIn(server, open).forEach(player -> player.sendSystemMessage(message));
        devLog(context.getSource(), free ? "kits gratuits" : "kits de nouveau payants");
        context.getSource().sendSuccess(() -> message, false);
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
