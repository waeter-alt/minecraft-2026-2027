package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * UiShot captures of the airdrops (T12).
 * <ul>
 *   <li>{@code arene-hud-annonce-largage}: « LARGAGE » shown in the middle, what it means under it, in an open arena.
 *   ({@code arene-hud-annonce} is the kill announcements' target, in HudShots.)</li>
 * </ul>
 */
public final class AirdropShots
{
    private AirdropShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (!"arene-hud-annonce-largage".equals(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-hud-annonce-largage", 0, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            // The capture window is rarely the focused one: without this, the pause menu comes back over the HUD
            mc.options.pauseOnLostFocus = false;
            mc.player.getActiveEffectsMap().clear();
            ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "ouverte"),
              new ArenaStatePayload("minecraft:arrow", 14, 20, false, 0, 12, List.of(), 0, 0, "base"), 60_000);
            Announcer.demo(Announcer.airdrop(), 900, List.of());
        }));
        return true;
    }
}
