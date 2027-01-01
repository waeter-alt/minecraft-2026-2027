package fr.kodistan.interregne.war;

import com.minecolonies.api.entity.mobs.AbstractEntityMinecoloniesRaider;
import com.minecolonies.api.entity.mobs.RaiderType;
import com.minecolonies.api.entity.pathfinding.IStuckHandler;
import com.minecolonies.core.entity.pathfinding.navigation.AbstractAdvancedPathNavigate;
import com.minecolonies.core.entity.pathfinding.navigation.PathingStuckHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.util.GeckoLibUtil;
import org.jetbrains.annotations.Nullable;

/**
 * Shared base for every assault troop ({@link EntLegionnaire}, {@link EntArcher}). Riding the raider base buys the
 * whole defense story for free (guards, citizens and threat tables already know how to fight a raider), and both
 * march/fight entirely under their own goals rather than MineColonies' MobAIRegistry (see
 * MobAiRegistryMixin; AssaultTroopRaiderMixin cuts the raider base tick's despawn, pass-through raid and thorns) — only the stuck handler, swim factor and skin faction are genuinely
 * shared between the two, which is what lives here.
 * <p>
 * Both troops are GeckoLib entities with a Blockbench model per upgrade level (1-5: same skeleton and same
 * animation file, a different look). In play a troop has the level of the garrison soldier it was, and his strength ({@link Force});
 * by hand, {@code /war debug troop-level}, the level wand or the {@code TroopLevel} NBT tag.
 * <p>
 * A troop spawned by hand (creative egg, {@code /summon}) has no colony and no raid event, which a MineColonies raider
 * cannot live with: its {@code aiStep} discards it ({@code registerWithColony}) or crashes the server on a null colony
 * ({@code onEnterChunk}), and {@code hurt} dereferences the colony too (see RaiderColonylessMixin). Such a "free"
 * troop runs the plain vanilla loop instead (see {@link #aiStep()}): it stands, defends itself, and is kept in the
 * save, which is all the test/creative use needs.
 */
public abstract class AssaultTroop extends AbstractEntityMinecoloniesRaider implements GeoEntity
{
    public static final int MAX_LEVEL = 5;

    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(AssaultTroop.class, EntityDataSerializers.INT);
    /** RGB of the attacking colony's color (its glowing outline); -1 for a free troop, which glows white. */
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(AssaultTroop.class, EntityDataSerializers.INT);

    /** Dev-only: level given to every troop spawned from now on (see {@code /war debug troop-level}). */
    private static int defaultLevel = 1;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final WallBreaker breaker = new WallBreaker(this);

    protected AssaultTroop(final EntityType<? extends AbstractEntityMinecoloniesRaider> type, final Level world)
    {
        super(type, world);
        this.setPersistenceRequired();
        this.entityData.set(LEVEL, defaultLevel);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        builder.define(LEVEL, 1);
        builder.define(COLOR, -1);
    }

    /** Upgrade level 1-5: its look, its strength and its bonuses ({@link Force}). */
    public int getTroopLevel()
    {
        return entityData.get(LEVEL);
    }

    public void setTroopLevel(final int level)
    {
        entityData.set(LEVEL, Math.max(1, Math.min(MAX_LEVEL, level)));
        if (!level().isClientSide && getColony() != null)
        {
            Force.equiper(this, getColony());
        }
    }

    /**
     * Tints the troop's glow with its colony's color, for who has no side in its assault (see {@link CampsVus}):
     * {@link #getColony()} is the defender, not the sender.
     */
    public void setSenderColor(final int rgb)
    {
        entityData.set(COLOR, rgb);
    }

    @Override
    public int getTeamColor()
    {
        final Integer camp = CampsVus.contour(this);
        if (camp != null)
        {
            return camp;
        }
        final int color = entityData.get(COLOR);
        return color < 0 ? super.getTeamColor() : color;
    }

    public static void setDefaultLevel(final int level)
    {
        defaultLevel = Math.max(1, Math.min(MAX_LEVEL, level));
    }

    /** A foe farther than this is let go: the band never strays far from the siege after a fleeing target. */
    private static final double LEASH_SQ = 32.0D * 32.0D;
    /** Chasing the same foe this long without landing a blow means it's out of reach (walled in, perched). */
    private static final int CHASE_GIVE_UP = 20 * 20;
    /** How long a foe given up on is ignored by the seek scans before being tried again. */
    private static final int SHUN_TICKS = 20 * 30;

    private int chasedId = -1;
    private int chaseSince;
    private int shunnedId = -1;
    private int shunnedUntil;

