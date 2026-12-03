package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaBatParts;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.util.List;

/**
 * UiShot captures of the bat (T10): the circle around the crosshair, with the bat in hand.
 * <ul>
 *   <li>{@code arene-hud-batte}: normal view, 18 s left out of 30 (orange).</li>
 *   <li>{@code arene-hud-batte-epaule}: the same in Shoulder Surfing's view, where the crosshair may leave the middle.</li>
 *   <li>{@code arene-hud-batte-rouge}: shoulder view, the last seconds (red).</li>
 * </ul>
 * {@code arene-hud-batte} as a spec adds all three. The view is put back in first person by the next normal target.
 */
public final class BatShots
{
    private static final int TOTAL = 600;

    private BatShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "arene-hud-batte" ->
            {
                targets.add(target("arene-hud-batte", false, 360));
                targets.add(target("arene-hud-batte-epaule", true, 360));
                targets.add(target("arene-hud-batte-rouge", true, 99));
            }
            case "arene-hud-batte-epaule" -> targets.add(target(spec, true, 360));
            case "arene-hud-batte-rouge" -> targets.add(target(spec, true, 99));
            default ->
            {
                return false;
            }
        }
        return true;
    }

    /** The settle time lets Shoulder Surfing's camera ease to its place; the red one still has its seconds left at capture. */
    private static UiScenarios.Target target(final String name, final boolean shoulder, final int ticksLeft)
    {
        return new UiScenarios.Target(name, 20, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            mc.options.pauseOnLostFocus = false;
            final LocalPlayer player = mc.player;
            player.getActiveEffectsMap().clear();
            // Only on this client, for the look: the server never hears of it
            player.getInventory().setItem(player.getInventory().selected, new ItemStack(ArenaBatParts.BAT.get()));
            view(mc, shoulder);
            // The settle ticks run before the capture: counted in, so the time shown is the one wanted
            ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "fermee"),
              new ArenaStatePayload("", 0, 0, true, 2, 12, List.of(), ticksLeft + 30, TOTAL, "guerrier"), 60_000);
            Announcer.demo(null, 0, List.of());
        });
    }

    private static void view(final Minecraft mc, final boolean shoulder)
    {
        if (ModList.get().isLoaded("shouldersurfing"))
        {
            Shoulder.set(shoulder);
        }
        else
        {
            mc.options.setCameraType(shoulder ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        }
    }

    /** Only loaded with Shoulder Surfing. */
    private static final class Shoulder
    {
        static void set(final boolean shoulder)
        {
            com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing.getInstance().changePerspective(shoulder
              ? com.github.exopandora.shouldersurfing.api.client.Perspective.SHOULDER_SURFING
              : com.github.exopandora.shouldersurfing.api.client.Perspective.FIRST_PERSON);
        }
    }
}
