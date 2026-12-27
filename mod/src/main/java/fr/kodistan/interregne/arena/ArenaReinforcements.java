package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaArcher;
import fr.kodistan.interregne.arena.entity.ArenaBannerEntity;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The reinforcement banner and its soldiers (mod/docs/mode-pvp.md, 5.6): planting, landing, who they fight and spare
 * (still while their owner is dead in the arena), and their going away. Everything timed runs from the server tick over the banners and soldiers known here, so that a
 * soldier whose chunk stopped ticking still goes on time. They go after {@code reinforcementSeconds}, at their owner's
 * exit (command, logout: the session's exit hook), at the arena's closing, and at a restart (never saved); not at their
 * owner's death.
 */
public final class ArenaReinforcements
{
    /** Ticks between the planting and the soldiers' fall. */
    public static final int LAND_TICKS = 20;
    /** Ticks the banner stands, from its planting. */
    public static final int BANNER_TICKS = 60;
    /** Height the soldiers drop from. */
    private static final double DROP_HEIGHT = 6.0D;
    /** Where the three land around the banner: two légionnaires in front, the archer behind. */
    private static final double[][] OFFSETS = {{-1.5D, 1.5D}, {1.5D, 1.5D}, {0.0D, -1.5D}};

    private static final Set<ArenaBannerEntity> BANNERS = ConcurrentHashMap.newKeySet();
    private static final Set<ArenaSoldier> TROOPS = ConcurrentHashMap.newKeySet();

    private ArenaReinforcements()
    {
    }

    /**
     * Plants a banner where the player stands or aims.
     *
     * @return why not, null when it is planted
     */
    @Nullable
    public static Component plant(final ServerPlayer player, final Vec3 at)
    {
        if (!ArenaSessions.inGame(player) || !ArenaCamps.hasSession(player) && !ArenaIncognito.is(player) || !ArenaDimensions.isArena(player.level()) || ArenaDeath.isDead(player))
        {
            return Component.translatable("interregne.arena.dev.not_in_game");
        }
        final ServerLevel level = player.serverLevel();
        final ArenaBannerEntity banner = new ArenaBannerEntity(ArenaReinforcementParts.BANNER.get(), level);
        banner.moveTo(at.x, at.y, at.z, player.getYRot(), 0);
        banner.plant(player.getUUID(), player.server.getTickCount());
        if (!level.addFreshEntity(banner))
        {
            return Component.translatable("interregne.arena.dev.not_in_game");
        }
        BANNERS.add(banner);
        sound(level, at, ArenaSounds.BANNER_PLANT);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, 12, 0.5, 0.1, 0.5, 0.02);
        player.displayClientMessage(Component.translatable("interregne.arena.reinforcements.planted"), true);
        InterregneMod.LOGGER.info("Arène : {} plante une bannière de renforts", player.getGameProfile().getName());
        return null;
    }

    static void tick(final MinecraftServer server)
    {
        if (BANNERS.isEmpty() && TROOPS.isEmpty())
        {
            return;
        }
        final int now = server.getTickCount();
        for (final ArenaBannerEntity banner : BANNERS)
        {
            if (banner.isRemoved())
            {
                BANNERS.remove(banner);
                continue;
            }
            if (!banner.landed() && now >= banner.plantedAt() + LAND_TICKS)
            {
                banner.setLanded();
                land(server, banner, now);
            }
            if (now >= banner.plantedAt() + BANNER_TICKS)
            {
                poof(banner);
                BANNERS.remove(banner);
            }
        }
        final Set<UUID> timeUp = new HashSet<>();
        for (final ArenaSoldier troop : TROOPS)
        {
            if (troop.isRemoved())
            {
                TROOPS.remove(troop);
                InterregneMod.LOGGER.info("Arène : un soldat de renfort est retiré ({})", troop.getRemovalReason());
            }
            else if (now >= troop.vanishAt())
            {
                timeUp.add(troop.getOwnerUUID());
                vanish(troop);
            }
            else if (owner(troop) == null)
            {
                InterregneMod.LOGGER.info("Arène : soldats de renfort renvoyés, leur propriétaire {} n'est plus en partie", troop.getOwnerUUID());
                vanish(troop);
            }
        }
        for (final UUID owner : timeUp)
        {
            final ServerPlayer player = owner == null ? null : server.getPlayerList().getPlayer(owner);
            if (player != null)
            {
                player.displayClientMessage(Component.translatable("interregne.arena.reinforcements.gone"), true);
            }
        }
    }

    /** The banner's three soldiers come down around it, in a cloud of dust. */
    private static void land(final MinecraftServer server, final ArenaBannerEntity banner, final int now)
    {
        final UUID ownerId = banner.owner();
        final ServerPlayer owner = ownerId == null ? null : server.getPlayerList().getPlayer(ownerId);
        if (owner == null || !inGame(owner, banner.level()))
        {
            InterregneMod.LOGGER.warn("Arène : bannière de renforts sans soldats, propriétaire {} {}", ownerId,
              owner == null ? "hors ligne" : ArenaCamps.hasSession(owner) ? "dans un autre monde" : "sans partie");
            return;
        }
        final ServerLevel level = (ServerLevel) banner.level();
        final int vanishAt = now + Config.ARENA_REINFORCEMENT_SECONDS.get() * 20;
        final float yaw = banner.getYRot();
        final double sin = Math.sin(Math.toRadians(yaw));
        final double cos = Math.cos(Math.toRadians(yaw));
        for (int i = 0; i < OFFSETS.length; i++)
        {
            final ArenaSoldier troop = i < 2 ? new ArenaSoldier(ArenaReinforcementParts.SOLDIER.get(), level)
              : new ArenaArcher(ArenaReinforcementParts.ARCHER.get(), level);
            // Offsets are (side, forward) in the banner's facing
            final double side = OFFSETS[i][0];
            final double forward = OFFSETS[i][1];
            final double x = banner.getX() + side * cos - forward * sin;
            final double z = banner.getZ() + side * sin + forward * cos;
            troop.moveTo(x, banner.getY() + DROP_HEIGHT, z, yaw, 0);
            troop.setYHeadRot(yaw);
            troop.setYBodyRot(yaw);
            troop.enlist(ownerId, vanishAt);
            if (level.addFreshEntity(troop))
            {
                TROOPS.add(troop);
            }
            else
            {
                InterregneMod.LOGGER.warn("Arène : un soldat de renfort refusé par le monde en {}", troop.blockPosition());
            }
        }
        level.sendParticles(ParticleTypes.CLOUD, banner.getX(), banner.getY() + 0.3, banner.getZ(), 60, 2.0, 0.4, 2.0, 0.05);
        sound(level, banner.position(), ArenaSounds.SOLDIERS_LAND);
    }

    /** The soldier goes in a puff of smoke. */
    static void vanish(final ArenaSoldier troop)
    {
        TROOPS.remove(troop);
        if (troop.isRemoved())
        {
            return;
        }
        if (troop.level() instanceof ServerLevel level)
        {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, troop.getX(), troop.getY() + 1.0, troop.getZ(), 15, 0.3, 0.5, 0.3, 0.02);
            sound(level, troop.position(), ArenaSounds.SOLDIERS_SMOKE);
        }
        troop.discard();
    }

    private static void poof(final ArenaBannerEntity banner)
    {
        if (banner.level() instanceof ServerLevel level)
        {
            level.sendParticles(ParticleTypes.POOF, banner.getX(), banner.getY() + 1.0, banner.getZ(), 10, 0.3, 0.6, 0.3, 0.02);
        }
        banner.discard();
    }

    private static void sound(final ServerLevel level, final Vec3 at, final SoundEvent sound)
    {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    /** At the owner's exit (and logout): their soldiers and banners go. Harmless when there are none. */
    static void dismiss(final ServerPlayer owner)
    {
        final UUID id = owner.getUUID();
        for (final ArenaSoldier troop : TROOPS)
        {
            if (id.equals(troop.getOwnerUUID()))
            {
                vanish(troop);
            }
        }
        for (final ArenaBannerEntity banner : BANNERS)
        {
            if (id.equals(banner.owner()))
            {
                BANNERS.remove(banner);
                banner.discard();
            }
        }
    }

    /** The arena closes: every soldier and banner of its level, the known ones and any loaded one in its box. */
    static void removeAll(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ArenaSoldier troop : TROOPS)
        {
            if (troop.level() == level)
            {
                vanish(troop);
            }
        }
        for (final ArenaBannerEntity banner : BANNERS)
        {
            if (banner.level() == level)
            {
                BANNERS.remove(banner);
                banner.discard();
            }
        }
        final AABB box = AABB.of(arena.box()).inflate(8);
        level.getEntities((Entity) null, box, entity -> entity instanceof ArenaSoldier || entity instanceof ArenaBannerEntity).forEach(Entity::discard);
    }

    /** The server stopped: nothing is saved, the lists start empty. */
    static void clear()
    {
        BANNERS.clear();
        TROOPS.clear();
    }

    /** The soldiers of a player, still standing (GameTests, dev commands). */
    public static List<ArenaSoldier> troopsOf(final UUID owner)
    {
        final List<ArenaSoldier> troops = new ArrayList<>();
        for (final ArenaSoldier troop : TROOPS)
        {
            if (!troop.isRemoved() && owner.equals(troop.getOwnerUUID()))
            {
                troops.add(troop);
            }
        }
        return troops;
    }

    /** The banners of a player still standing (GameTests). */
    public static List<ArenaBannerEntity> bannersOf(final UUID owner)
    {
        final List<ArenaBannerEntity> banners = new ArrayList<>();
        for (final ArenaBannerEntity banner : BANNERS)
        {
            if (!banner.isRemoved() && owner.equals(banner.owner()))
            {
                banners.add(banner);
            }
        }
        return banners;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sides

    private static boolean inGame(final ServerPlayer player, final net.minecraft.world.level.Level level)
    {
        return (ArenaCamps.hasSession(player) || ArenaIncognito.is(player)) && player.level() == level;
    }

    /** The soldier's owner, online and in an arena game in the soldier's level; null otherwise. */
    @Nullable
    public static ServerPlayer owner(final ArenaSoldier troop)
    {
        final UUID id = troop.getOwnerUUID();
        if (id == null || troop.level().isClientSide || troop.level().getServer() == null)
        {
            return null;
        }
        final ServerPlayer player = troop.level().getServer().getPlayerList().getPlayer(id);
        return player != null && inGame(player, troop.level()) ? player : null;
    }

    /**
     * Whom a soldier goes after: a living player in an arena game, not its owner, not of its owner's arena colony, not
     * dead in the arena, not under spawn protection (the blow would be lost). A player without a colony is everyone's
     * enemy. Nobody while the owner is gone, nor for a hidden admin's soldiers.
     */
    public static boolean isEnemy(final ArenaSoldier troop, @Nullable final LivingEntity target)
    {
        if (!(target instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || player.level() != troop.level())
        {
            return false;
        }
        final ServerPlayer owner = owner(troop);
        if (owner == null || owner == player || ArenaIncognito.is(owner) || !ArenaCamps.hasSession(player) || ArenaDeath.isDead(player) || ArenaDeath.isProtected(player))
        {
            return false;
        }
        return !ArenaCamps.sameColony(owner, player);
    }

    /** A player the soldier spares: its owner, or one of the owner's arena colony. */
    public static boolean isAlly(final ArenaSoldier troop, final ServerPlayer player)
    {
        if (player.getUUID().equals(troop.getOwnerUUID()))
        {
            return true;
        }
        final ServerPlayer owner = owner(troop);
        return owner != null && ArenaCamps.sameColony(owner, player);
    }

    /**
     * {@link ArenaSoldier#isAlliedTo}: its owner and their arena colony, and the soldiers of both. On a client, where the
     * colonies are not known, only the owner and the owner's other soldiers.
     */
    public static boolean allied(final ArenaSoldier troop, final Entity other)
    {
        final UUID owner = troop.getOwnerUUID();
        if (owner == null)
        {
            return false;
        }
        if (other instanceof ArenaSoldier fellow)
        {
            if (owner.equals(fellow.getOwnerUUID()))
            {
                return true;
            }
            final ServerPlayer theirs = owner(fellow);
            return theirs != null && isAlly(troop, theirs);
        }
        if (other.getUUID().equals(owner))
        {
            return true;
        }
        return other instanceof ServerPlayer player && isAlly(troop, player);
    }

    /**
     * Within a side, no damage: a soldier is never hurt by its owner, their colony or their soldiers, and a soldier
     * never hurts its own owner (an arrow of its archer). Blows between players stay with {@link ArenaCombat}.
     */
    static void onIncomingDamage(final LivingIncomingDamageEvent event)
    {
        final Entity attacker = event.getSource().getEntity();
        if (event.getEntity() instanceof ArenaSoldier troop)
        {
            if (attacker instanceof ArenaSoldier other && allied(troop, other))
            {
                event.setCanceled(true);
                return;
            }
            final ServerPlayer author = ArenaCombat.author(event.getSource());
            if (author != null && isAlly(troop, author))
            {
                event.setCanceled(true);
            }
        }
        else if (event.getEntity() instanceof ServerPlayer player && attacker instanceof ArenaSoldier troop
          && player.getUUID().equals(troop.getOwnerUUID()))
        {
            event.setCanceled(true);
        }
    }

    /**
     * {@link ArenaCombat} cancels every blow whose author is dead in the arena, and a soldier's author is its owner: the
     * soldiers would stand harmless through the owner's whole respawn countdown, while 5.6 has them fight their 30 s.
     * Runs last, cancelled events included, and lets through a soldier's blow (or its archer's arrow) on a real enemy
     * ({@link #isEnemy}: alive, in game, not protected, not of the owner's colony) when its owner is dead.
     */
    static void onIncomingDamageWhileOwnerDead(final LivingIncomingDamageEvent event)
    {
        if (event.isCanceled() && event.getSource().getEntity() instanceof ArenaSoldier troop && event.getEntity() instanceof ServerPlayer victim)
        {
            final ServerPlayer owner = owner(troop);
            if (owner != null && ArenaDeath.isDead(owner) && isEnemy(troop, victim))
            {
                event.setCanceled(false);
            }
        }
    }
}
