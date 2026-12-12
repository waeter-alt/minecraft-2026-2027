package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaReinforcements;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Optional;
import java.util.UUID;

/**
 * A reinforcement légionnaire (mod/docs/mode-pvp.md, 5.6), dropped by a reinforcement banner. A plain creature of ours:
 * nothing of MineColonies in its hierarchy (the war's {@code EntLegionnaire} is a MineColonies raider, and those froze
 * the 2025 server). Owned by the player who planted the banner ({@link OwnableEntity}, which Spell Engine also reads),
 * allied to their arena colony through {@link #isAlliedTo} rather than a scoreboard team (an entity in a team stays
 * in scoreboard.dat by its UUID). Never saved; {@link ArenaReinforcements} takes it away after its time, at its owner's
 * exit and at the arena's closing. Looks like a level 3 légionnaire of the war (same GeckoLib files).
 */
public class ArenaSoldier extends PathfinderMob implements GeoEntity, OwnableEntity, ArenaEntity
{
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(ArenaSoldier.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final String ANIM = "animation.legionnaire.";
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop(ANIM + "idle");
    private static final RawAnimation READY = RawAnimation.begin().thenLoop(ANIM + "ready");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop(ANIM + "walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop(ANIM + "run");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlay(ANIM + "attack");
    private static final RawAnimation HIT = RawAnimation.begin().thenPlay(ANIM + "hit");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold(ANIM + "death");
    /** Above this squared horizontal speed, the run plays rather than the walk (as for the war troops). */
    protected static final double RUN_SPEED_SQ = 0.02D;
    /** How far a soldier looks for an enemy (mod/docs/mode-pvp.md, 5.6). */
    public static final double SEEK_RANGE = 24.0D;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** Server tick count at which it vanishes, 0 until it lands. */
    private int vanishAt;

    public ArenaSoldier(final EntityType<? extends ArenaSoldier> type, final Level level)
    {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes()
    {
        return Mob.createMobAttributes()
          .add(Attributes.MAX_HEALTH, 20)
          .add(Attributes.MOVEMENT_SPEED, 0.3)
          .add(Attributes.ATTACK_DAMAGE, 4)
          .add(Attributes.ARMOR, 4)
          .add(Attributes.FOLLOW_RANGE, SEEK_RANGE);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(0, new FloatGoal(this));
        registerAttackGoal();
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 5, true, false,
          target -> ArenaReinforcements.isEnemy(this, target)));
    }

    protected void registerAttackGoal()
    {
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2D, true));
    }

    /** Owner and vanishing time, set once by {@link ArenaReinforcements} as it lands. */
    public void enlist(final UUID owner, final int vanishAt)
    {
        entityData.set(OWNER, Optional.of(owner));
        this.vanishAt = vanishAt;
    }

    public int vanishAt()
    {
        return vanishAt;
    }

    @Nullable
    @Override
    public UUID getOwnerUUID()
    {
        return entityData.get(OWNER).orElse(null);
    }

    @Override
    protected void customServerAiStep()
    {
        super.customServerAiStep();
        // A target that turned ally, died in the arena or left the game is dropped (the target goal only rechecks distance)
        final LivingEntity target = getTarget();
        if (target != null && !ArenaReinforcements.isEnemy(this, target))
        {
            setTarget(null);
        }
    }

    /** The owner and their arena colony, the soldiers of both (see {@link ArenaReinforcements#allied}). */
    @Override
    public boolean isAlliedTo(final Entity other)
    {
        return ArenaReinforcements.allied(this, other) || super.isAlliedTo(other);
    }

    @Override
    public void swing(final InteractionHand hand, final boolean updateSelf)
    {
        super.swing(hand, updateSelf);
        if (!level().isClientSide)
        {
            triggerAnim("action", "attack");
        }
    }

    /** They come down from the sky. */
    @Override
    public boolean causeFallDamage(final float distance, final float multiplier, final DamageSource source)
    {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(final double distance)
    {
        return false;
    }

    @Override
    protected boolean shouldDropLoot()
    {
        return false;
    }

    @Override
    public boolean shouldDropExperience()
    {
        return false;
    }

    @Override
    public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
    {
        controllers.add(new AnimationController<>(this, "locomotion", 4, this::locomotion));
        controllers.add(new AnimationController<>(this, "action", 2, this::action).triggerableAnim("attack", ATTACK));
    }

    private PlayState locomotion(final AnimationState<ArenaSoldier> state)
    {
        if (isDeadOrDying())
        {
            return PlayState.STOP;
        }
        if (state.isMoving())
        {
            return state.setAndContinue(getDeltaMovement().horizontalDistanceSqr() > RUN_SPEED_SQ ? RUN : WALK);
        }
        return state.setAndContinue(isAggressive() ? READY : IDLE);
    }

    private PlayState action(final AnimationState<ArenaSoldier> state)
    {
        if (isDeadOrDying())
        {
            return state.setAndContinue(DEATH);
        }
        if (hurtTime > 0)
        {
            return state.setAndContinue(HIT);
        }
        return PlayState.STOP;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache()
    {
        return cache;
    }
}
