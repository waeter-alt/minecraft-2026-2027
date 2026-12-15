package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaAirdrops;
import fr.kodistan.interregne.arena.ArenaPlumeOptions;
import fr.kodistan.interregne.arena.ArenaSounds;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The airdrop crate (mod/docs/mode-pvp.md, 5.7), then waiting on the ground to be opened by a right click
 * ({@link ArenaAirdrops} decides, the client is never trusted). In an open arena it comes down slowly from the sky, at a
 * fixed speed. In a closed one it rises from the ground (retours 3): buried for {@link ArenaAirdrops#BEAM_TICKS} while
 * the floor cracks (neither clickable nor solid), then up in {@link #RISE_TICKS}; no block is ever changed. Both send up
 * a thick magenta plume. Takes no damage, pushes nobody, glows once it can be seen, and is never saved: unloaded, it is
 * gone, and the airdrops forget it.
 */
public class ArenaCrateEntity extends Entity implements ArenaEntity
{
    /** Blocks per tick: 28 blocks in about 9 s. */
    public static final double FALL_SPEED = 0.15;
    /** A buried chest comes out of the ground in this long. */
    public static final int RISE_TICKS = 20;
    /** The colour of every airdrop's smoke: nothing else in the arenas is magenta. */
    public static final int PLUME_COLOR = 0xFF2FC8;

    /** {@link #SKY}: a crate from the sky; {@link #BURIED} then {@link #RISEN}: a chest of the ground. */
    private static final EntityDataAccessor<Integer> GROUND = SynchedEntityData.defineId(ArenaCrateEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LANDED = SynchedEntityData.defineId(ArenaCrateEntity.class, EntityDataSerializers.BOOLEAN);
    private static final int SKY = 0;
    private static final int BURIED = 1;
    private static final int RISEN = 2;
    private static final double SEEN_FROM = 192;

    /** Ticks since the chest of the ground was buried, then since it began to rise; counted on each side. */
    private int groundTicks;

    public ArenaCrateEntity(final EntityType<? extends ArenaCrateEntity> type, final Level level)
    {
        super(type, level);
        setNoGravity(true);
        setGlowingTag(true);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        builder.define(GROUND, SKY);
        builder.define(LANDED, false);
    }

    @Override
    public void onSyncedDataUpdated(final EntityDataAccessor<?> data)
    {
        super.onSyncedDataUpdated(data);
        if (GROUND.equals(data))
        {
            groundTicks = 0;
        }
    }

    public boolean landed()
    {
        return entityData.get(LANDED);
    }

    public void setLanded(final boolean landed)
    {
        entityData.set(LANDED, landed);
    }

    /** A chest of the ground, at any of its stages: it never had a parachute, and the cracks stay under it. */
    public boolean fromGround()
    {
        return entityData.get(GROUND) != SKY;
    }

    /** Still under the floor: only the cracks show. */
    public boolean buried()
    {
        return entityData.get(GROUND) == BURIED;
    }

    /** Coming out of the floor. */
    public boolean rising()
    {
        return entityData.get(GROUND) == RISEN && !landed();
    }

    /** How far out of the floor a rising chest is, from 0 to 1. */
    public float risen(final float partialTick)
    {
        return Mth.clamp((groundTicks + partialTick) / RISE_TICKS, 0F, 1F);
    }

    /** Puts a new chest under the floor it stands on; it comes out by itself. */
    public void bury()
    {
        entityData.set(GROUND, BURIED);
        setGlowingTag(false);
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
        {
            smoke();
        }
        if (landed())
        {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (fromGround())
        {
            setDeltaMovement(Vec3.ZERO);
            emerge();
            return;
        }
        // Both sides move it the same way: a plain entity is not smoothed on the client, it would jump every update
        setDeltaMovement(0, -FALL_SPEED, 0);
        move(MoverType.SELF, getDeltaMovement());
        if (!level().isClientSide && (onGround() || verticalCollisionBelow))
        {
            setLanded(true);
            ArenaAirdrops.onLanded(this);
        }
    }

    private void emerge()
    {
        groundTicks++;
        if (level().isClientSide)
        {
            return;
        }
        if (buried())
        {
            if (groundTicks >= ArenaAirdrops.BEAM_TICKS)
            {
                entityData.set(GROUND, RISEN);
                level().playSound(null, getX(), getY(), getZ(), ArenaSounds.CHEST_RISE, SoundSource.NEUTRAL, 4.0F, 1.0F);
            }
        }
        else if (groundTicks >= RISE_TICKS)
        {
            setGlowingTag(true);
            setLanded(true);
            ArenaAirdrops.onLanded(this);
        }
    }

    /** Client side: the plume of the crate, and what the floor throws up while a chest is on its way. */
    private void smoke()
    {
        if (buried() || rising())
        {
            final BlockState floor = level().getBlockState(blockPosition().below());
            if (!floor.isAir())
            {
                final BlockParticleOption chips = new BlockParticleOption(ParticleTypes.BLOCK, floor);
                for (int i = rising() ? 12 : 2; i > 0; i--)
                {
                    level().addAlwaysVisibleParticle(chips, true, getX() + spread(1.8), getY() + 0.15, getZ() + spread(1.8),
                      spread(0.3), 0.25 + random.nextDouble() * 0.25, spread(0.3));
                }
            }
            // Grey-brown billows out of the cracks, low and wide
            if (tickCount % 3 == 0)
            {
                level().addAlwaysVisibleParticle(new ArenaPlumeOptions(24 + random.nextInt(12), 0.8F + random.nextFloat() * 0.5F, 0x5A4A52),
                  true, getX() + spread(2.2), getY() + 0.2, getZ() + spread(2.2), spread(0.02), 0.05 + random.nextDouble() * 0.04, spread(0.02));
            }
        }
        // Above the chest so that it stays seen; a falling crate's starts above its parachute
        final double from = fromGround() ? (landed() ? 1.7 : 0.3) : (landed() ? 1.7 : 3.8);
        plume(level(), random, getX(), getY() + from, getZ(), PLUME_COLOR);
    }

    /**
     * Client side, one tick of an airdrop's column, about 25 blocks high: a tight foot, then wide billows from a few
     * blocks up, so that it reads as a thick column from across the arena without hiding what is under it.
     */
    public static void plume(final Level level, final RandomSource random, final double x, final double y, final double z, final int color)
    {
        for (int i = 0; i < 2; i++)
        {
            level.addAlwaysVisibleParticle(new ArenaPlumeOptions(62 + random.nextInt(19), 1.3F + random.nextFloat() * 0.7F, color), true,
              x + (random.nextDouble() - 0.5) * 0.6, y + random.nextDouble() * 0.35, z + (random.nextDouble() - 0.5) * 0.6,
              0, 0.3 + random.nextDouble() * 0.07, 0);
        }
        level.addAlwaysVisibleParticle(new ArenaPlumeOptions(50 + random.nextInt(16), 3.0F + random.nextFloat() * 1.2F, color), true,
          x + (random.nextDouble() - 0.5) * 1.3, y + 4 + random.nextDouble() * 3, z + (random.nextDouble() - 0.5) * 1.3,
          0, 0.28 + random.nextDouble() * 0.07, 0);
    }

    private double spread(final double width)
    {
        return (random.nextDouble() - 0.5) * width;
    }

    @Override
    public InteractionResult interact(final Player player, final InteractionHand hand)
    {
        if (hand != InteractionHand.MAIN_HAND)
        {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer server)
        {
            ArenaAirdrops.open(server, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean isPickable()
    {
        return !isRemoved() && (!fromGround() || landed());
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
    public boolean canBeCollidedWith()
    {
        return landed();
    }

    /** Its plume and its glow are the point: seen from across the arena, not the 80 blocks its size would give. */
    @Override
    public boolean shouldRenderAtSqrDistance(final double distance)
    {
        return distance < SEEN_FROM * SEEN_FROM;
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
