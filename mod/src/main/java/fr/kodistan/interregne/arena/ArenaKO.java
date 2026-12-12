package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.network.ArenaShakePayload;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The knock-out of an arena death, players and training dummy alike (demande de Duncan du 2026-12-12) : the victim is
 * flung away from the blow, a golden streak climbs for half a second, then bursts like a firework, with a crack heard
 * across the arena and the camera of those near shaken. Purely visual: the death itself (credit, score, respawn) is
 * untouched. All server particles, forced to the players near (a common particle is not seen past 32 blocks).
 */
public final class ArenaKO
{
    /** Blocks the streak climbs per tick, and for how many ticks before the burst. */
    static final double STREAK_SPEED = 1.1;
    static final int STREAK_TICKS = 9;
    /** Players this close see it; this close, their camera is shaken by the burst. */
    static final double FX_RANGE = 96;
    static final double SHAKE_RANGE = 12;
    static final float SHAKE_MAX = 1.6F;
    static final int SHAKE_TICKS = 8;

    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1.0F, 0.82F, 0.25F), 2.2F);
    private static final DustParticleOptions WHITE = new DustParticleOptions(new Vector3f(1.0F, 1.0F, 0.95F), 1.6F);

    private static final List<KO> PENDING = new ArrayList<>();
    private static int played;

    private static final class KO
    {
        private final ServerLevel level;
        private final Vec3 from;
        private final Vec3 direction;
        private int age;

        private KO(final ServerLevel level, final Vec3 from, final Vec3 direction)
        {
            this.level = level;
            this.from = from;
            this.direction = direction;
        }

        private Vec3 head()
        {
            return from.add(direction.scale(STREAK_SPEED * Math.min(age, STREAK_TICKS)));
        }
    }

    private ArenaKO()
    {
    }

    /** From {@link ArenaItemParts#register}, with the other arena effects' ticking. */
    static void register()
    {
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> PENDING.clear());
    }

    /**
     * The knock-out of a victim at {@code at} (feet), flung away from whoever dealt the blow.
     *
     * @param source the deadly damage, for the direction: straight up without an attacker (void, lava, trap)
     */
    public static void play(final ServerLevel level, final Vec3 at, @Nullable final DamageSource source)
    {
        final Entity by = source == null ? null : source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        final Vec3 from = at.add(0, 1, 0);
        final Vec3 direction = launch(by == null ? null : by.position(), at);
        played++;
        // The blow: a flash and a crack where the victim stood
        send(level, from, ParticleTypes.FLASH, 1, 0, 0);
        send(level, from, ParticleTypes.CRIT, 30, 0.4, 0.6);
        send(level, from, ParticleTypes.CLOUD, 12, 0.3, 0.08);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 2.5F, 0.7F);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 3F, 0.8F);
        PENDING.add(new KO(level, from, direction));
    }

    /**
     * Where a victim flies: away from the attacker and up, mostly up (the burst must stay in sight, not behind a wall).
     * Straight up without an attacker or with one right on top.
     */
    static Vec3 launch(@Nullable final Vec3 attacker, final Vec3 victim)
    {
        final Vec3 up = new Vec3(0, 1, 0);
        if (attacker == null)
        {
            return up;
        }
        final Vec3 away = new Vec3(victim.x - attacker.x, 0, victim.z - attacker.z);
        if (away.lengthSqr() < 1.0E-4)
        {
            return up;
        }
        return away.normalize().scale(0.55).add(up).normalize();
    }

    private static void tick()
    {
        final Iterator<KO> all = PENDING.iterator();
        while (all.hasNext())
        {
            final KO ko = all.next();
            ko.age++;
            final Vec3 head = ko.head();
            if (ko.age < STREAK_TICKS)
            {
                // The streak: a golden head with sparks, a white trail behind it
                send(ko.level, head, GOLD, 10, 0.15, 0);
                send(ko.level, head, ParticleTypes.END_ROD, 4, 0.1, 0.02);
                send(ko.level, head, ParticleTypes.FIREWORK, 3, 0.1, 0.05);
                send(ko.level, head.subtract(ko.direction.scale(STREAK_SPEED * 0.5)), WHITE, 6, 0.1, 0);
                continue;
            }
            if (ko.age == STREAK_TICKS)
            {
                burst(ko.level, head);
            }
            else if (ko.age == STREAK_TICKS + 4)
            {
                send(ko.level, head, ParticleTypes.FIREWORK, 40, 1.2, 0.15);
                ko.level.playSound(null, head.x, head.y, head.z, SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, SoundSource.PLAYERS, 4F, 1F);
            }
            else if (ko.age > STREAK_TICKS + 4)
            {
                all.remove();
            }
        }
    }

    /** The star that pops: a flash, a ring of gold, sparks in every direction, a crack and a shaken camera. */
    private static void burst(final ServerLevel level, final Vec3 at)
    {
        send(level, at, ParticleTypes.FLASH, 2, 0.2, 0);
        send(level, at, ParticleTypes.EXPLOSION_EMITTER, 1, 0, 0);
        send(level, at, ParticleTypes.FIREWORK, 90, 0.2, 0.45);
        send(level, at, ParticleTypes.END_ROD, 40, 0.2, 0.3);
        send(level, at, GOLD, 50, 1.4, 0);
        for (int i = 0; i < 24; i++)
        {
            final double angle = Math.PI * 2 * i / 24;
            send(level, at.add(Math.cos(angle) * 2.2, 0, Math.sin(angle) * 2.2), WHITE, 2, 0.05, 0);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, SoundSource.PLAYERS, 5F, 0.8F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.5F, 1.3F);
        for (final ServerPlayer player : level.players())
        {
            final double distance = player.position().distanceTo(at);
            if (distance < SHAKE_RANGE)
            {
                PacketDistributor.sendToPlayer(player, new ArenaShakePayload((float) (SHAKE_MAX * (1 - distance / SHAKE_RANGE)), SHAKE_TICKS));
            }
        }
    }

    private static void send(final ServerLevel level, final Vec3 at, final ParticleOptions option, final int count, final double spread, final double speed)
    {
        for (final ServerPlayer player : level.players())
        {
            if (player.position().distanceTo(at) <= FX_RANGE)
            {
                level.sendParticles(player, option, true, at.x, at.y, at.z, count, spread, spread, spread, speed);
            }
        }
    }

    /** For the GameTests: knock-outs played since the server started. */
    public static int playedForTest()
    {
        return played;
    }
}
