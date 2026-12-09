package fr.kodistan.interregne.arena.objective;

import fr.kodistan.interregne.arena.entity.ArenaEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A carried objective (relic, Flame) lying at its base or on the ground (mod/docs/arenes-gameplay.md, 2.4): only what
 * is seen. {@link ArenaObjectives} decides who picks it up, by distance, whether this entity is loaded or not. Never
 * saved, takes no damage, pushes nobody, glows to be seen from afar.
 */
public class ArenaCarriedEntity extends Entity implements ArenaEntity
{
    private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(ArenaCarriedEntity.class, EntityDataSerializers.ITEM_STACK);
    /** Lying on the ground after a death: the client draws it lower and blinking. */
    private static final EntityDataAccessor<Boolean> DROPPED = SynchedEntityData.defineId(ArenaCarriedEntity.class, EntityDataSerializers.BOOLEAN);

    public ArenaCarriedEntity(final EntityType<? extends ArenaCarriedEntity> type, final Level level)
    {
        super(type, level);
        setNoGravity(true);
        setGlowingTag(true);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        builder.define(ITEM, new ItemStack(Items.NETHER_STAR));
        builder.define(DROPPED, false);
    }

    public ItemStack item()
    {
        return entityData.get(ITEM);
    }

    public void setItem(final ItemStack stack)
    {
        entityData.set(ITEM, stack.copy());
    }

    public boolean dropped()
    {
        return entityData.get(DROPPED);
    }

    public void setDropped(final boolean dropped)
    {
        entityData.set(DROPPED, dropped);
    }

    @Override
    public void tick()
    {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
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
