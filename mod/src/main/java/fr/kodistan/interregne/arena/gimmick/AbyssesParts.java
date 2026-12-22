package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.neoforged.bus.api.IEventBus;

/**
 * Registration of what the gimmick of Abysses adds, called once from {@code ArenaRegistries}: the capture listener that
 * lets the Heart's pulse out when its hill is taken. Its {@code /arene dev} triggers go through
 * {@code /arene dev gimmick pulsation|courants|respiration} ({@link AbyssesGimmick#devTrigger}).
 */
public final class AbyssesParts
{
    private AbyssesParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ArenaObjectives.addCaptureListener((level, arena, objective, where, winners) ->
          AbyssesGimmick.onCapture(level, arena, ArenaLayouts.get(arena), objective, where, winners));
    }
}
