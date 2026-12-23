package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaLifeShard;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * Life shards (mod/docs/arenes-retours-3/coeurs.md): each arena victim drops a red heart where they fell; the first
 * fighter to pass over it gets what a red heart of a pedestal gives, even at full health. It stays
 * {@code lifeShardSeconds}. A push towards aggression: you take the life of the one you kill. No Influence, nothing
 * kept: the entity is never saved.
 */
public final class ArenaLifeShards
{
    public static final SoundEvent SOUND = ArenaSounds.HEART;
    /** How far around the shard a player's body may be to take it. */
    static final double REACH = 0.4;
    /** Shown floating at the victim's waist. */
    private static final double FLOAT = 0.6;

    private ArenaLifeShards()
    {
    }

    /** From {@link ArenaCommonParts}. */
    static void register()
    {
        ArenaScoring.addKillListener((victim, killer, result) -> {
            final ServerLevel level = (ServerLevel) victim.level();
            final String id = victim instanceof ServerPlayer player ? ArenaSessions.arenaOf(player) : null;
            final ArenaDefinition arena = id != null ? Arenas.get(id) : victim instanceof ArenaMannequin dummy ? dummy.arena() : null;
            // A fall into the void: nobody could reach a shard down there
            if (ArenaDimensions.isArena(level) && arena != null && AABB.of(arena.box()).inflate(1).contains(victim.position()))
            {
                drop(level, victim.position());
            }
        });
    }

    /** A shard where a victim fell, null when it could not be put there. */
    @Nullable
    public static ArenaLifeShard drop(final ServerLevel level, final Vec3 where)
    {
        final ArenaLifeShard shard = ArenaCommonParts.LIFE_SHARD.get().create(level);
        if (shard == null)
        {
            return null;
        }
        shard.setup(Config.ARENA_LIFE_SHARD_SECONDS.get() * 20);
        shard.moveTo(where.x, where.y + FLOAT, where.z, 0, 0);
        if (!level.addFreshEntity(shard))
        {
            InterregneMod.LOGGER.warn("Arène : éclat de vie refusé par le niveau en {}", where);
            return null;
        }
        return shard;
    }

    /** Each tick of a shard, on the server: given to the first fighter touching it. */
    public static void tick(final ArenaLifeShard shard)
    {
        if (!(shard.level() instanceof ServerLevel level))
        {
            return;
        }
        final AABB reach = shard.getBoundingBox().inflate(REACH);
        for (final ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, reach))
        {
            if (take(shard, player))
            {
                return;
            }
        }
    }

    /**
     * The player takes the shard if they can: in a game, alive, out of the safe zones, hurt or not.
     *
     * @return whether it was taken (the shard is then gone)
     */
    public static boolean take(final ArenaLifeShard shard, final ServerPlayer player)
    {
        if (shard.isRemoved() || !ArenaSessions.inGame(player) || ArenaDeath.isDead(player) || ArenaTargets.inSafeZone(player)
          || player.isSpectator())
        {
            return false;
        }
        final float before = player.getHealth();
        ArenaPedestalEffects.heart(player);
        final int healed = Math.round(player.getHealth() - before);
        shard.discard();
        final ServerLevel level = player.serverLevel();
        level.playSound(null, shard.getX(), shard.getY(), shard.getZ(), SOUND, SoundSource.PLAYERS, 1F, 1F);
        level.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.2, player.getZ(), 4, 0.3, 0.3, 0.3, 0);
        PacketDistributor.sendToPlayer(player, ArenaFxPayload.at(ArenaStreakRewards.FX, "eclat", player.position(), 0xFF4A55, 24, healed));
        ArenaPickups.tell(player, ArenaPedestalDraw.HEART, shard.position().add(0, 0.2, 0), ArenaPedestalDraw.Family.COEUR.color);
        return true;
    }
}
