package fr.kodistan.interregne.arena.giant;

import fr.kodistan.interregne.arena.ArenaBonuses;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Function;

/**
 * The giant's GeckoLib animatable (docs/oneshot/arenes-geant-conception.md, 4.2): one for every player under the Rage,
 * each one animated under its entity id. Common class with no client reference: what a giant is doing is read through
 * {@link #setState}, posed by the client, like {@code ArenaBatItem.setFoil}. On a dedicated server it is never asked.
 */
public final class GiantAnimatable implements GeoReplacedEntity
{
    public static final GiantAnimatable INSTANCE = new GiantAnimatable();

    public static final String LOCOMOTION = "locomotion";
    public static final String ACTION = "action";
    /** Length of {@code frappe} (0.6 s): the strike shows that long after a slam, then the breath. */
    public static final int SLAM_ANIM_TICKS = 12;

    private static final String ANIM = "animation.geant.";
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop(ANIM + "repos");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop(ANIM + "marche");
    private static final RawAnimation CHARGE = RawAnimation.begin().thenLoop(ANIM + "charge");
    private static final RawAnimation SLAM = RawAnimation.begin().thenPlayAndHold(ANIM + "frappe");
    private static final RawAnimation BREATH = RawAnimation.begin().thenLoop(ANIM + "souffle");
    /** Index = side ({@link GiantNumbers#SIDE_RIGHT}, {@link GiantNumbers#SIDE_LEFT}) * 2 + variant. */
    private static final String[] SWEEPS = {"balayage_droit_1", "balayage_droit_2", "balayage_gauche_1", "balayage_gauche_2"};

    /**
     * What a giant is doing, as the client knows it.
     *
     * @param slamming within {@link #SLAM_ANIM_TICKS} of its slam
     */
    public record State(boolean charging, boolean slamming, boolean breathing)
    {
        public static final State NONE = new State(false, false, false);
    }

    private static volatile Function<Entity, State> state = entity -> State.NONE;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private GiantAnimatable()
    {
    }

    /**
     * Whether the breath shows. The server's breath (1 s) starts with the slam, so after the 0.6 s strike only 0.4 s of
     * it was left to see: the breath animation now plays a full {@link GiantNumbers#BREATH_TICKS} after the strike, a
     * little past the server's lock (a new charge takes over at once, it is tested first).
     */
    public static boolean breathShows(final boolean breathing, final long now, final long slamAt)
    {
        return breathing || slamAt >= 0 && now - slamAt < SLAM_ANIM_TICKS + GiantNumbers.BREATH_TICKS;
    }

    /** From the client, once. */
    public static void setState(final Function<Entity, State> function)
    {
        state = function;
    }

    /** Under the Rage: the Rage's scale modifier, an attribute the game syncs to every client that sees the player. */
    public static boolean isGiant(final Entity entity)
    {
        if (!(entity instanceof LivingEntity living))
        {
            return false;
        }
        final AttributeInstance scale = living.getAttribute(Attributes.SCALE);
        return scale != null && scale.hasModifier(ArenaBonuses.RAGE_SIZE);
    }

    /** The triggerable sweep of that side and variant, as the server drew them. */
    public static String sweep(final int side, final int variant)
    {
        final int s = side == GiantNumbers.SIDE_LEFT ? 1 : 0;
        return SWEEPS[s * 2 + Math.floorMod(variant, 2)];
    }

    @Override
    public EntityType<?> getReplacingEntityType()
    {
        return EntityType.PLAYER;
    }

    @Override
    public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
    {
        final AnimationController<GiantAnimatable> action = new AnimationController<>(this, ACTION, 2, this::action);
        for (final String sweep : SWEEPS)
        {
            action.triggerableAnim(sweep, RawAnimation.begin().thenPlay(ANIM + sweep));
        }
        controllers.add(new AnimationController<>(this, LOCOMOTION, 4, this::locomotion));
        controllers.add(action);
    }

    private PlayState locomotion(final AnimationState<GiantAnimatable> animation)
    {
        return animation.setAndContinue(animation.isMoving() ? WALK : IDLE);
    }

    /** Charge, strike and breath are states; the sweeps are triggered by the client at each sweep it is told of. */
    private PlayState action(final AnimationState<GiantAnimatable> animation)
    {
        final Entity entity = animation.getData(DataTickets.ENTITY);
        final State now = entity == null ? State.NONE : state.apply(entity);
        if (now.charging())
        {
            return animation.setAndContinue(CHARGE);
        }
        if (now.slamming())
        {
            return animation.setAndContinue(SLAM);
        }
        if (now.breathing())
        {
            return animation.setAndContinue(BREATH);
        }
        return PlayState.STOP;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache()
    {
        return cache;
    }
}
