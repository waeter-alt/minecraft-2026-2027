package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaAirdrops;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The airdrop crate of the open arenas (mod/docs/mode-pvp.md, 5.7): comes down slowly, at a fixed speed, then waits on
 * the ground to be opened by a held right click ({@link ArenaAirdrops} decides, the client is never trusted). Takes no
 * damage, pushes nobody, glows so it is seen from afar, and is never saved: unloaded, it is gone, and the airdrops
 * forget it.
 */
public class ArenaCrateEntity extends Entity implements ArenaEntity
{
    /** Blocks per tick: 28 blocks in about 9 s. */
    public static final double FALL_SPEED = 0.15;

    private static final EntityDataAccessor<Boolean> LANDED = SynchedEntityData.defineId(ArenaCrateEntity.class, EntityDataSerializers.BOOLEAN);

    public ArenaCrateEntity(final EntityType<? extends ArenaCrateEntity> type, final Level level)
    {
        super(type, level);
        setNoGravity(true);
        setGlowingTag(true);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        builder.define(LANDED, false);
    }

    public boolean landed()
    {
        return entityData.get(LANDED);
    }

    public void setLanded(final boolean landed)
    {
        entityData.set(LANDED, landed);
    }

    @Override
    public void tick()
    {
        super.tick();
        if (landed())
        {
            setDeltaMovement(Vec3.ZERO);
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

    @Override
    public InteractionResult interact(final Player player, final InteractionHand hand)
    {
        if (hand != InteractionHand.MAIN_HAND)
        {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer server)
        {
            ArenaAirdrops.startOpening(server, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean isPickable()
    {
        return !isRemoved();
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
