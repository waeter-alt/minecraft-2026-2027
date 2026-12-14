package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;

/**
 * The Heart's Favour with the weighted cape on: the {@code donjon} mod's fast swim ({@code CapeClient$Nage}) sets the
 * player's velocity itself at every client tick, so Dolphin's Grace changes nothing. Run after it (LOWEST), this gives
 * the player the cape's own velocity times {@code arena.abysses.capeSwimFactor}. Read by reflection, the jar untouched;
 * the cape's dashes go through the same velocity and grow with it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class AbyssesSwimBoost
{
    private static boolean looked;
    @Nullable
    private static Swim swim;

    private AbyssesSwimBoost()
    {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onClientTick(final ClientTickEvent.Pre event)
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !favoured())
        {
            return;
        }
        if (!looked)
        {
            looked = true;
            try
            {
                swim = Swim.of(Class.forName("fr.atelier.grappin.CapeClient$Nage"));
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                giveUp(e);
            }
        }
        if (swim == null)
        {
            return;
        }
        try
        {
            final Vec3 boosted = swim.boosted(Config.ARENA_ABYSSES_CAPE_SWIM_FACTOR.get());
            if (boosted != null)
            {
                player.setDeltaMovement(boosted);
            }
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            giveUp(e);
        }
    }

    private static void giveUp(final Exception e)
    {
        swim = null;
        InterregneMod.LOGGER.warn("Abysses : nage de la cape lestée introuvable ({}), la Faveur du Cœur ne l'accélère pas", e.toString());
    }

    private static boolean favoured()
    {
        final ArenaStatePayload state = ClientArena.inArena() ? ClientArena.state() : null;
        return state != null && state.bonuses().stream()
                                  .anyMatch(bonus -> ArenaZoneBonuses.HEART.equals(bonus.type()) && ClientArena.ticksLeft(bonus.ticks()) > 0);
    }

    /** The static fields of the cape's swim: whether it drives the player, and the velocity it drives them at. */
    public record Swim(Field active, Field vx, Field vy, Field vz)
    {
        public static Swim of(final Class<?> nage) throws NoSuchFieldException
        {
            return new Swim(field(nage, "active"), field(nage, "vx"), field(nage, "vy"), field(nage, "vz"));
        }

        /**
         * The cape's velocity times {@code factor}, null when it does not drive the player. Taken from the cape's fields,
         * never from the player's velocity: applied twice, or while the cape does not tick, it does not pile up.
         */
        @Nullable
        public Vec3 boosted(final double factor) throws IllegalAccessException
        {
            return active.getBoolean(null) ? new Vec3(vx.getDouble(null) * factor, vy.getDouble(null) * factor, vz.getDouble(null) * factor) : null;
        }

        private static Field field(final Class<?> owner, final String name) throws NoSuchFieldException
        {
            final Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }
    }
}
