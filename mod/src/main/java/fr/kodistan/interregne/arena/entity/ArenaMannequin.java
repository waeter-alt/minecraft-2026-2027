package fr.kodistan.interregne.arena.entity;

import fr.kodistan.interregne.arena.ArenaBounds;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaMannequins;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.giant.ArenaStun;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The training dummy (demande de Duncan du 2026-12-12): a person drawn with a MineColonies citizen's model, to try in
 * the arena what killing a player does. The arena takes it for a player of another colony: killed in an arena, it
 * goes through the very death of a player (credit, score and Influence, the announcer, the crowd, the feed, the
 * knock-out) through {@link ArenaMannequins#onDeath}. A plain mob of ours, nothing of a MineColonies citizen (those
 * froze the 2025 server): it stands still, only looks at the players near, takes damage and knockback. Never saved.
 */
public class ArenaMannequin extends PathfinderMob implements ArenaEntity
{
    public static final String NAME = "Mannequin";

    /** Knocked to the ground by a red giant's hammer (ArenaStun): drawn flat, a low box, frozen. */
    private static final EntityDataAccessor<Boolean> LYING = SynchedEntityData.defineId(ArenaMannequin.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDimensions LYING_SIZE = EntityDimensions.scalable(0.9F, 0.6F).withEyeHeight(0.4F);

    /** The arena it was put in, kept once known: thrown out of the box, it still knows where it died. */
    @Nullable
    private String arenaId;

    public ArenaMannequin(final EntityType<? extends ArenaMannequin> type, final Level level)
    {
        super(type, level);
        setPersistenceRequired();
        // A plain name, as a player's: the feed and the log read it on the server, where no translation is loaded
        setCustomName(Component.literal(NAME));
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder attributes()
    {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        builder.define(LYING, false);
    }

    public boolean isLying()
    {
        return entityData.get(LYING);
    }

    /** Set by ArenaStun only. */
    public void setLying(final boolean lying)
    {
        entityData.set(LYING, lying);
        refreshDimensions();
    }

    @Override
    public void onSyncedDataUpdated(final EntityDataAccessor<?> key)
    {
        super.onSyncedDataUpdated(key);
        if (LYING.equals(key))
        {
            refreshDimensions();
        }
    }

    @Override
    protected EntityDimensions getDefaultDimensions(final Pose pose)
    {
        return isLying() ? LYING_SIZE : super.getDefaultDimensions(pose);
    }

    /** Lying, no AI runs: it stops looking at the players near (the gaze is frozen), knockback still moves it. */
    @Override
    protected boolean isImmobile()
    {
        return super.isImmobile() || isLying();
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8));
    }

    /** The arena of this dummy: the one it was first seen in, null for one put outside the arenas. */
    @Nullable
    public ArenaDefinition arena()
    {
        if (arenaId == null && level() instanceof ServerLevel server)
        {
            final ArenaDefinition here = arenaAt(server, position());
            arenaId = here == null ? null : here.id();
        }
        return arenaId == null ? null : Arenas.get(arenaId);
    }

    /** The arena's limits are a player's: under {@code mortSous} or out of the box (ArenaBounds), it is dead. */
    @Override
    public void tick()
    {
        super.tick();
        if (!level().isClientSide() && isAlive())
        {
            final ArenaDefinition arena = arena();
            if (arena != null && (getY() < arena.deathBelow() || ArenaBounds.out(arena, getX(), getY(), getZ())))
            {
                hurt(damageSources().fellOutOfWorld(), Float.MAX_VALUE);
            }
        }
    }

    /** Killed in an arena: the death of a player, then gone in the knock-out. Elsewhere, a mob's death. */
    @Override
    public void die(final DamageSource source)
    {
        if (!level().isClientSide())
        {
            ArenaStun.clear(this);
        }
        if (!isRemoved() && !dead && level() instanceof ServerLevel server && ArenaMannequins.onDeath(this, server, source))
        {
            dead = true;
            discard();
            return;
        }
        super.die(source);
    }

    /** The arena whose box holds this point of an arena dimension, null elsewhere. */
    @Nullable
    public static ArenaDefinition arenaAt(final ServerLevel level, final Vec3 at)
    {
        if (!ArenaDimensions.isArena(level))
        {
            return null;
        }
        for (final ArenaDefinition arena : Arenas.all())
        {
            if (ArenaImporter.level(level.getServer(), arena) == level && AABB.of(arena.box()).inflate(1).contains(at))
            {
                return arena;
            }
        }
        return null;
    }

    /** The living dummies of an arena. */
    public static List<ArenaMannequin> in(final ServerLevel level, final ArenaDefinition arena)
    {
        return level.getEntitiesOfClass(ArenaMannequin.class, AABB.of(arena.box()).inflate(1), ArenaMannequin::isAlive);
    }
}
