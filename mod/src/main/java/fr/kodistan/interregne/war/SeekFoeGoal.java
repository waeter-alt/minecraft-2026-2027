package fr.kodistan.interregne.war;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * Proactive target pick for an assault troop with nothing to fight: the defender's guards first, then enemy players
 * ({@link WarAssaults#pickFoe}), within a bounded range so the band never wanders across the colony after a target.
 * Civilians and neutrals are left to HurtByTargetGoal: they only become targets by hitting first.
 */
class SeekFoeGoal extends Goal
{
    private static final int SCAN_EVERY = 10;

    private final AssaultTroop troop;
    private final double range;
    private LivingEntity found;
    /** Game time of the next search. Not tickCount: goals are only asked every other tick, and half of the troops never fell on it. */
    private long prochaine;

    SeekFoeGoal(final AssaultTroop troop, final double range)
    {
        this.troop = troop;
        this.range = range;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse()
    {
        final long now = troop.level().getGameTime();
        if (now < prochaine || troop.getColony() == null || troop.keepsChasing(troop.getTarget()))
        {
            return false;
        }
        prochaine = now + SCAN_EVERY;
        if (troop instanceof EntArcher && WarAssaults.archersIgnoreThreats())
        {
            return false;
        }
        found = WarAssaults.enRangs(troop.getColony()) ? null : WarAssaults.pickFoe(troop, range);
        return found != null;
    }

    @Override
    public void start()
    {
        troop.setTarget(found);
        found = null;
    }

    @Override
    public boolean canContinueToUse()
    {
        return false;
    }
}
