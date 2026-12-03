package fr.kodistan.interregne.arena.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/**
 * The planted reinforcement banner (mod/docs/mode-pvp.md, 5.6): an entity, not a block, since an arena player is in
 * Adventure mode. It stands a few seconds while its soldiers come down, then goes. What happens when is driven by
 * {@code ArenaReinforcements} from the server tick, not by this entity's own tick, which only runs where its chunk ticks.
 * Never saved. Provisional look: the war's gonfanon, scaled down.
 */
public class ArenaBannerEntity extends Entity implements GeoEntity, ArenaEntity
{
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.etendard_siege.idle");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID owner;
    /** Server tick count when it was planted. */
    private int plantedAt;
    private boolean landed;

    public ArenaBannerEntity(final EntityType<? extends ArenaBannerEntity> type, final Level level)
    {
        super(type, level);
        noPhysics = true;
    }

    public void plant(final UUID owner, final int now)
    {
        this.owner = owner;
        this.plantedAt = now;
    }

    @Nullable
    public UUID owner()
    {
        return owner;
    }

    public int plantedAt()
    {
        return plantedAt;
    }

    public boolean landed()
    {
        return landed;
    }

    public void setLanded()
    {
        landed = true;
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide && random.nextInt(3) == 0)
        {
            level().addParticle(ParticleTypes.POOF, getRandomX(1.5), getY() + random.nextDouble() * 0.3, getRandomZ(1.5), 0, 0.02, 0);
        }
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
    }

    @Override
    public boolean hurt(final DamageSource source, final float amount)
    {
        return false;
    }

    @Override
    public boolean isPickable()
    {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(final CompoundTag tag)
    {
    }

    @Override
    protected void addAdditionalSaveData(final CompoundTag tag)
    {
    }

    @Override
    public void registerControllers(final AnimatableManager.ControllerRegistrar controllers)
    {
        controllers.add(new AnimationController<>(this, "flag", 0, state -> state.setAndContinue(IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache()
    {
        return cache;
    }
}
