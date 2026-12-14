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
 * the cape's dashes go through the same velocity and grow with it. The hop out of the water does not: the cape sets it
 * from its own velocity.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class AbyssesSwimBoost
{
    private static boolean looked;
    @Nullable
    private static Boost boost;

    private AbyssesSwimBoost()
    {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onClientTick(final ClientTickEvent.Pre event)
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
        {
            return;
        }
        final double factor = favoured() ? Config.ARENA_ABYSSES_CAPE_SWIM_FACTOR.get() : 1;
        if (!looked && factor != 1)
        {
            looked = true;
            try
            {
                boost = new Boost(Swim.of(Class.forName("fr.atelier.grappin.CapeClient$Nage")));
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                giveUp(e);
            }
        }
        if (boost == null)
        {
            return;
        }
        try
        {
            // Also without the Favour: it may end on the very tick the cape lets go
            final Vec3 velocity = boost.after(factor, player.getDeltaMovement(), player.isInWater());
            if (velocity != null)
            {
                player.setDeltaMovement(velocity);
            }
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            giveUp(e);
        }
    }

    private static void giveUp(final Exception e)
    {
        boost = null;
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
         * never from the player's velocity: set again while the cape drives, or does not tick, it does not pile up.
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

    /** Follows our factor from one tick of the cape to the next, to take it back off when the cape lets go. */
    public static final class Boost
    {
        private final Swim swim;
        /** The factor in the velocity the player was left with last tick, 1 for none. */
        private double carried = 1;

        public Boost(final Swim swim)
        {
            this.swim = swim;
        }

        /**
         * The velocity to give the player after the cape's tick, null to leave it alone; {@code factor} is 1 without the
         * Favour. The cape starts again from the player's velocity: left boosted when it lets go in the water, the factor
         * would pile up at each press of forward. Out of the water it is left as it is, so that the hop keeps its height.
         */
        @Nullable
        public Vec3 after(final double factor, final Vec3 velocity, final boolean inWater) throws IllegalAccessException
        {
            final boolean drives = swim.active().getBoolean(null);
            final double left = carried;
            carried = drives ? factor : 1;
            if (drives)
            {
                return factor == 1 ? null : swim.boosted(factor);
            }
            return inWater && left != 1 ? velocity.scale(1 / left) : null;
        }
    }
}
