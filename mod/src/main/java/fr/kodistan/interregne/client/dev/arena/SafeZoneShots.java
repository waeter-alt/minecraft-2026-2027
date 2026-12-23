package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * UiShot captures of the safe zones ({@code arene-zone-sure}): the bar above the hotbar with the PvP HUD around it,
 * at 12 s of 20 ({@code arene-zone-sure}), then in its last 2 seconds, red ({@code arene-zone-sure-fin}).
 */
public final class SafeZoneShots
{
    private SafeZoneShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (!spec.equals("arene-zone-sure"))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-zone-sure", 0, () -> zone(12 * 20)));
        targets.add(new UiScenarios.Target("arene-zone-sure-fin", 0, () -> zone(2 * 20)));
        return true;
    }

    private static void zone(final int ticksLeft)
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        mc.options.pauseOnLostFocus = false;
        mc.player.getActiveEffectsMap().clear();
        ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "ouverte"), new ArenaStatePayload("minecraft:arrow", 20, 20, false, 0, 0,
          List.of(), 0, 0, "archere"), 60_000);
        Announcer.demo(null, 0, List.of());
        GimmickHudLayer.demo(new ArenaGimmickPayload("portes", "", ArenaGimmickPayload.REST, 0, 0, List.of(), ArenaGimmickPayload.Bounty.NONE,
          ticksLeft, 20 * 20, new CompoundTag()));
    }
}
