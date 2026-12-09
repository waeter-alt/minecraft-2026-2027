package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Damage rules of the lots 5 to 8 features (safe zones, traps, gimmicks), asked by {@link ArenaCombat} for every
 * damage to an arena player, after its own guards (same colony, the dead, spawn protection). A feature adds its rule
 * from its parts and never edits {@link ArenaCombat}.
 * <p>
 * A rule gets the whole source and picks which author it looks at: the direct one ({@code source.getDirectEntity()},
 * the player who hits in melee, the arrow) or the one {@link ArenaCombat#author} walks back to (a soldier's owner, a
 * projectile's shooter).
 */
public final class ArenaDamageRules
{
    /** Whether a damage to an arena player is cancelled. */
    @FunctionalInterface
    public interface Cancel
    {
        boolean cancels(ServerPlayer victim, DamageSource source);
    }

    /** A factor on a damage to an arena player: 1 leaves it as it is. */
    @FunctionalInterface
    public interface Scale
    {
        double factor(ServerPlayer victim, DamageSource source, float amount);
    }

    private static final List<Cancel> CANCELS = new CopyOnWriteArrayList<>();
    private static final List<Scale> SCALES = new CopyOnWriteArrayList<>();

    private ArenaDamageRules()
    {
    }

    public static void addCancel(final Cancel rule)
    {
        CANCELS.add(rule);
    }

    public static void addScale(final Scale rule)
    {
        SCALES.add(rule);
    }

    /** For the GameTests, which add rules of their own for the time of a test. */
    public static void remove(final Object rule)
    {
        CANCELS.remove(rule);
        SCALES.remove(rule);
    }

    /** Whether one of the rules cancels this damage; a rule that throws counts as not cancelling. */
    public static boolean cancel(final ServerPlayer victim, final DamageSource source)
    {
        for (final Cancel rule : CANCELS)
        {
            try
            {
                if (rule.cancels(victim, source))
                {
                    return true;
                }
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : règle de dégâts en échec", e);
            }
        }
        return false;
    }

    /** The damage once every factor is applied (never below zero). */
    public static float scale(final ServerPlayer victim, final DamageSource source, final float amount)
    {
        double result = amount;
        for (final Scale rule : SCALES)
        {
            try
            {
                result *= rule.factor(victim, source, amount);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : multiplicateur de dégâts en échec", e);
            }
        }
        return (float) Math.max(0, result);
    }
}
