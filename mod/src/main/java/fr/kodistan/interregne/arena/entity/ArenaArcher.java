package fr.kodistan.interregne.arena.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * A reinforcement archer (mod/docs/mode-pvp.md, 5.6): an {@link ArenaSoldier} that shoots instead of striking, with the
 * look of a level 3 archer of the war. Same owner, allies, targets and lifetime as the légionnaires.
 */
public class ArenaArcher extends ArenaSoldier implements RangedAttackMob
{
    private static final EntityDataAccessor<Boolean> AIMING = SynchedEntityData.defineId(ArenaArcher.class, EntityDataSerializers.BOOLEAN);

    private static final String ANIM = "animation.archere.";
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop(ANIM + "idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop(ANIM + "walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop(ANIM + "run");
    private static final RawAnimation AIM = RawAnimation.begin().thenLoop(ANIM + "aim");
    private static final RawAnimation SHOOT = RawAnimation.begin().thenPlay(ANIM + "shoot");
    private static final RawAnimation HIT = RawAnimation.begin().thenPlay(ANIM + "hit");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold(ANIM + "death");

    public ArenaArcher(final EntityType<? extends ArenaArcher> type, final Level level)
    {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes()
    {
        return Mob.createMobAttributes()
          .add(Attributes.MAX_HEALTH, 16)
          .add(Attributes.MOVEMENT_SPEED, 0.28)
          .add(Attributes.ATTACK_DAMAGE, 2)
          .add(Attributes.FOLLOW_RANGE, SEEK_RANGE);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        builder.define(AIMING, false);
    }

    @Override
    protected void registerAttackGoal()
    {
        goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0D, 20, 15.0F));
    }

    @Override
    public void tick()
    {
        super.tick();
        if (!level().isClientSide)
        {
            final boolean aiming = getTarget() != null;
            if (aiming != entityData.get(AIMING))
            {
                entityData.set(AIMING, aiming);
            }
        }
    }

    @Override
    public void performRangedAttack(final LivingEntity target, final float power)
    {
        final Arrow arrow = new Arrow(level(), this, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        final double dx = target.getX() - getX();
        final double dy = target.getY(0.3333333333333333D) - arrow.getY();
        final double dz = target.getZ() - getZ();
        final double flat = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + flat * 0.2D, dz, 1.6F, 4.0F);
        level().addFreshEntity(arrow);
        playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));
        triggerAnim("action", "shoot");
    }

    @Override
    public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
    {
        controllers.add(new AnimationController<>(this, "locomotion", 4, this::locomotion));
        controllers.add(new AnimationController<>(this, "action", 2, this::action).triggerableAnim("shoot", SHOOT));
    }

    private PlayState locomotion(final AnimationState<ArenaArcher> state)
    {
        if (isDeadOrDying())
        {
            return PlayState.STOP;
        }
        if (state.isMoving())
        {
            return state.setAndContinue(getDeltaMovement().horizontalDistanceSqr() > RUN_SPEED_SQ ? RUN : WALK);
        }
        return state.setAndContinue(IDLE);
    }

    private PlayState action(final AnimationState<ArenaArcher> state)
    {
        if (isDeadOrDying())
        {
            return state.setAndContinue(DEATH);
        }
        if (entityData.get(AIMING))
        {
            return state.setAndContinue(AIM);
        }
        if (hurtTime > 0)
        {
            return state.setAndContinue(HIT);
        }
        return PlayState.STOP;
    }
}
