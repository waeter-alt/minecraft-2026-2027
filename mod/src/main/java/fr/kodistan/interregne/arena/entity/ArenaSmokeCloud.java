package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSmokeOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The smoke bomb's cloud (retours 1, point 10; retours 2, conception 2.2): {@link #LIFE_TICKS} of opaque grey smoke
 * over one ellipsoid ({@link #inside}), {@link #RADIUS} wide and {@link #HALF_HEIGHT} high around a point a block above
 * the landing. The same shape is drawn, fogs the camera in it and blinds: each second the thrower's enemies whose eyes
 * are in it are blinded for 2 s. Enemies: arena players of another colony than the thrower's at the throw.
 * <p>
 * Drawn by the client alone, from the birth time the server syncs ({@link #DATA_BORN}): {@link #PUFFS} puffs of our own
 * particle thrown from the centre over the first {@link #EMIT_TICKS} ticks, all in place at {@link #RISE_TICKS}, each
 * living to the cloud's end, none replaced. A client that meets the cloud already risen puts them all in place at once.
 * Never saved; the arena's closing takes it away.
 */
public class ArenaSmokeCloud extends Entity implements ArenaEntity
{
    public static final int LIFE_TICKS = 8 * 20;
    /** Horizontal half-axis of the ellipsoid, in blocks. */
    public static final double RADIUS = 6.5;
    public static final double HALF_HEIGHT = 2.0;
    /** The ellipsoid's centre, above the landing point. */
    public static final double CENTER_HEIGHT = 1.0;
    /** Age at which the cloud has its full size (half a second). */
    public static final int RISE_TICKS = 10;
    public static final int EMIT_TICKS = 8;
    public static final int PUFFS_PER_TICK = 35;
    public static final int PUFFS = EMIT_TICKS * PUFFS_PER_TICK;
    /** Speed kept by a flying puff from one tick to the next. */
    public static final float PUFF_FRICTION = 0.8F;
    /** The puffs' life ends up to this many ticks before the cloud's. */
    public static final int LIFE_JITTER = 10;
    public static final int FADE_TICKS = 20;
    public static final float PUFF_MIN_SIZE = 1.8F;
    public static final float PUFF_MAX_SIZE = 2.6F;
    private static final int BLIND_TICKS = 40;
    private static final int UNBORN = Integer.MIN_VALUE;

    /** The game time of the landing (as an int: ages are differences, they wrap well). */
    private static final EntityDataAccessor<Integer> DATA_BORN = SynchedEntityData.defineId(ArenaSmokeCloud.class, EntityDataSerializers.INT);

    /** How the client puts a puff in the world; its client parts give one that ties the puff to its cloud. */
    @FunctionalInterface
    public interface PuffEmitter
    {
        /**
         * @param glide ticks the puff flies before stopping, 0 for a puff already in place
         */
        void emit(ArenaSmokeCloud cloud, ArenaSmokeOptions options, double x, double y, double z, double xd, double yd, double zd, int glide);
    }

    private static PuffEmitter emitter = (cloud, options, x, y, z, xd, yd, zd, glide) -> cloud.level().addAlwaysVisibleParticle(options, true, x, y, z, xd, yd, zd);

    @Nullable
    private UUID owner;
    @Nullable
    private Integer colony;
    /** Client: how many ticks' worth of puffs this client has put out. */
    private int batches;

    public ArenaSmokeCloud(final EntityType<? extends ArenaSmokeCloud> type, final Level level)
    {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public static void setEmitter(final PuffEmitter emitter)
    {
        ArenaSmokeCloud.emitter = emitter;
    }

    public void setup(@Nullable final UUID owner, @Nullable final Integer colony, final Vec3 at)
    {
        this.owner = owner;
        this.colony = colony;
        moveTo(at.x, at.y, at.z);
        entityData.set(DATA_BORN, (int) level().getGameTime());
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        builder.define(DATA_BORN, UNBORN);
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
        {
            puffs();
            return;
        }
        if (entityData.get(DATA_BORN) == UNBORN)
        {
            entityData.set(DATA_BORN, (int) level().getGameTime());
        }
        if (tickCount % 20 == 1)
        {
            pulse();
        }
        if (tickCount >= LIFE_TICKS)
        {
            discard();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The shape (pure, for the tests)

    /** Whether an offset from the centre is in the cloud (its full size). */
    public static boolean inside(final double dx, final double dy, final double dz)
    {
        return (dx * dx + dz * dz) / (RADIUS * RADIUS) + dy * dy / (HALF_HEIGHT * HALF_HEIGHT) <= 1;
    }

    /** How far from the centre the smoke reaches at this age: the first puffs leave at age 1 and arrive at {@link #RISE_TICKS}. */
    public static double radiusAt(final int age)
    {
        if (age <= 1)
        {
            return 0;
        }
        if (age >= RISE_TICKS)
        {
            return RADIUS;
        }
        return RADIUS * (1 - Math.pow(PUFF_FRICTION, age - 1)) / (1 - Math.pow(PUFF_FRICTION, RISE_TICKS - 1));
    }

    /** The launch speed that carries a puff over {@code distance} in {@code ticks} ticks, losing {@link #PUFF_FRICTION} each tick. */
    public static double launchSpeed(final double distance, final int ticks)
    {
        return distance * (1 - PUFF_FRICTION) / (1 - Math.pow(PUFF_FRICTION, Math.max(1, ticks)));
    }

    /** A puff's life: up to {@code jitter} ticks short of the cloud's, never longer. */
    public static int puffLife(final int remaining, final int jitter)
    {
        return Math.max(1, Math.min(remaining, remaining - Math.max(0, jitter)));
    }

    public Vec3 center()
    {
        return position().add(0, CENTER_HEIGHT, 0);
    }

    /** Ticks since the landing, -1 before the client knows it. */
    public int age()
    {
        final int born = entityData.get(DATA_BORN);
        return born == UNBORN ? -1 : (int) level().getGameTime() - born;
    }

    /**
     * How thick the smoke is at this point now, 0 to 1: 0 out of the risen part, 1 in it, falling over the last
     * {@link #FADE_TICKS}. For the client's fog.
     */
    public float thickness(final Vec3 point)
    {
        final int age = age();
        if (age < 0 || age >= LIFE_TICKS)
        {
            return 0;
        }
        final double scale = radiusAt(age) / RADIUS;
        if (scale <= 0)
        {
            return 0;
        }
        final Vec3 d = point.subtract(center());
        if (!inside(d.x / scale, d.y / scale, d.z / scale))
        {
            return 0;
        }
        return Math.min(1F, (LIFE_TICKS - age) / (float) FADE_TICKS);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Server

    /** Blinds the thrower's enemies whose eyes are in the cloud, now. Public for the GameTests. */
    public void pulse()
    {
        if (level().isClientSide)
        {
            return;
        }
        final Vec3 center = center();
        for (final ServerPlayer player : level().getEntitiesOfClass(ServerPlayer.class, new AABB(center, center).inflate(RADIUS, HALF_HEIGHT + 2, RADIUS),
          player -> {
              final Vec3 eye = player.getEyePosition().subtract(center);
              return inside(eye.x, eye.y, eye.z);
          }))
        {
            if (enemy(player))
            {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0, false, false, true));
            }
        }
    }

    private boolean enemy(final ServerPlayer player)
    {
        return !ArenaIncognito.isHidden(owner) && !player.getUUID().equals(owner) && ArenaSessions.inGame(player) && !ArenaDeath.isDead(player) && ArenaCamps.hasSession(player)
          && !(colony != null && colony.equals(ArenaCamps.colonyOf(player)));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Client

    /** Puts out the puffs due by now: flying out during the rise, all at once in place for a cloud met already risen. */
    private void puffs()
    {
        final int age = age();
        if (age < 1 || batches >= EMIT_TICKS)
        {
            return;
        }
        final int remaining = LIFE_TICKS - age;
        if (remaining <= FADE_TICKS)
        {
            batches = EMIT_TICKS;
            return;
        }
        final boolean risen = age >= RISE_TICKS;
        final int due = risen ? EMIT_TICKS : Math.min(EMIT_TICKS, age);
        final int glide = risen ? 0 : Math.max(1, RISE_TICKS - age);
        final Vec3 center = center();
        for (; batches < due; batches++)
        {
            for (int i = 0; i < PUFFS_PER_TICK; i++)
            {
                double x;
                double y;
                double z;
                do
                {
                    x = random.nextDouble() * 2 - 1;
                    y = random.nextDouble() * 2 - 1;
                    z = random.nextDouble() * 2 - 1;
                }
                while (x * x + y * y + z * z > 1);
                x *= RADIUS;
                y *= HALF_HEIGHT;
                z *= RADIUS;
                final ArenaSmokeOptions options = new ArenaSmokeOptions(puffLife(remaining, random.nextInt(LIFE_JITTER + 1)),
                  PUFF_MIN_SIZE + random.nextFloat() * (PUFF_MAX_SIZE - PUFF_MIN_SIZE));
                if (glide == 0)
                {
                    emitter.emit(this, options, center.x + x, center.y + y, center.z + z, 0, 0, 0, 0);
                }
                else
                {
                    final double length = Math.sqrt(x * x + y * y + z * z);
                    final double k = length < 1e-6 ? 0 : launchSpeed(length, glide) / length;
                    emitter.emit(this, options, center.x, center.y, center.z, x * k, y * k, z * k, glide);
                }
            }
        }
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