    /**
     * Whether this troop should keep fighting {@code target}: alive, within the leash, not behind the standing wall, and not a foe it has chased
     * for {@link #CHASE_GIVE_UP} ticks without landing a blow — that one is given up and shunned for a while, so a
     * guard out of reach can't pin the troop down and stall the assault.
     */
    public boolean keepsChasing(@Nullable final LivingEntity target)
    {
        if (target == null || !target.isAlive() || distanceToSqr(target) > LEASH_SQ || WarAssaults.derriereLeMur(this, target))
        {
            return false;
        }
        if (target.getId() != chasedId)
        {
            chasedId = target.getId();
            chaseSince = tickCount;
        }
        if (getLastHurtMob() == target && getLastHurtMobTimestamp() > chaseSince)
        {
            chaseSince = getLastHurtMobTimestamp();
        }
        if (tickCount - chaseSince > CHASE_GIVE_UP)
        {
            shunnedId = target.getId();
            shunnedUntil = tickCount + SHUN_TICKS;
            chasedId = -1;
            return false;
        }
        return true;
    }

    /** Neither moved, fought nor battered this long: it lost its way (see {@link WarAssaults}). */
    public static final int BLOQUE = 20 * 20;
    private Vec3 dernierPas;
    private int immobile;
    private int blocages;

    private BlockPos posteDe;
    private Vec3 poste;

    /** Put twice in a row on its way to this building without a blow: it strikes from where it has just been set down. */
    public void poster(final BlockPos hut)
    {
        posteDe = hut;
        poste = position();
    }

    /** Whether it strikes that building from here, however far the wall it aims at (set down inside, door shut, it never got out). */
    public boolean frappeDIci(final BlockPos hut)
    {
        return hut.equals(posteDe) && position().distanceToSqr(poste) < 9.0D;
    }

    private long remise = Long.MIN_VALUE / 2;

    /** Put back on its way by the game, not by its own steps. */
    void remettre(final BlockPos at)
    {
        teleportTo(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D);
        remise = level().getGameTime();
    }

    /** Game time of the last {@link #remettre}. */
    long remiseEnPlace()
    {
        return remise;
    }

    long entame = Long.MIN_VALUE / 2;

    /** Game time of its last blow on a wall or a building. */
    public long dernierCoupAuBatiment()
    {
        return entame;
    }

    /** It just struck its target: it is where it must be. */
    public void avance()
    {
        immobile = 0;
        blocages = 0;
    }

    /**
     * Counts {@code ticks} more without progress. A corridor being cut through a player's wall does not count.
     *
     * @return 0 while all goes well, otherwise how many times in a row the troop had to be put back on its way
     */
    public int blocages(final int ticks)
    {
        if (keepsChasing(getTarget()) || dernierPas == null || position().distanceToSqr(dernierPas) > 16.0D)
        {
            dernierPas = position();
            immobile = 0;
            return 0;
        }
        if (!breaker.holdsTeleport())
        {
            immobile += ticks;
        }
        if (immobile < BLOQUE)
        {
            return 0;
        }
        immobile = 0;
        dernierPas = null;
        return ++blocages;
    }

    /** A foe recently given up on as out of reach (see {@link #keepsChasing}). */
    public boolean shuns(final Entity entity)
    {
        return entity.getId() == shunnedId && tickCount < shunnedUntil;
    }

    /**
     * Free troops (no colony) skip the whole raider tick, which would discard them or crash on the missing colony:
     * only what a spawned mob needs is kept — physics, goals (a légionnaire still fights back) and sword swing time.
     * Troops of a real assault (colony set) go through the raider logic untouched.
     */
    @Override
    public void aiStep()
    {
        if (level().isClientSide || getColony() != null)
        {
            // Its chunk asleep at the end of its assault, it was not there to be sent home: it leaves as soon as it wakes
            if (!level().isClientSide && tickCount % 20 == 0 && !WarAssaults.connue(this))
            {
                discard();
                return;
            }
            super.aiStep();
            return;
        }
        updateSwingTime();
        // A march puppet is a picture of soldiers on paper: killing it would give XP for nothing, again a second later
        setInvulnerable(WarMarches.isPuppet(this));
        if (isEffectiveAi())
        {
            serverAiStep();
        }
        travel(new Vec3(xxa, yya, zza));
    }

    /** A march puppet is shown again by its march when needed: one written into a chunk could outlive the march. */
    /** Its own banner is solid, and no path goes around an entity: those drawn up behind it stood against the pole. */
    @Override
    public boolean canCollideWith(final Entity autre)
    {
        return !(autre instanceof SiegeBannerEntity) && super.canCollideWith(autre);
    }

