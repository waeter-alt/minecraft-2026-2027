package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import fr.kodistan.interregne.network.ArenaSpawnChoicePayload;
import fr.kodistan.interregne.network.ArenaStillDeadPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dying in an arena (mod/docs/mode-pvp.md, 3.6): no death screen, no spectator mode (its menu teleports to any player of
 * any dimension). For the countdown the player stays in adventure mode, invisible with nothing in hand, invulnerable,
 * unable to move (speed, jump and gravity at 0), without collision (team arene_morts), at the arena's death view point,
 * every action of theirs cancelled and no mob after them; the client watches from above the place of death and picks
 * one of the four spawn points. Then back at the chosen point with the kit, protected until their first hit given or
 * spawnProtectionTicks (logic of AssaultRespawn). Falling under the arena's deathBelow height is a death too.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaDeath
{
    /** Fixed ids, under interregne:arene_ so that any exit takes them off with the other arena modifiers. */
    static final ResourceLocation STILL_SPEED = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_mort_vitesse");
    static final ResourceLocation STILL_JUMP = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_mort_saut");
    static final ResourceLocation STILL_GRAVITY = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_mort_gravite");

    /** How long after the countdown a client may ask for the server's word ({@link #stillDead}). */
    private static final int STUCK_TICKS = 20;

    private record Dead(int respawnAt, int spawn, Vec3 focus)
    {
    }

    private static final Map<UUID, Dead> DEAD = new ConcurrentHashMap<>();
    /** Where each living arena player last stood on a block: what the death camera shows after a fall. */
    private static final Map<UUID, Vec3> LAST_GROUND = new ConcurrentHashMap<>();
    /** Server tick until which a respawned player is protected. */
    private static final Map<UUID, Integer> PROTECTED = new ConcurrentHashMap<>();

    private ArenaDeath()
    {
    }

    public static boolean isDead(final ServerPlayer player)
    {
        return DEAD.containsKey(player.getUUID());
    }

    public static boolean isProtected(final ServerPlayer player)
    {
        final Integer until = PROTECTED.get(player.getUUID());
        return until != null && player.server.getTickCount() < until;
    }

    static void endProtection(final ServerPlayer player)
    {
        PROTECTED.remove(player.getUUID());
    }

    /** Spawn protection from now on, for {@code spawnProtectionTicks} (it still ends at the first hit given). */
    public static void startProtection(final ServerPlayer player)
    {
        PROTECTED.put(player.getUUID(), player.server.getTickCount() + Config.ARENA_SPAWN_PROTECTION_TICKS.get());
    }

    /** The spawn a dead player will come back at (preselected, then picked), -1 when not dead. */
    public static int chosenSpawn(final ServerPlayer player)
    {
        final Dead dead = DEAD.get(player.getUUID());
        return dead == null ? -1 : dead.spawn();
    }

    /** The place the death camera looks at, null when not dead. */
    @Nullable
    public static Vec3 deathFocus(final ServerPlayer player)
    {
        final Dead dead = DEAD.get(player.getUUID());
        return dead == null ? null : dead.focus();
    }

    /**
     * What the death camera looks at. A fall under {@code deathBelow} happens below the arena, under its floor or in the
     * void: the camera shows where the player last stood instead, or at least the arena's ground height.
     */
    static Vec3 focus(final Vec3 death, @Nullable final Vec3 lastGround, final int deathBelow, @Nullable final Integer ground)
    {
        if (death.y >= deathBelow)
        {
            return death;
        }
        if (lastGround != null)
        {
            return lastGround;
        }
        return new Vec3(death.x, ground != null ? ground : deathBelow, death.z);
    }

    /**
     * The spawn whose nearest enemy is the farthest away.
     *
     * @param fallback the index taken when there is no enemy
     */
    public static int farthest(final List<BlockPos> spawns, final List<Vec3> enemies, final int fallback)
    {
        if (enemies.isEmpty())
        {
            return fallback;
        }
        int best = fallback;
        double bestDistance = -1;
        for (int i = 0; i < spawns.size(); i++)
        {
            final Vec3 spawn = Vec3.atBottomCenterOf(spawns.get(i));
            double nearest = Double.MAX_VALUE;
            for (final Vec3 enemy : enemies)
            {
                nearest = Math.min(nearest, spawn.distanceToSqr(enemy));
            }
            if (nearest > bestDistance)
            {
                bestDistance = nearest;
                best = i;
            }
        }
        return best;
    }

    /** The spawn farthest from the player's living enemies in the arena, one at random when there is none. */
    static int pickSpawn(final ServerPlayer player, final ArenaDefinition arena, final ServerLevel level)
    {
        final List<Vec3> enemies = new ArrayList<>();
        for (final ServerPlayer other : level.players())
        {
            if (other != player && ArenaCamps.hasSession(other) && !isDead(other) && !ArenaCamps.sameColony(player, other))
            {
                enemies.add(other.position());
            }
        }
        return farthest(arena.spawns().stream().map(ArenaDefinition.Placement::pos).toList(), enemies,
          RandomSource.create().nextInt(arena.spawns().size()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Death and respawn

    /** Called instead of the death: credit, then the arena death state for respawnSeconds. */
    static void die(final ServerPlayer player, final DamageSource source)
    {
        if (ArenaItemParts.lastChance(player, source))
        {
            return;
        }
        final String arenaId = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = arenaId == null ? null : Arenas.get(arenaId);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        final ArenaKillCredit.Kill kill = ArenaKillCredit.onDeath(player, source);
        PROTECTED.remove(player.getUUID());
        final Vec3 lastGround = LAST_GROUND.remove(player.getUUID());

        // The kit goes (given again at the respawn): nothing in hand nor on the body of an invisible player
        ArenaSessions.beforeDeathClear(player);
        ArenaStash.bestEffort(player, "grille et curseur à la mort", () -> ArenaSessions.destroyGridAndCarried(player));
        player.getInventory().clearContent();
        ArenaStash.bestEffort(player, "accessoires à la mort", () -> ArenaAccessories.clear(player));
        ArenaStash.bestEffort(player, "curios à la mort", () -> ArenaCurios.clear(player));
        ArenaStash.bestEffort(player, "effets à la mort", player::removeAllEffects);
        ArenaSessions.removeArenaModifiers(player);
        ArenaSessions.refresh(player);
        ArenaSessions.onArenaDeath(player);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
        player.setInvisible(true);
        still(player, Attributes.MOVEMENT_SPEED, STILL_SPEED);
        still(player, Attributes.JUMP_STRENGTH, STILL_JUMP);
        still(player, Attributes.GRAVITY, STILL_GRAVITY);
        ArenaTeams.joinDead(player);

        if (arena == null || level == null || arena.spawns().isEmpty())
        {
            // No arena to come back to (closed meanwhile): the exit that follows gives everything back
            DEAD.put(player.getUUID(), new Dead(player.server.getTickCount(), 0, player.position()));
            return;
        }
        final int spawn = pickSpawn(player, arena, level);
        final int ticks = Config.ARENA_RESPAWN_SECONDS.get() * 20;
        final Vec3 death = focus(player.position(), lastGround, arena.deathBelow(), arena.ground());
        DEAD.put(player.getUUID(), new Dead(player.server.getTickCount() + ticks, spawn, death));
        ArenaKO.play(level, death, source);
        final BlockPos view = arena.deathViewOrDefault();
        // Also what ends a fall into the void: no void damage over and over up there
        player.teleportTo(level, view.getX() + 0.5, view.getY(), view.getZ() + 0.5, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);

        final ServerPlayer killer = kill.killer() == null ? null : player.server.getPlayerList().getPlayer(kill.killer());
        PacketDistributor.sendToPlayer(player, new ArenaDeathPayload(true, ticks, death,
          arena.spawns().stream().map(ArenaDefinition.Placement::pos).toList(), spawn,
          new BlockPos(arena.box().minX(), arena.box().minY(), arena.box().minZ()), new BlockPos(arena.box().maxX(), arena.box().maxY(), arena.box().maxZ()),
          killer == null ? "" : killer.getGameProfile().getName()));
    }

    private static void still(final ServerPlayer player, final Holder<Attribute> attribute, final ResourceLocation id)
    {
        final AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null)
        {
            // Transient: never saved with the player, a crash cannot leave them stuck
            instance.addOrUpdateTransientModifier(new AttributeModifier(id, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** The spawn point picked on the respawn screen, taken while the countdown runs. */
    public static void choose(final ServerPlayer player, final int spawn)
    {
        final String arenaId = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = arenaId == null ? null : Arenas.get(arenaId);
        DEAD.computeIfPresent(player.getUUID(), (uuid, dead) -> arena != null && spawn >= 0 && spawn < arena.spawns().size()
          ? new Dead(dead.respawnAt(), spawn, dead.focus()) : dead);
    }

    public static void onChoice(final ArenaSpawnChoicePayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            choose(player, payload.spawn());
        }
    }

    /**
     * Back at the chosen spawn with the kit, under protection. Each step on its own, and the client told whatever
     * happens: one that throws must not leave the player behind a respawn screen the server has already forgotten.
     */
    static void respawn(final ServerPlayer player)
    {
        final Dead dead = DEAD.remove(player.getUUID());
        final String arenaId = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = arenaId == null ? null : Arenas.get(arenaId);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        try
        {
            ArenaStash.bestEffort(player, "effets à la réapparition", player::removeAllEffects);
            player.setInvisible(false);
            ArenaStash.bestEffort(player, "modificateurs à la réapparition", () -> ArenaSessions.removeArenaModifiers(player));
            ArenaSessions.refresh(player);
            ArenaStash.bestEffort(player, "kit à la réapparition", () -> {
                player.getInventory().clearContent();
                ArenaSessions.giveBaseKit(player);
            });
            ArenaStash.bestEffort(player, "équipe à la réapparition", () -> ArenaTeams.joinCamp(player));
            if (level != null && !arena.spawns().isEmpty())
            {
                final ArenaDefinition.Placement spawn = arena.spawns().get(dead == null ? 0 : Math.min(dead.spawn(), arena.spawns().size() - 1));
                player.teleportTo(level, spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), 0);
            }
            ArenaSessions.onAppear(player);
            ArenaStash.bestEffort(player, "score à la réapparition", () -> ArenaScoring.rebase(player));
            startProtection(player);
        }
        finally
        {
            PacketDistributor.sendToPlayer(player, ArenaDeathPayload.ALIVE);
        }
        ArenaStash.bestEffort(player, "HUD à la réapparition", () -> ArenaHud.push(player));
    }

    /**
     * The client's respawn screen outlived its countdown: « am I still dead? ». Never a way back to life early, only the
     * server's word again, for a packet or a screen gone wrong.
     */
    public static void onStillDead(final ArenaStillDeadPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            stillDead(player);
        }
    }

    /** @return whether the player was told they are alive: false while their countdown runs */
    public static boolean stillDead(final ServerPlayer player)
    {
        final Dead dead = DEAD.get(player.getUUID());
        if (dead != null && dead.respawnAt() > player.server.getTickCount() - STUCK_TICKS)
        {
            return false;
        }
        if (dead != null)
        {
            InterregneMod.LOGGER.warn("Arène : {} n'a pas réapparu à temps, on le relève", player.getGameProfile().getName());
            release(player);
        }
        PacketDistributor.sendToPlayer(player, ArenaDeathPayload.ALIVE);
        return true;
    }

    /** Out of the death state whatever the arena says: back at a spawn in a game, freed of every restriction otherwise. */
    private static void release(final ServerPlayer player)
    {
        if (ArenaSessions.inGame(player))
        {
            ArenaSessions.safely(player, "réapparition dans l'arène", () -> respawn(player));
            return;
        }
        forget(player);
        ArenaStash.bestEffort(player, "effets de mort retirés", () -> player.removeEffect(MobEffects.INVISIBILITY));
        ArenaStash.bestEffort(player, "modificateurs de mort retirés", () -> ArenaSessions.removeArenaModifiers(player));
        ArenaStash.bestEffort(player, "équipe des morts quittée", () -> ArenaTeams.leave(player));
    }

    /** At the exit: nothing of the death state stays (the exit takes off the effects, modifiers and team). */
    static void forget(final ServerPlayer player)
    {
        final boolean dead = DEAD.remove(player.getUUID()) != null;
        PROTECTED.remove(player.getUUID());
        LAST_GROUND.remove(player.getUUID());
        ArenaKillCredit.forget(player.getUUID());
        if (dead)
        {
            player.setInvisible(false);
            PacketDistributor.sendToPlayer(player, ArenaDeathPayload.ALIVE);
        }
    }

    static void clear()
    {
        DEAD.clear();
        PROTECTED.clear();
        LAST_GROUND.clear();
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        final int now = server.getTickCount();
        for (final Map.Entry<UUID, Dead> entry : List.copyOf(DEAD.entrySet()))
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null)
            {
                DEAD.remove(entry.getKey());
            }
            else if (entry.getValue().respawnAt() <= now)
            {
                release(player);
            }
        }
        PROTECTED.values().removeIf(until -> until <= now);
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final String arenaId = ArenaSessions.arenaOf(player);
            if (arenaId == null || isDead(player) || ArenaIncognito.is(player) || !ArenaDimensions.isArena(player.level()))
            {
                continue;
            }
            final ArenaDefinition arena = Arenas.get(arenaId);
            if (arena != null && player.getY() < arena.deathBelow())
            {
                player.hurt(player.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
                continue;
            }
            // Thrown out by the sides or the top (ArenaBounds); a creative player flying around the arena is left alone
            if (arena != null && !player.isCreative() && player.level() == ArenaImporter.level(server, arena)
                  && ArenaBounds.out(arena, player.getX(), player.getY(), player.getZ()))
            {
                player.hurt(player.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
                continue;
            }
            // From the block under the feet, not onGround(): the server only knows that one from the client's packets
            final BlockPos under = BlockPos.containing(player.getX(), player.getY() - 0.05, player.getZ());
            if (!player.level().getBlockState(under).getCollisionShape(player.level(), under).isEmpty())
            {
                LAST_GROUND.put(player.getUUID(), player.position());
            }
            if (now % 4 == 0 && isProtected(player))
            {
                halo(player);
            }
        }
    }

    /** A ring of sparks around a protected player, seen by everyone. */
    private static void halo(final ServerPlayer player)
    {
        final double angle = (player.server.getTickCount() % 40) / 40.0 * Math.PI * 2;
        for (int i = 0; i < 3; i++)
        {
            final double a = angle + i * Math.PI * 2 / 3;
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX() + Math.cos(a) * 0.7, player.getY() + 1.0,
              player.getZ() + Math.sin(a) * 0.7, 1, 0, 0, 0, 0);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Nothing a dead player does counts, nothing targets them

    @SubscribeEvent
    public static void onAttack(final AttackEntityEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && isDead(player))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(final PlayerInteractEvent.RightClickItem event)
    {
        cancelForDead(event);
    }

    @SubscribeEvent
    public static void onRightClickBlock(final PlayerInteractEvent.RightClickBlock event)
    {
        cancelForDead(event);
    }

    @SubscribeEvent
    public static void onLeftClickBlock(final PlayerInteractEvent.LeftClickBlock event)
    {
        cancelForDead(event);
    }

    @SubscribeEvent
    public static void onEntityInteract(final PlayerInteractEvent.EntityInteract event)
    {
        cancelForDead(event);
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(final PlayerInteractEvent.EntityInteractSpecific event)
    {
        cancelForDead(event);
    }

    private static void cancelForDead(final PlayerInteractEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && isDead(player) && event instanceof net.neoforged.bus.api.ICancellableEvent cancellable)
        {
            cancellable.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onUseItem(final LivingEntityUseItemEvent.Start event)
    {
        if (event.getEntity() instanceof ServerPlayer player && isDead(player))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPickup(final ItemEntityPickupEvent.Pre event)
    {
        if (event.getPlayer() instanceof ServerPlayer player && isDead(player))
        {
            event.setCanPickup(TriState.FALSE);
        }
    }

    /** Mobs and soldiers leave the dead alone. */
    @SubscribeEvent
    public static void onTarget(final LivingChangeTargetEvent event)
    {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player && isDead(player))
        {
            event.setCanceled(true);
        }
    }

    /** Spells and potions have no hold on the dead, save the invisibility that hides them. */
    @SubscribeEvent
    public static void onEffect(final MobEffectEvent.Applicable event)
    {
        if (event.getEntity() instanceof ServerPlayer player && isDead(player) && !event.getEffectInstance().is(MobEffects.INVISIBILITY))
        {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }
}
