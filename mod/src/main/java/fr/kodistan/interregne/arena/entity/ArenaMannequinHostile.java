package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The dummy that fights back (demande de Duncan du 2026-12-13): a zombie's chase and blows, without the zombie's noises.
 * Still an {@link ArenaMannequin}, so the arena takes it for a player of another colony. Like any mob, it leaves creative
 * and spectator players alone.
 */
public class ArenaMannequinHostile extends ArenaMannequin
{
    public static final String HOSTILE_NAME = "Mannequin hostile";

    /** A damage type of its own, which the difficulty does not scale: a peaceful test world must still be hit. */
    private static final ResourceKey<DamageType> BLOW =
      ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "mannequin_hostile"));

    public ArenaMannequinHostile(final EntityType<? extends ArenaMannequinHostile> type, final Level level)
    {
        super(type, level);
        setCustomName(Component.literal(HOSTILE_NAME));
    }

    public static AttributeSupplier.Builder hostileAttributes()
    {
        return Mob.createMobAttributes()
          .add(Attributes.MAX_HEALTH, 20)
          .add(Attributes.MOVEMENT_SPEED, 0.23)
          .add(Attributes.ATTACK_DAMAGE, 3)
          .add(Attributes.FOLLOW_RANGE, 35);
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, false));
        // Below the melee: at the same priority, looking would hold the head and the blows would never start
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    public void aiStep()
    {
        updateSwingTime();
        super.aiStep();
    }

    /** A mob leaves players alone on a peaceful difficulty; this one is there to be fought on any world. */
    @Override
    public boolean canAttack(final LivingEntity target)
    {
        return target.canBeSeenAsEnemy();
    }

    @Override
    public boolean doHurtTarget(final Entity target)
    {
        return target.hurt(damageSources().source(BLOW, this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
    }
}
