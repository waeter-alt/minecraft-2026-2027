package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaLifeShards;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

/**
 * A life shard dropped by an arena victim (mod/docs/arenes-gameplay.md, 5, item 6): floats and turns where they fell,
 * red, and gives its health to the first wounded fighter who walks through it ({@link ArenaLifeShards} decides). It
 * takes no damage, pushes nobody, glows, and is never saved: an unloaded shard is simply gone.
 */
public class ArenaLifeShard extends Entity implements ArenaEntity
{
    private static final DustParticleOptions SPARK = new DustParticleOptions(new Vector3f(1F, 0.2F, 0.25F), 0.9F);

    private int lifespan = 20 * 20;
    private int health = 4;

    public ArenaLifeShard(final EntityType<? extends ArenaLifeShard> type, final Level level)
    {
        super(type, level);
        setNoGravity(true);
        setGlowingTag(true);
    }

    public void setup(final int lifespanTicks, final int healthGiven)
    {
        lifespan = lifespanTicks;
        health = healthGiven;
    }

    public int health()
    {
        return health;
    }

    public int lifespan()
    {
        return lifespan;
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
        {
            if (tickCount % 4 == 0)
            {
                level().addParticle(SPARK, getX() + (random.nextDouble() - 0.5) * 0.4, getY() + 0.2 + random.nextDouble() * 0.4,
                  getZ() + (random.nextDouble() - 0.5) * 0.4, 0, 0.02, 0);
            }
            return;
        }
        if (tickCount >= lifespan)
        {
            discard();
            return;
        }
        ArenaLifeShards.tick(this);
    }

    @Override
    public boolean isPickable()
    {
        return false;
    }

    @Override
    public boolean isAttackable()
    {
        return false;
    }

    @Override
    public boolean hurt(final DamageSource source, final float amount)
    {
        return false;
    }

    @Override
    public boolean isPushable()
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
    public boolean shouldBeSaved()
    {
        return false;
    }
}
