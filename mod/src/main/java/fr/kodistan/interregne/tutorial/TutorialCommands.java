package fr.kodistan.interregne.tutorial;

import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAccueil;
import fr.kodistan.interregne.network.TutorialActionPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /tuto passer|reprendre|rejouer|arenes}, for every player, no permission needed, with or without a colony. Outside a
 * screen the mouse is captured, so the HUD card can't carry a link: it shows this command instead (conception 4.3). A
 * player without a colony has no hub yet, and this is his only way to skip.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class TutorialCommands
{
    private TutorialCommands()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("tuto")
          .then(Commands.literal("passer").executes(c -> run(c, TutorialActionPayload.Kind.SKIP,
            "Tutoriel passé. Pour le reprendre : /tuto reprendre, ou hôtel de ville › Tutoriel.")))
          .then(Commands.literal("reprendre").executes(c -> run(c, TutorialActionPayload.Kind.RESUME,
            "Tutoriel repris.")))
          .then(Commands.literal("rejouer").executes(c -> run(c, TutorialActionPayload.Kind.REPLAY,
            "Les conseils reviennent. Ce qui est construit reste construit.")))
          .then(Commands.literal("arenes").executes(TutorialCommands::arenes)));
    }

    private static int arenes(final CommandContext<CommandSourceStack> context)
    {
        final CommandSourceStack source = context.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player))
        {
            source.sendFailure(Component.literal("À lancer par un joueur."));
            return 0;
        }
        final String done = ArenaAccueil.revoir(player)
          ? "L'accueil des arènes se rejoue."
          : "L'accueil des arènes reviendra à ta prochaine arrivée en arène.";
        source.sendSuccess(() -> Component.literal(done).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    private static int run(final CommandContext<CommandSourceStack> context, final TutorialActionPayload.Kind kind, final String done)
    {
        final CommandSourceStack source = context.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player))
        {
            source.sendFailure(Component.literal("À lancer par un joueur."));
            return 0;
        }
        Tutorial.handle(player, Tutorial.referenceColony(player), TutorialActionPayload.of(kind));
        source.sendSuccess(() -> Component.literal(done).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }
}
