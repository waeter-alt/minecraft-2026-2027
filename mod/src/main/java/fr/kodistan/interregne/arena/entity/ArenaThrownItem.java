package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A thrown arena item (retours 1, point 10): grenade, smoke bomb, lightning flask or jump pearl, one class with a kind.
 * It flies as a snowball and lands where it hits, the grenade after {@link #FUSE_TICKS} at the latest, the pearl after
 * {@link #PEARL_RANGE} blocks at the latest; what the landing does is {@link ArenaItemParts#impact}. The thrower's
 * arena and colony are noted at the throw: a smoke or a lightning still knows its enemies once the thrower is gone.
 * Never saved; the arena's closing takes the flying ones away.
 */
public class ArenaThrownItem extends ThrowableItemProjectile implements ArenaEntity
{
    public static final String GRENADE = "grenade";
    public static final String SMOKE = "fumigene";
    public static final String FLASK = "fiole_foudre";
    public static final String PEARL = "perle_saut";

    /** A grenade explodes on impact or after 2 s. */
    public static final int FUSE_TICKS = 40;
    /** The pearl stops there: a short jump, not a crossing of the arena. */
    public static final double PEARL_RANGE = 16;
    /** Lost in the sky: gone. */
    private static final int MAX_AGE = 200;

    private String kind = GRENADE;
    private String arena = "";
    @Nullable
    private Integer colony;
    private Vec3 start = Vec3.ZERO;
    private boolean landed;

    public ArenaThrownItem(final EntityType<? extends ArenaThrownItem> type, final Level level)
    {
        super(type, level);
    }

    private ArenaThrownItem(final EntityType<? extends ArenaThrownItem> type, final LivingEntity owner, final Level level)
    {
        super(type, owner, level);
    }

    /** Thrown by {@code owner}, from their eyes, not moving yet (the caller shoots it). */
    public static ArenaThrownItem thrownBy(final LivingEntity owner, final String kind, final ItemStack look)
    {
        final ArenaThrownItem thrown = new ArenaThrownItem(ArenaItemParts.THROWN.get(), owner, owner.level());
        thrown.kind = kind;
        thrown.setItem(look);
        thrown.start = thrown.position();
        if (owner instanceof ServerPlayer player)
        {
            final String arenaId = ArenaSessions.arenaOf(player);
            thrown.arena = arenaId == null ? "" : arenaId;
            thrown.colony = ArenaCamps.colonyOf(player);
        }
        return thrown;
    }

    /** The throw's speed, in blocks per tick. */
    public static float speed(final String kind)
    {
        return switch (kind)
        {
            case FLASK -> 1.2F;
            case PEARL -> 1.5F;
            default -> 1.0F;
        };
    }

    public String kind()
    {
        return kind;
    }

    /** The thrower's arena at the throw, empty out of a game. */
    public String arena()
    {
        return arena;
    }

    /** The thrower's colony at the throw, null without one. */
    @Nullable
    public Integer colony()
    {
        return colony;
    }

    @Override
    protected Item getDefaultItem()
    {
        // Called from the constructor, before this class's fields exist: one item for all, setItem gives the real look
        return ArenaItemParts.GRENADE.get();
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
        {
            trail();
            return;
        }
        if (isRemoved())
        {
            return;
        }
        if (GRENADE.equals(kind) && tickCount >= FUSE_TICKS || PEARL.equals(kind) && position().distanceTo(start) >= PEARL_RANGE)
        {
            land(position());
        }
        else if (tickCount > MAX_AGE)
        {
            discard();
        }
    }

    private void trail()
    {
        final ParticleOptions particle = switch (kind)
        {
            case SMOKE -> ParticleTypes.LARGE_SMOKE;
            case FLASK -> ParticleTypes.ELECTRIC_SPARK;
            case PEARL -> ParticleTypes.PORTAL;
            default -> ParticleTypes.SMOKE;
        };
        level().addParticle(particle, getX(), getY() + 0.1, getZ(), 0, 0.01, 0);
    }

    @Override
    protected void onHit(final HitResult result)
    {
        super.onHit(result);
        if (!level().isClientSide)
        {
            // Where it was just before the hit, in the air: a pearl never puts its thrower inside a wall
            land(position());
        }
    }

    /** The landing at {@code at}, once: what the kind does there, then gone. Public for the GameTests. */
    public void land(final Vec3 at)
    {
        if (landed || level().isClientSide)
        {
            return;
        }
        landed = true;
        ArenaItemParts.impact(this, at);
        discard();
    }

    @Override
    public boolean shouldBeSaved()
    {
        return false;
    }

    @Override
    public void addAdditionalSaveData(final CompoundTag tag)
    {
        super.addAdditionalSaveData(tag);
        tag.putString("kind", kind);
    }

    @Override
    public void readAdditionalSaveData(final CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        kind = tag.getString("kind");
    }
}
