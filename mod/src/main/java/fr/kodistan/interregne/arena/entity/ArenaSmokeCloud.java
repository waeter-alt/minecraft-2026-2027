package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
 * The smoke bomb's cloud (retours 1, point 10): {@link #LIFE_TICKS} of thick grey smoke over a ball of
 * {@link #RADIUS} blocks, drawn by the client alone (campfire smoke, seen from afar), hiding everyone in it; each second
 * the thrower's enemies in it are blinded for 2 s. Enemies: arena players of another colony than the thrower's at the
 * throw. Never saved; the arena's closing takes it away.
 */
public class ArenaSmokeCloud extends Entity implements ArenaEntity
{
    public static final int LIFE_TICKS = 8 * 20;
    public static final double RADIUS = 4;
    private static final int BLIND_TICKS = 40;

    @Nullable
    private UUID owner;
    @Nullable
    private Integer colony;

    public ArenaSmokeCloud(final EntityType<? extends ArenaSmokeCloud> type, final Level level)
    {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public void setup(@Nullable final UUID owner, @Nullable final Integer colony, final Vec3 at)
    {
        this.owner = owner;
        this.colony = colony;
        moveTo(at.x, at.y, at.z);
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
            if (tickCount < LIFE_TICKS - 20)
            {
                smoke();
            }
            return;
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

    /** Blinds the thrower's enemies in the cloud, now. Public for the GameTests. */
    public void pulse()
    {
        if (level().isClientSide)
        {
            return;
        }
        for (final ServerPlayer player : level().getEntitiesOfClass(ServerPlayer.class, new AABB(position(), position()).inflate(RADIUS),
          player -> player.position().add(0, 1, 0).distanceTo(position()) <= RADIUS + 0.5))
        {
            if (enemy(player))
            {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0, false, false, true));
            }
        }
    }

    private boolean enemy(final ServerPlayer player)
    {
        return !player.getUUID().equals(owner) && ArenaSessions.inGame(player) && !ArenaDeath.isDead(player) && ArenaCamps.hasSession(player)
          && !(colony != null && colony.equals(ArenaCamps.colonyOf(player)));
    }

    private void smoke()
    {
        for (int i = 0; i < 6; i++)
        {
            final double angle = random.nextDouble() * Math.PI * 2;
            final double distance = Math.sqrt(random.nextDouble()) * RADIUS;
            level().addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, getX() + Math.cos(angle) * distance,
              getY() + random.nextDouble() * 2.5, getZ() + Math.sin(angle) * distance, 0, 0.005, 0);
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
