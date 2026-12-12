package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.colony.IColony;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

/**
 * Where the second tutorial chantier (rival town, defence, attack) hooks in: called when a player finishes the colony
 * course (step {@link Parcours#FIN}). Empty in this chantier.
 */
public final class TutorialHooks
{
    public static final List<BiConsumer<ServerPlayer, IColony>> AFTER_PARCOURS = new CopyOnWriteArrayList<>();

    private TutorialHooks()
    {
    }

    public static void afterParcours(final ServerPlayer player, final IColony colony)
    {
        AFTER_PARCOURS.forEach(hook -> hook.accept(player, colony));
    }
}
