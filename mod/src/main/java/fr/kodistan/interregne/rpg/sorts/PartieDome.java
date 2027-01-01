package fr.kodistan.interregne.rpg.sorts;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.entity.PartEntity;
import net.spell_engine.api.entity.TwoWayCollisionChecker;

/**
 * The priest's barrier once more, as a part of itself. The game keeps an entity in the cube of sixteen where its centre
 * is and looks for it two blocks further only, while the dome reaches four: near the edge of a cube it let everything in
 * from that side. Parts are looked at wherever they are. Same box, same answers, and the same number as the barrier, so
 * that whatever remembers what it has already hit counts the two as one.
 */
public final class PartieDome extends PartEntity<Entity>
{
    public PartieDome(final Entity dome)
    {
        super(dome);
        setId(dome.getId());
        ((TwoWayCollisionChecker) (Entity) this).setReverseCollisionChecker(autre -> {
            final var reponse = ((TwoWayCollisionChecker) dome).getReverseCollisionChecker();
            return reponse == null ? TwoWayCollisionChecker.CollisionResult.NONE : reponse.apply(autre);
        });
        suivre();
    }

    public void suivre()
    {
        setPos(getParent().position());
    }

    @Override
    protected AABB makeBoundingBox()
    {
        // Asked once by the constructor of Entity, before the parent is known
        return getParent() == null ? super.makeBoundingBox() : getParent().getBoundingBox();
    }

    @Override
    public boolean canBeCollidedWith()
    {
        return getParent().canBeCollidedWith();
    }

    @Override
    public boolean canBeHitByProjectile()
    {
        return getParent().canBeHitByProjectile();
    }

    @Override
    public boolean canCollideWith(final Entity autre)
    {
        return getParent().canCollideWith(autre);
    }

    @Override
    public boolean hurt(final DamageSource source, final float montant)
    {
        return getParent().hurt(source, montant);
    }

    @Override
    public boolean is(final Entity autre)
    {
        return this == autre || getParent() == autre;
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
