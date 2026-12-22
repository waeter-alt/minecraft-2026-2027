package fr.kodistan.interregne.admin.tablette;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The invisible seat of a spectator put in the stands by « Public assis » ({@link PublicAssis}). While {@link #locked}, its
 * rider cannot stand up by himself. Never saved, gone as soon as nobody sits on it.
 */
public class SiegeEstrade extends Entity
{
    /** Height of the seat above the bottom of its block: a bench or the step of a bottom stair. */
    public static final float SEAT_HEIGHT = 0.5F;

    private boolean locked = true;
    /** Where the spectator faces, he stands up on that side. */
    @Nullable
    private Direction front;

    public SiegeEstrade(final EntityType<? extends SiegeEstrade> type, final Level level)
    {
        super(type, level);
        this.noPhysics = true;
    }

    static SiegeEstrade on(final Level level, final BlockPos seat, @Nullable final Direction front)
    {
        final SiegeEstrade entity = new SiegeEstrade(Tablette.SIEGE_ESTRADE.get(), level);
        entity.setPos(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5);
        entity.front = front;
        if (front != null)
        {
            entity.setYRot(front.toYRot());
        }
        return entity;
    }

    boolean locked()
    {
        return locked;
    }

    /** Lets the rider go, as « Libérer le public » does. */
    void release()
    {
        locked = false;
        ejectPassengers();
        discard();
    }

    @Override
    public void tick()
    {
        super.tick();
        if (!level().isClientSide && getPassengers().isEmpty())
        {
            discard();
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(final LivingEntity passenger)
    {
        final BlockPos seat = blockPosition();
        final BlockPos[] spots = front == null ? new BlockPos[] {seat.above()} : new BlockPos[] {seat.relative(front), seat.above()};
        for (final BlockPos pos : spots)
        {
            final Vec3 spot = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), pos, true);
            if (spot != null)
            {
                return spot;
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    public boolean shouldBeSaved()
    {
        return false;
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
    }

    @Override
    protected void readAdditionalSaveData(final CompoundTag tag)
    {
    }

    @Override
    protected void addAdditionalSaveData(final CompoundTag tag)
    {
    }
}
