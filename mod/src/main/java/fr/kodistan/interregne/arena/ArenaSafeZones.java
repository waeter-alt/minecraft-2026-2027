package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The safe zones of the open arena (mod/docs/arenes-gameplay.md, 3): the four spawn balconies, where nobody takes nor
 * deals damage, nobody shoots, and nobody stays.
 * <ul>
 *   <li>One gets in only by appearing there (the entry and each respawn, {@link ArenaSessions#addAppearHook}): the
 *   player is then {@linkplain #allowed allowed} in that zone until they leave it. Anybody else in a zone (grapple,
 *   Rage, bat, a launchpad aimed wrong, an ally too) is sent to its {@code sortie} point at once, with a push towards
 *   the arena, and is not protected meanwhile.</li>
 *   <li>Damage: none to an allowed player in their zone, none from a player standing in a zone as the direct author
 *   (melee). Not walked back to an owner: a soldier whose master waits on a balcony still fights, and an arrow shot
 *   before its shooter died and came back on a balcony still hurts. The void goes through.</li>
 *   <li>No shooting: a projectile or an effect cloud thrown from a zone is taken away as it comes, one that comes into
 *   a zone from outside vanishes, using an item that is not food is refused, and so is a blow.</li>
 *   <li>{@code safeZoneSeconds} after appearing, the zone's pad throws the player out ({@link ArenaLaunch}); the kit
 *   menu open delays it once by {@code safeZoneMenuExtraSeconds}. The spawn protection starts when they leave.</li>
 *   <li>The counter changes kits for an allowed player in their zone ({@link ArenaLoadout#setCounterRule}); in an arena
 *   without safe zones, the rule of the lots 1 to 4 stays (just after appearing).</li>
 * </ul>
 * An arena without safe zones in its file goes on as before: nothing here applies to it.
 */
public final class ArenaSafeZones
{
    public static final SoundEvent REPEL_SOUND = ArenaSounds.of("arene.zone.repousse");
    public static final SoundEvent EJECT_SOUND = ArenaSounds.of("arene.zone.ejection");
    public static final SoundEvent TICK_SOUND = ArenaSounds.of("arene.zone.tictac");
    /** An ejected player still in their zone after this long (a client that did not follow) is thrown again. */
    private static final int LEAVING_TICKS = 40;
    /** The same message is not said again before this. */
    private static final int MESSAGE_TICKS = 60;
    /** How hard an intruder is pushed off the balcony, towards the arena. */
    private static final double REPEL_PUSH = 0.55;

    /** A player allowed in a zone: where, since when, until when. */
    private static final class Stay
    {
        final String side;
        final int since;
        int deadline;
        boolean extended;
        /** Tick of the throw-out, -1 before it. */
        int ejectedAt = -1;

        Stay(final String side, final int since, final int deadline)
        {
            this.side = side;
            this.since = since;
            this.deadline = deadline;
        }
    }

    private static final Map<UUID, Stay> ALLOWED = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> LAST_MESSAGE = new ConcurrentHashMap<>();
    /** Harmful effects a gimmick casts on the whole arena on purpose: a safe zone does not shelter from them. */
    private static final Set<Holder<MobEffect>> WHOLE_ARENA_EFFECTS = ConcurrentHashMap.newKeySet();

    static
    {
        // The blackout of les Ténèbres (mod/docs/arenes-gameplay.md, 4.6): nobody hides from it on a balcony
        WHOLE_ARENA_EFFECTS.add(MobEffects.DARKNESS);
    }

    private ArenaSafeZones()
    {
    }

    /** From {@link ArenaSafeZoneParts}. */
    static void register()
    {
        ArenaSessions.addAppearHook(ArenaSafeZones::onAppear);
        ArenaSessions.addDeathHook(ArenaSafeZones::forget);
        ArenaSessions.addExitHook(ArenaSafeZones::forget);
        ArenaRuntime.addCloseHook((level, arena) -> ALLOWED.clear());
        ArenaRuntime.addTimer(ArenaSafeZones::tick);
        ArenaRuntime.addFixture(ArenaSafeZones::placeReturnPortals);
        ArenaRuntime.addCloseHook((level, arena) -> removeReturnPortals(level, arena, false));
        ArenaDamageRules.addCancel(ArenaSafeZones::cancels);
        ArenaTargets.setSafeZoneTest(player -> zoneOf(player) != null);
        ArenaLoadout.setCounterRule(ArenaSafeZones::mayUseCounter);
        ArenaEvents.addStateProvider(ArenaSafeZones::fillState);

        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, ArenaSafeZones::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickItem.class, ArenaSafeZones::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(LivingEntityUseItemEvent.Start.class, ArenaSafeZones::onUseItem);
        NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, ArenaSafeZones::onAttack);
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Applicable.class, ArenaSafeZones::onEffect);
    }

    /** A harmful effect a gimmick casts on the whole arena, which a safe zone must not keep off. */
    public static void addWholeArenaEffect(final Holder<MobEffect> effect)
    {
        WHOLE_ARENA_EFFECTS.add(effect);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Who is where

    /** The safe zones of the player's arena, empty out of an arena or for one without them. */
    private static List<ArenaLayout.SafeZone> zones(final ServerPlayer player)
    {
        final String id = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = id == null ? null : Arenas.get(id);
        if (arena == null || !player.level().dimension().location().equals(arena.dimension()))
        {
            return List.of();
        }
        return ArenaLayouts.get(id).safeZones();
    }

    /** The safe zone the player stands in (theirs or not), null when none. */
    @Nullable
    public static ArenaLayout.SafeZone zoneOf(final ServerPlayer player)
    {
        for (final ArenaLayout.SafeZone zone : zones(player))
        {
            if (zone.contains(player.position()))
            {
                return zone;
            }
        }
        return null;
    }

    /** Whether the player appeared in a zone and has not left it since. */
    public static boolean allowed(final ServerPlayer player)
    {
        return ALLOWED.containsKey(player.getUUID());
    }

    /** Allowed and standing in that zone: no damage given nor taken, the counter open. */
    public static boolean sheltered(final ServerPlayer player)
    {
        final Stay stay = ALLOWED.get(player.getUUID());
        if (stay == null)
        {
            return false;
        }
        final ArenaLayout.SafeZone zone = zoneOf(player);
        return zone != null && zone.side().equals(stay.side);
    }

    /** Ticks before the player is thrown out of their zone, -1 when not sheltered in one. */
    public static int ticksLeft(final ServerPlayer player)
    {
        final Stay stay = ALLOWED.get(player.getUUID());
        if (stay == null || !sheltered(player))
        {
            return -1;
        }
        return Math.max(0, stay.deadline - player.server.getTickCount());
    }

    /** The player allowed in this zone from now on, as if they had appeared there (appearing, the dev command). */
    public static void allow(final ServerPlayer player, final ArenaLayout.SafeZone zone)
    {
        final int now = player.server.getTickCount();
        ALLOWED.put(player.getUUID(), new Stay(zone.side(), now, now + Config.ARENA_SAFE_ZONE_SECONDS.get() * 20));
        ArenaEvents.push(player);
    }

    /** Put back at a spawn without a death (last-chance totem): sheltered there as after a respawn. */
    static void appeared(final ServerPlayer player)
    {
        onAppear(player);
    }

    private static void onAppear(final ServerPlayer player)
    {
        ALLOWED.remove(player.getUUID());
        final ArenaLayout.SafeZone zone = zoneOf(player);
        if (zone != null)
        {
            allow(player, zone);
        }
    }

    private static void forget(final ServerPlayer player)
    {
        ALLOWED.remove(player.getUUID());
        LAST_MESSAGE.remove(player.getUUID());
    }

    /** In an arena with safe zones, the counter is for the sheltered; otherwise the lots 1 to 4 rule (just appeared). */
    private static boolean mayUseCounter(final ServerPlayer player)
    {
        if (zones(player).isEmpty())
        {
            return ArenaLoadout.justAppeared(player);
        }
        return sheltered(player);
    }

    private static void fillState(final ServerPlayer player, final ArenaGimmickPayload.Builder builder)
    {
        final Stay stay = ALLOWED.get(player.getUUID());
        if (stay != null && sheltered(player))
        {
            builder.safeZoneTicks = Math.max(0, stay.deadline - player.server.getTickCount());
            builder.safeZoneTotal = Math.max(1, stay.deadline - stay.since);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick of the open arena

    private static void tick(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        final List<ArenaLayout.SafeZone> zones = ArenaLayouts.get(arena).safeZones();
        if (zones.isEmpty())
        {
            return;
        }
        final int now = level.getServer().getTickCount();
        for (final ServerPlayer player : players)
        {
            if (ArenaDeath.isDead(player) || player.level() != level)
            {
                continue;
            }
            final ArenaLayout.SafeZone zone = zoneOf(player);
            final Stay stay = ALLOWED.get(player.getUUID());
            if (stay != null && zone != null && zone.side().equals(stay.side))
            {
                returnPortalCheck(player, zone, now);
                stayIn(player, zone, stay, now);
                continue;
            }
            if (stay != null)
            {
                left(player);
            }
            if (zone != null)
            {
                repel(level, arena, player, zone, now);
            }
        }
        for (final ArenaLayout.SafeZone zone : zones)
        {
            sweep(level, zone);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Return portal: against the wall facing the throw-out, a way back to the hall of portals

    /** The doorway of a zone: a 2-wide, 2-high opening in a crying-obsidian frame, in the plane against the far wall. */
    record ReturnPortal(net.minecraft.core.BlockPos low, boolean alongX, net.minecraft.world.phys.AABB doorway,
      List<net.minecraft.core.BlockPos> frame)
    {
    }

    /**
     * Derived from the layout, no new data: the plane is the box's edge opposite the opening (the pad looks towards
     * {@code exit}), the doorway is centred on the pad's line.
     */
    static ReturnPortal returnPortal(final ArenaLayout.SafeZone zone)
    {
        final net.minecraft.core.BlockPos pad = zone.pad();
        final net.minecraft.core.BlockPos exit = zone.exit();
        final net.minecraft.world.level.levelgen.structure.BoundingBox box = zone.box();
        final int dx = exit.getX() - pad.getX();
        final int dz = exit.getZ() - pad.getZ();
        final boolean alongX = Math.abs(dx) >= Math.abs(dz);
        final int y = box.minY() + 1;
        final List<net.minecraft.core.BlockPos> frame = new java.util.ArrayList<>();
        final int plane = alongX ? (dx < 0 ? box.maxX() : box.minX()) : (dz < 0 ? box.maxZ() : box.minZ());
        final int centre = alongX ? pad.getZ() : pad.getX();
        for (int l = centre - 2; l <= centre + 1; l++)
        {
            for (int h = 0; h <= 2; h++)
            {
                final boolean inside = l >= centre - 1 && l <= centre && h < 2;
                if (!inside)
                {
                    frame.add(alongX ? new net.minecraft.core.BlockPos(plane, y + h, l) : new net.minecraft.core.BlockPos(l, y + h, plane));
                }
            }
        }
        final net.minecraft.world.phys.AABB doorway = alongX
          ? new net.minecraft.world.phys.AABB(plane, y, centre - 1, plane + 1, y + 2, centre + 1)
          : new net.minecraft.world.phys.AABB(centre - 1, y, plane, centre + 1, y + 2, plane + 1);
        return new ReturnPortal(new net.minecraft.core.BlockPos(plane, y, centre), alongX, doorway, frame);
    }

    private static void placeReturnPortals(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ArenaLayout.SafeZone zone : ArenaLayouts.get(arena).safeZones())
        {
            final ReturnPortal portal = returnPortal(zone);
            for (final net.minecraft.core.BlockPos pos : portal.frame())
            {
                ArenaRuntime.ensureBlock(level, pos, net.minecraft.world.level.block.Blocks.CRYING_OBSIDIAN.defaultBlockState());
            }
        }
    }

    /** At the closing the frames go: they must not outlive the layout that asked for them (a test's, a re-placed arena's). */
    /** @param load whether to load the chunks to find the frames (the GameTests, which clean up before anyone plays) */
    public static void removeReturnPortals(final ServerLevel level, final ArenaDefinition arena, final boolean load)
    {
        for (final ArenaLayout.SafeZone zone : ArenaLayouts.fromFile(arena.id()).safeZones())
        {
            for (final net.minecraft.core.BlockPos pos : returnPortal(zone).frame())
            {
                if ((load || level.isLoaded(pos)) && level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.CRYING_OBSIDIAN))
                {
                    level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    /** Stepping into the doorway of one's own zone leaves the arena (the same exit as /arene quitter). */
    private static void returnPortalCheck(final ServerPlayer player, final ArenaLayout.SafeZone zone, final int now)
    {
        final ReturnPortal portal = returnPortal(zone);
        if (now % 10 == 0 && player.level() instanceof ServerLevel level)
        {
            final net.minecraft.world.phys.AABB d = portal.doorway();
            level.sendParticles(ParticleTypes.PORTAL, d.getCenter().x, d.getCenter().y, d.getCenter().z, 6, 0.4, 0.6, 0.4, 0.2);
        }
        if (!portal.doorway().intersects(player.getBoundingBox()))
        {
            return;
        }
        final String refusal = ArenaSessions.leave(player);
        if (refusal != null)
        {
            final Integer last = LAST_MESSAGE.get(player.getUUID());
            if (last == null || now - last > 40)
            {
                LAST_MESSAGE.put(player.getUUID(), now);
                player.displayClientMessage(Component.literal(refusal).withStyle(ChatFormatting.RED), true);
            }
        }
    }

    /** Sheltered in their zone: the countdown, its ticking, the throw-out. */
    private static void stayIn(final ServerPlayer player, final ArenaLayout.SafeZone zone, final Stay stay, final int now)
    {
        if (stay.ejectedAt >= 0)
        {
            if (now - stay.ejectedAt >= LEAVING_TICKS)
            {
                eject(player, zone, stay, now);
            }
            return;
        }
        if (now >= stay.deadline)
        {
            if (!stay.extended && counterOpen(player))
            {
                stay.extended = true;
                stay.deadline = now + Config.ARENA_SAFE_ZONE_MENU_EXTRA_SECONDS.get() * 20;
                ArenaEvents.push(player);
                return;
            }
            eject(player, zone, stay, now);
            return;
        }
        final int left = stay.deadline - now;
        if (left <= 60 && left % 20 == 0)
        {
            player.playNotifySound(TICK_SOUND, SoundSource.MASTER, 1, left == 20 ? 1.4F : 1.0F);
        }
    }

    /** Whether the kit menu is open at the counter (its window is running). */
    private static boolean counterOpen(final ServerPlayer player)
    {
        try
        {
            return ArenaLoadout.payload(player, ArenaKitsPayload.Context.VENDOR).windowTicks() > 0;
        }
        catch (final RuntimeException e)
        {
            return false;
        }
    }

    /** Thrown out by the zone's pad, as if they had stepped on it. */
    private static void eject(final ServerPlayer player, final ArenaLayout.SafeZone zone, final Stay stay, final int now)
    {
        stay.ejectedAt = now;
        player.closeContainer();
        player.playNotifySound(EJECT_SOUND, SoundSource.MASTER, 1, 1);
        ArenaLaunch.launchFrom(player, new ArenaLaunch.Pad(zone.pad(), zone.type(), zone.landing(), zone.apex(), zone), -1);
    }

    /** Out of their zone: no longer allowed, protected from now, and no fall damage down to the arena. */
    private static void left(final ServerPlayer player)
    {
        ALLOWED.remove(player.getUUID());
        ArenaDeath.startProtection(player);
        ArenaLaunch.cushion(player);
        ArenaEvents.push(player);
    }

    /** Not allowed in this zone: sent at once to its way out, pushed towards the arena. */
    private static void repel(final ServerLevel level, final ArenaDefinition arena, final ServerPlayer player, final ArenaLayout.SafeZone zone,
      final int now)
    {
        final Vec3 from = player.position();
        final Vec3 out = Vec3.atBottomCenterOf(zone.exit());
        final Vec3 centre = arena.box().getCenter().getCenter();
        final Vec3 towards = new Vec3(centre.x - out.x, 0, centre.z - out.z);
        final Vec3 push = towards.lengthSqr() < 1e-6 ? Vec3.ZERO : towards.normalize().scale(REPEL_PUSH);
        final float yaw = (float) (Mth.atan2(push.z, push.x) * Mth.RAD_TO_DEG) - 90;
        player.teleportTo(level, out.x, out.y, out.z, push == Vec3.ZERO ? player.getYRot() : yaw, player.getXRot());
        player.setDeltaMovement(push.x, 0.25, push.z);
        player.hurtMarked = true;
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, from.x, from.y + 1, from.z, 24, 0.4, 0.8, 0.4, 0.2);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, out.x, out.y + 1, out.z, 12, 0.3, 0.6, 0.3, 0.1);
        level.playSound(null, out.x, out.y, out.z, REPEL_SOUND, SoundSource.PLAYERS, 1, 1);
        say(player, Component.translatable("interregne.arena.zone.repelled"), now);
    }

    /** Projectiles and effect clouds have nothing to do in a zone: whatever came in vanishes. */
    private static void sweep(final ServerLevel level, final ArenaLayout.SafeZone zone)
    {
        for (final Entity entity : level.getEntities((Entity) null, zone.aabb(), e -> e instanceof Projectile || e instanceof AreaEffectCloud))
        {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getY(), entity.getZ(), 4, 0.1, 0.1, 0.1, 0.05);
            entity.discard();
        }
    }

    private static void say(final ServerPlayer player, final Component text, final int now)
    {
        final Integer last = LAST_MESSAGE.get(player.getUUID());
        if (last == null || now - last >= MESSAGE_TICKS)
        {
            LAST_MESSAGE.put(player.getUUID(), now);
            player.displayClientMessage(text.copy().withStyle(ChatFormatting.AQUA), true);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Damage, shots, items, effects

    private static boolean cancels(final ServerPlayer victim, final DamageSource source)
    {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
        {
            return false;
        }
        if (sheltered(victim))
        {
            return true;
        }
        return source.getDirectEntity() instanceof ServerPlayer hitter && zoneOf(hitter) != null;
    }

    /** A projectile or an effect cloud whose thrower stands in a zone never comes into the world. */
    private static void onEntityJoin(final EntityJoinLevelEvent event)
    {
        if (event.loadedFromDisk() || event.getLevel().isClientSide())
        {
            return;
        }
        final Entity owner;
        if (event.getEntity() instanceof Projectile projectile)
        {
            owner = projectile.getOwner();
        }
        else if (event.getEntity() instanceof AreaEffectCloud cloud)
        {
            owner = cloud.getOwner();
        }
        else
        {
            return;
        }
        if (owner instanceof ServerPlayer player && player.level() == event.getLevel() && zoneOf(player) != null)
        {
            event.setCanceled(true);
        }
    }

    private static boolean refused(final ServerPlayer player, final ItemStack stack)
    {
        if (stack.isEmpty() || stack.has(DataComponents.FOOD) || zoneOf(player) == null)
        {
            return false;
        }
        say(player, Component.translatable("interregne.arena.zone.no_weapon"), player.server.getTickCount());
        return true;
    }

    private static void onRightClickItem(final PlayerInteractEvent.RightClickItem event)
    {
        if (event.getEntity() instanceof ServerPlayer player && refused(player, event.getItemStack()))
        {
            event.setCanceled(true);
        }
    }

    private static void onUseItem(final LivingEntityUseItemEvent.Start event)
    {
        if (event.getEntity() instanceof ServerPlayer player && refused(player, event.getItem()))
        {
            event.setCanceled(true);
        }
    }

    private static void onAttack(final AttackEntityEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && zoneOf(player) != null)
        {
            event.setCanceled(true);
            say(player, Component.translatable("interregne.arena.zone.no_weapon"), player.server.getTickCount());
        }
    }

    /** No harmful effect on a sheltered player, save those a gimmick casts on the whole arena. */
    private static void onEffect(final MobEffectEvent.Applicable event)
    {
        if (event.getEntity() instanceof ServerPlayer player && event.getEffectInstance().getEffect().value().getCategory() == MobEffectCategory.HARMFUL
          && !WHOLE_ARENA_EFFECTS.contains(event.getEffectInstance().getEffect()) && sheltered(player))
        {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }
}