    @Override
    public boolean shouldBeSaved()
    {
        return !WarMarches.isPuppet(this) && super.shouldBeSaved();
    }

    @Override
    public void addAdditionalSaveData(final CompoundTag tag)
    {
        super.addAdditionalSaveData(tag);
        tag.putInt("TroopLevel", getTroopLevel());
    }

    @Override
    public void readAdditionalSaveData(final CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        if (tag.contains("TroopLevel"))
        {
            setTroopLevel(tag.getInt("TroopLevel"));
        }
        // The raider base discards anything read without a colony event. A free troop (saved with colony id 0, or
        // summoned with NBT that carries none) is meant to live, so it is brought back; a real assault troop (saved
        // with its colony id) stays discarded, as before: assaults are not kept across a reload.
        if (isRemoved() && getColony() == null && tag.getInt("colony") == 0)
        {
            revive();
        }
    }

    /** Its first tick gives it MineColonies' raider stats, over whatever was set at its birth: it is armed again. */
    @Override
    public void registerWithColony()
    {
        super.registerWithColony();
        if (getColony() != null)
        {
            Force.equiper(this, getColony());
        }
    }

    /**
     * Burning hurts it as it hurts a guard: MineColonies' raiders only feel one blow in several when nothing strikes it, and
     * none at all in a hard enough raid. Hence something that does: itself.
     */
    @Override
    public boolean hurt(final DamageSource source, final float amount)
    {
        final boolean burning = source.is(DamageTypes.ON_FIRE) && source.getDirectEntity() == null && getColony() != null;
        return super.hurt(burning ? new DamageSource(source.typeHolder(), this, null) : source, amount);
    }

    /** The troop's own voice when hurt / dying: MineColonies' generic barbarian lines are never used (see WarSounds). */
    protected abstract SoundEvent troopHurtSound();

    protected abstract SoundEvent troopDeathSound();

    @Override
    protected SoundEvent getHurtSound(final DamageSource damageSource)
    {
        return troopHurtSound();
    }

    @Override
    protected SoundEvent getDeathSound()
    {
        return troopDeathSound();
    }

    /** Soldiers on a march don't chatter: no ambient line (the barbarian "who wants to fight" one is gone). */
    @Override
    protected SoundEvent getAmbientSound()
    {
        return null;
    }

    /** What the troop does about players' walls on its way (see {@link WallBreaker}). */
    public WallBreaker breaker()
    {
        return breaker;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache()
    {
        return cache;
    }

    /**
     * The stock raider navigator gets a stuck handler that, with MineColonies' default config
     * (dobarbariansbreakthroughwalls), silently sets blocks to air around a stuck raider — building blocks vanished
     * with no troop battering them — and that also places ladders and leaf bridges to climb out, blocks left in the
     * world for good. Ours never touches a block: a stuck troop skips ahead along its path, and teleports to its goal
     * when it is completely stuck — unless a player's wall is what holds it: then {@link WallBreaker} cuts a corridor
     * and the teleport waits. Only the troops' own counted blows wreck anything.
     */
    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public AbstractAdvancedPathNavigate getNavigation()
    {
        final boolean fresh = this.newNavigator == null;
        final AbstractAdvancedPathNavigate navigator = super.getNavigation();
        if (fresh)
        {
            final PathingStuckHandler stuck = PathingStuckHandler.createStuckHandler();
            stuck.withTakeDamageOnStuck(0.4f)
              .withChanceToByPassMovingAway(0.20)
              .withTeleportSteps(5)
              .withTeleportOnFullStuck();
            // A troop breaking a player's wall stays on its side of it: no skip ahead, no teleport (rules of 2026-12-19)
            navigator.setStuckHandler(new IStuckHandler()
            {
                @Override
                public void checkStuck(final net.minecraft.world.entity.ai.navigation.PathNavigation nav)
                {
                    if (breaker.holdsTeleport())
                    {
                        stuck.resetGlobalStuckTimers();
                        return;
                    }
                    stuck.checkStuck(nav);
                }

                @Override
                public void resetGlobalStuckTimers()
                {
                    stuck.resetGlobalStuckTimers();
                }

                @Override
                public int getStuckLevel()
                {
                    return stuck.getStuckLevel();
                }
            });
        }
        return navigator;
    }

    @Override
    public RaiderType getRaiderType()
    {
        return RaiderType.BARBARIAN;
    }

    @Override
    public double getSwimSpeedFactor()
    {
        return 0.7D;
    }
}
