package fr.kodistan.interregne.arena.build;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.arena.ArenaCommands;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The lent builds' hooks and listeners, registered once through {@code ArenaRegistries}. */
public final class ArenaBuildParts
{
    private ArenaBuildParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ArenaBuildEffects.register(modBus);
        ArenaSessions.addExitHook(ArenaBuildLoan::clear);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> ArenaBuildLoan.tick(event.getServer()));
        // After the arena's own reconciliation, which decides whether the player is still in a game
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerEvent.PlayerLoggedInEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                if (ArenaSessions.inGame(player))
                {
                    ArenaSessions.safely(player, "build à la connexion", () -> ArenaBuildLoan.reapply(player));
                }
                else
                {
                    ArenaBuildLoan.forget(player.getUUID());
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> ArenaBuildLoan.reset());
        ArenaCommands.addDev("build", () -> Commands.literal("build")
          .then(Commands.argument("id", StringArgumentType.word())
            .suggests((context, builder) -> SharedSuggestionProvider.suggest(ArenaBuilds.all().stream().map(ArenaBuild::id), builder))
            .executes(context -> lend(context, 1))
            .then(Commands.argument("niveau", IntegerArgumentType.integer(1, ArenaBuild.NIVEAU_MAX))
              .executes(context -> lend(context, IntegerArgumentType.getInteger(context, "niveau"))))));
    }

    /** /arene dev build &lt;id&gt; [1|2]: the build at once, anywhere in the arena, whether unlocked or not. */
    private static int lend(final CommandContext<CommandSourceStack> context, final int niveau)
    {
        final ServerPlayer player = ArenaCommands.devPlayer(context);
        if (player == null)
        {
            return 0;
        }
        final String id = StringArgumentType.getString(context, "id");
        final ArenaBuild build = ArenaBuilds.get(id);
        if (build == null)
        {
            context.getSource().sendFailure(Component.literal("Build inconnu : " + id));
            return 0;
        }
        ArenaCommands.devLog(context.getSource(), "build " + id + " niveau " + niveau);
        ArenaBuildLoan.apply(player, build, niveau);
        context.getSource().sendSuccess(() -> Component.literal("Build " + id + ", niveau " + niveau), false);
        return 1;
    }
}
