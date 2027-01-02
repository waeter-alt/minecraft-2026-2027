package fr.kodistan.interregne.arena.match;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.arena.ArenaAirdrops;
import fr.kodistan.interregne.arena.ArenaCommands;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The match screen's server side hooks, registered once through {@code ArenaRegistries}. */
public final class ArenaMatchParts
{
    /** What {@code /arene dev match} can put on the screen, and {@code etat}, which says what was sent. */
    public static final List<String> STATES = List.of("repos", "preavis", "actif", "libre", "moi", "ennemi", "pris", "largage", "coffre", "etat");

    private ArenaMatchParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ArenaEvents.addStateProvider(ArenaMatchInfo::fill);
        ArenaCommands.addDev("match", () -> Commands.literal("match")
          .then(Commands.argument("etat", StringArgumentType.word())
            .suggests((context, builder) -> SharedSuggestionProvider.suggest(STATES, builder))
            .executes(ArenaMatchParts::dev)));
    }

    private static int dev(final CommandContext<CommandSourceStack> context)
    {
        final String state = StringArgumentType.getString(context, "etat");
        final ServerPlayer player = ArenaCommands.devPlayer(context);
        if (player == null)
        {
            return 0;
        }
        final String refusal = put(player, state);
        if (refusal != null)
        {
            context.getSource().sendFailure(Component.literal(refusal));
            return 0;
        }
        ArenaCommands.devLog(context.getSource(), "écran de match " + state);
        context.getSource().sendSuccess(() -> Component.literal(
          state.equals("etat") ? ArenaEvents.state(player).toString() : "Écran de match : " + state), false);
        return 1;
    }

    /**
     * The open arena brought for real to what the match screen shows as {@code state}.
     *
     * @return null when done, or why not
     */
    @Nullable
    public static String put(final ServerPlayer player, final String state)
    {
        final ArenaDefinition arena = Arenas.get(ArenaSessions.arenaOf(player));
        if (arena == null)
        {
            return "Aucune arène ouverte";
        }
        final ServerLevel level = player.serverLevel();
        return switch (state)
        {
            case "repos" ->
            {
                final ArenaEventClock.Status status = ArenaEvents.status();
                yield status.running() ? ArenaEvents.force(player.server, status.event(), ArenaEventClock.Phase.END) : null;
            }
            case "preavis" -> event(player, ArenaEventClock.Phase.WARNING);
            case "actif" -> event(player, ArenaEventClock.Phase.ACTIVE);
            case "libre" -> objective(level, arena, null);
            case "pris" -> objective(level, arena, player);
            case "moi" -> ArenaObjectives.halfTaken(level, arena, player, false) ? null : "Pas de cercle à prendre dans cette arène";
            case "ennemi" -> ArenaObjectives.halfTaken(level, arena, player, true) ? null : "Pas de cercle à prendre dans cette arène";
            case "largage" -> ArenaAirdrops.launch(level, arena) != null ? null : "Pas de zone de largage chargée";
            case "coffre" -> ArenaAirdrops.place(level, arena, player.blockPosition().relative(player.getDirection(), 3), true) != null ? null
              : "Coffre non posé";
            case "etat" -> null;
            default -> "Inconnu : " + state + " (" + String.join(", ", STATES) + ")";
        };
    }

    /** The arena's own event, the first of the clock. */
    @Nullable
    private static String event(final ServerPlayer player, final ArenaEventClock.Phase phase)
    {
        final List<String> events = ArenaEvents.eventIds();
        return events.isEmpty() ? "Aucun événement dans cette arène" : ArenaEvents.force(player.server, events.getFirst(), phase);
    }

    @Nullable
    private static String objective(final ServerLevel level, final ArenaDefinition arena, @Nullable final ServerPlayer capturer)
    {
        final var objectives = ArenaLayouts.get(arena).objectives();
        return !objectives.isEmpty() && ArenaObjectives.trigger(level, arena, objectives.getFirst().id(), capturer) ? null
          : "Aucun objectif dans cette arène";
    }
}
