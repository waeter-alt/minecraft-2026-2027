package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.gimmick.FeuGimmick;
import fr.kodistan.interregne.arena.gimmick.FeuParts;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A lava bomb of the Feu's Eruption (mod/docs/arenes-gameplay.md, 4.2): spat by the volcano, it flies a fixed arc to
 * the spot it was aimed at, casts its shadow there {@link #SHADOW_TICKS} before it lands (sent by
 * {@link FeuGimmick#shadow}) and bursts on landing ({@link FeuGimmick#impact}): damage and a push around, never a
 * block placed or broken. The server moves it along its arc each tick; the client only draws it and its trail. Never
 * saved: an unloaded bomb is gone, and the arena's closing takes the flying ones away.
 */
public class ArenaLavaBomb extends Entity implements ArenaEntity, ItemSupplier
{
    /** The shadow shows this long before the landing: long enough to step aside. */
    public static final int SHADOW_TICKS = 20;

    private Vec3 from = Vec3.ZERO;
    private Vec3 to = Vec3.ZERO;
    private double rise;
    private int flight = 40;
    private int age;
    private String arena = "";

    public ArenaLavaBomb(final EntityType<? extends ArenaLavaBomb> type, final Level level)
    {
        super(type, level);
        setNoGravity(true);
    }

    /**
     * @param rise   height of the arc above the straight line between the two ends, at its middle
     * @param flight ticks from the volcano to the landing
     */
    public void setup(final String arenaId, final Vec3 start, final Vec3 landing, final double rise, final int flight)
    {
        this.arena = arenaId;
        this.from = start;
        this.to = landing;
        this.rise = rise;
        this.flight = Math.max(2, flight);
        this.age = 0;
        moveTo(start.x, start.y, start.z);
    }

    /** Where the bomb is at this share of its flight (0 the volcano, 1 the landing). */
    public static Vec3 along(final Vec3 from, final Vec3 to, final double rise, final double share)
    {
        final double t = Math.max(0, Math.min(1, share));
        return new Vec3(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t + 4 * rise * t * (1 - t), from.z + (to.z - from.z) * t);
    }

    public Vec3 landing()
    {
        return to;
    }

    public String arena()
    {
        return arena;
    }

    public int ticksLeft()
    {
        return flight - age;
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
            level().addParticle(ParticleTypes.FLAME, getX() + (random.nextDouble() - 0.5) * 0.5, getY() + 0.3, getZ() + (random.nextDouble() - 0.5) * 0.5,
              0, 0.02, 0);
            if (tickCount % 2 == 0)
            {
                level().addParticle(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.3, getZ(), 0, 0.03, 0);
            }
            if (tickCount % 3 == 0)
            {
                level().addParticle(ParticleTypes.DRIPPING_LAVA, getX(), getY(), getZ(), 0, 0, 0);
            }
            return;
        }
        if (arena.isEmpty())
        {
            discard();
            return;
        }
        age++;
        if (age == Math.max(1, flight - SHADOW_TICKS))
        {
            FeuGimmick.shadow(this, Math.min(SHADOW_TICKS, flight - age));
        }
        final Vec3 next = along(from, to, rise, age / (double) flight);
        setDeltaMovement(next.subtract(position()));
        setPos(next.x, next.y, next.z);
        if (age >= flight)
        {
            FeuGimmick.impact(this);
            discard();
        }
    }

    @Override
    public ItemStack getItem()
    {
        return new ItemStack(FeuParts.LAVA_BOMB_ITEM.get());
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
    public boolean displayFireAnimation()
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
