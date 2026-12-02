package fr.kodistan.interregne.garrison;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * A turret's arrow ({@link TourelleTirs}): a vanilla arrow on the wire, so clients draw it with nothing to register, with no
 * owner (nobody is blamed for a kill), that can't be picked up, lives {@link Tourelle#DUREE_VIE_FLECHE} ticks and is never saved
 * (a reloaded one would come back as a plain arrow, without the rules below).
 */
public class FlecheTourelle extends Arrow
{
    /** Stamped on what it hits ({@link #MARQUE}): the colony whose turret hit it, and when (game time). */
    public static final String MARQUE = "interregne_tourelle";

    /** Who this arrow may hit: a friend standing in its way is flown through, never hurt. */
    private final Predicate<Entity> ennemi;
    /** The colony whose turret shot it, -1 for none: what credits a kill to its garrison ({@link TourelleTirs#tueeParTourelle}). */
    private final int colonie;
    /** The building that shot it, null for none. */
    @Nullable
    private final BlockPos batiment;

    public FlecheTourelle(final Level level, final double x, final double y, final double z, final Predicate<Entity> ennemi, final int colonie,
      @Nullable final BlockPos batiment)
    {
        super(EntityType.ARROW, level);
        this.ennemi = ennemi;
        this.colonie = colonie;
        this.batiment = batiment;
        setPos(x, y, z);
        pickup = Pickup.DISALLOWED;
    }

    public int colonie()
    {
        return colonie;
    }

    @Nullable
    public BlockPos batiment()
    {
        return batiment;
    }

    /**
     * The arrow has no owner (an owner would be blamed, could pick it up and is what vanilla spares from its own arrows), so
     * the kill credit goes on the target instead: a troop that then burns to death still counts as killed by the garrison.
     */
    @Override
    protected void onHitEntity(final EntityHitResult hit)
    {
        if (!level().isClientSide && colonie >= 0 && hit.getEntity() instanceof LivingEntity living)
        {
            final CompoundTag tag = new CompoundTag();
            tag.putInt("colonie", colonie);
            tag.putLong("quand", level().getGameTime());
            living.getPersistentData().put(MARQUE, tag);
        }
        super.onHitEntity(hit);
    }

    @Override
    protected boolean canHitEntity(final Entity entity)
    {
        return super.canHitEntity(entity) && ennemi.test(entity);
    }

    @Override
    public void tick()
    {
        super.tick();
        if (!level().isClientSide && tickCount >= Tourelle.DUREE_VIE_FLECHE)
        {
            discard();
        }
    }

    /**
     * Out before touching a block: a flaming arrow would otherwise prime TNT and light campfires and candles. Only the target
     * burns, never the colony.
     */
    @Override
    protected void onHitBlock(final BlockHitResult hit)
    {
        clearFire();
        super.onHitBlock(hit);
    }

    /** No block breaks or reacts under a turret's arrow (pots, dripstone, chorus flowers, TNT), whatever mobGriefing says. */
    @Override
    public boolean mayInteract(final Level level, final BlockPos pos)
    {
        return false;
    }

    @Override
    public boolean mayBreak(final Level level)
    {
        return false;
    }

    @Override
    public boolean shouldBeSaved()
    {
        return false;
    }
}
