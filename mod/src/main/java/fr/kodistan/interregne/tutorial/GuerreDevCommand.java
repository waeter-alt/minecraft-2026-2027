package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Test tool (operators only): {@code /interregne dev tuto guerre} marks every objective before the war act as paid, without
 * reward, for the caller's town, so a tester plays the war against the rival without the first hours of the tutorial.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class GuerreDevCommand
{
    private GuerreDevCommand()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("interregne")
          .then(Commands.literal("dev").requires(source -> source.hasPermission(2))
            .then(Commands.literal("tuto")
              .then(Commands.literal("guerre").executes(c -> guerre(c.getSource()))))));
    }

    private static int guerre(final CommandSourceStack source)
    {
        if (!(source.getEntity() instanceof ServerPlayer player))
        {
            source.sendFailure(Component.literal("À lancer par un joueur."));
            return 0;
        }
        final IColony colony = Tutorial.referenceColony(player);
        if (colony == null)
        {
            source.sendFailure(Component.literal("Pas de ville."));
            return 0;
        }
        final TutorialData data = TutorialData.get(player.server);
        final TutorialData.Colony entry = Tutorial.entry(player.server, colony);
        final TutorialData.Player joueur = data.player(player.getUUID());
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            if (objectif.acte() == Parcours.Acte.GUERRE || objectif.acte() == Parcours.Acte.DECOUVRIR || Parcours.FIN.equals(objectif.id()))
            {
                continue;
            }
            for (final Parcours.Tache tache : objectif.taches())
            {
                switch (tache.type())
                {
                    case ACTION -> data.act(entry, tache.cle());
                    case OUVRIR -> data.open(joueur, tache.cle());
                    case BATIR -> { }
                }
            }
            data.pay(entry, objectif.id());
        }
        Tutorial.syncColony(player.server, colony);
        final String pourquoi = Rivale.pourquoiPasDAssaut(player.server, colony);
        if (pourquoi != null)
        {
            source.sendFailure(Component.literal(pourquoi));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Tuto : la rivale arrive."), false);
        return 1;
    }
}
