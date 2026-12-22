package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaBatParts;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.parts.BatClientParts;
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
 *   <li>{@code arene-hud-batte-epaule}: the same in Shoulder Surfing's view, looking at the ground close by with its
 *   crosshair made dynamic, so that the crosshair (and the circle with it) leaves the middle.</li>
 *   <li>{@code arene-hud-batte-rouge}: shoulder view, the last seconds (red).</li>
 *   <li>{@code arene-hud-homerun}: « HOME RUN » in big over the crosshair, as at a hit (the bat is gone then).</li>
 *   <li>{@code arene-hud-charge}: the charge gauge, empty, yellow and full (red, shaking): {@code -vide}, {@code -jaune},
 *   {@code -pleine}.</li>
 * </ul>
 * {@code arene-hud-batte} as a spec adds all four. The view, the pitch and Shoulder Surfing's crosshair type are put
 * back by the next normal target; the crosshair type is only changed in memory, never saved.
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
                targets.add(homeRun());
            }
            case "arene-hud-batte-epaule" -> targets.add(target(spec, true, 360));
            case "arene-hud-batte-rouge" -> targets.add(target(spec, true, 99));
            case "arene-hud-homerun" -> targets.add(homeRun());
            case "arene-hud-charge" ->
            {
                targets.add(charge("arene-hud-charge-vide", 0));
                targets.add(charge("arene-hud-charge-jaune", 0.7));
                targets.add(charge("arene-hud-charge-pleine", 1));
            }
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
            // Looking down at the ground a few blocks away: the side offset of the camera then shows on the crosshair
            player.setXRot(shoulder ? 50F : 0F);
            player.xRotO = player.getXRot();
            // The settle ticks run before the capture: counted in, so the time shown is the one wanted
            ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "fermee"),
              new ArenaStatePayload("", 0, 0, true, 2, 12, List.of(), ticksLeft + 30, TOTAL, "guerrier"), 60_000);
            Announcer.demo(null, 0, List.of());
            BatClientParts.demoHomeRun(false);
            BatClientParts.demoCharge(Double.NaN);
        });
    }

    /** The charge gauge beside the crosshair (demande du 2026-12-12), normal view, bat in hand. */
    private static UiScenarios.Target charge(final String name, final double charge)
    {
        final UiScenarios.Target base = target(name, false, 360);
        return new UiScenarios.Target(name, base.settleTicks(), () -> {
            base.open().run();
            BatClientParts.demoCharge(charge);
        });
    }

    /** Right after a hit: the bat is broken, the circle gone, the text held at its full size. */
    private static UiScenarios.Target homeRun()
    {
        return new UiScenarios.Target("arene-hud-homerun", 20, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            mc.options.pauseOnLostFocus = false;
            final LocalPlayer player = mc.player;
            player.getActiveEffectsMap().clear();
            player.getInventory().setItem(player.getInventory().selected, ItemStack.EMPTY);
            view(mc, false);
            player.setXRot(0F);
            player.xRotO = 0F;
            ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "fermee"),
              new ArenaStatePayload("", 0, 0, true, 2, 12, List.of(), 0, TOTAL, "guerrier"), 60_000);
            Announcer.demo(null, 0, List.of());
            BatClientParts.demoHomeRun(true);
            BatClientParts.demoCharge(Double.NaN);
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
        /** The player's own crosshair type, put back after the shoulder shots. */
        private static Object saved;

        static void set(final boolean shoulder)
        {
            com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing.getInstance().changePerspective(shoulder
              ? com.github.exopandora.shouldersurfing.api.client.Perspective.SHOULDER_SURFING
              : com.github.exopandora.shouldersurfing.api.client.Perspective.FIRST_PERSON);
            dynamicCrosshair(shoulder);
        }

        /**
         * In the pack's ADAPTIVE mode a melee item keeps the crosshair in the middle, which would prove nothing: for the
         * capture it is made DYNAMIC (moves with what is aimed at), in memory only. Reflection on the mod's internals, so
         * a failure only leaves the capture as it is.
         */
        @SuppressWarnings({"unchecked", "rawtypes"})
        private static void dynamicCrosshair(final boolean dynamic)
        {
            try
            {
                final Object client = Class.forName("com.github.exopandora.shouldersurfing.config.Config").getField("CLIENT").get(null);
                final Object crosshair = client.getClass().getMethod("getCrosshairConfig").invoke(client);
                final java.lang.reflect.Field field = crosshair.getClass().getDeclaredField("crosshairType");
                field.setAccessible(true);
                final net.neoforged.neoforge.common.ModConfigSpec.ConfigValue value =
                  (net.neoforged.neoforge.common.ModConfigSpec.ConfigValue) field.get(crosshair);
                if (dynamic)
                {
                    if (saved == null)
                    {
                        saved = value.get();
                    }
                    value.set(com.github.exopandora.shouldersurfing.api.client.CrosshairType.DYNAMIC);
                }
                else if (saved != null)
                {
                    value.set(saved);
                    saved = null;
                }
            }
            catch (final ReflectiveOperationException | RuntimeException | LinkageError e)
            {
                fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot batte : type de viseur de Shoulder Surfing non modifiable", e);
            }
        }
    }
}
