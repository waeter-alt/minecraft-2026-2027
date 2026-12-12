package fr.kodistan.interregne.cite.kit;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The invisible seat a player rides while sitting on a kit bench ({@link KitSeatBlock}). It stands at the bottom centre of
 * the bench block; the passenger attachment point declared in {@link KitEntities} lifts the rider onto the seat. Never
 * saved, and gone as soon as nobody sits on it or the bench under it is broken, so nothing is left in the world.
 */
public class Siege extends Entity
{
    /**
     * Height of the bench's seat above the bottom of its block (the model's seat is 8/16 high).
     */
    public static final float SEAT_HEIGHT = 0.5F;

    public Siege(final EntityType<? extends Siege> type, final Level level)
    {
        super(type, level);
        this.noPhysics = true;
    }

    public static Siege on(final Level level, final BlockPos bench)
    {
        final Siege seat = new Siege(KitEntities.SIEGE.get(), level);
        seat.setPos(bench.getX() + 0.5, bench.getY(), bench.getZ() + 0.5);
        return seat;
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
        {
            return;
        }
        if (!(level().getBlockState(blockPosition()).getBlock() instanceof KitSeatBlock))
        {
            // Stand the rider up while the seat still exists, so it lands beside the broken bench rather than in the floor
            ejectPassengers();
            discard();
        }
        else if (getPassengers().isEmpty())
        {
            discard();
        }
    }

    /**
     * Stand up in front of the bench, on the side it faces; else where the bench was, else on top of it.
     */
    @Override
    public Vec3 getDismountLocationForPassenger(final LivingEntity passenger)
    {
        final BlockPos bench = blockPosition();
        final BlockState state = level().getBlockState(bench);
        if (state.hasProperty(KitFacingBlock.FACING))
        {
            final Vec3 front = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), bench.relative(state.getValue(KitFacingBlock.FACING)), true);
            if (front != null)
            {
                return front;
            }
        }
        for (final BlockPos pos : new BlockPos[] {bench, bench.above()})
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
