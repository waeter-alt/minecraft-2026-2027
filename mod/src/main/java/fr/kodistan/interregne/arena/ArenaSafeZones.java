package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.cite.eglise.EgliseBlocks;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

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
        ArenaRuntime.addCloseHook((level, arena) -> removeReturnPortals(level, arena, PORTALS_UP.contains(arena.id())));
        // Before the levels close: at the stopped server's closing hook they can no longer be read
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> takeDown(event.getServer()));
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
        journal("allow", player, zone);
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
        // Nobody throws a hidden admin out: no countdown for him
        if (zone != null && !ArenaIncognito.is(player))
        {
            allow(player, zone);
        }
    }

    /** One line per event of a room (a few per life): without it, a player thrown out of their room left no trace (A1). */
    private static void journal(final String what, final ServerPlayer player, @Nullable final ArenaLayout.SafeZone zone)
    {
        InterregneMod.LOGGER.info("Arène, salle de départ : {} {} salle={} position={} changeDeDimension={} tick={}", what, player.getGameProfile().getName(),
          zone == null ? "aucune" : zone.side(), player.position(), player.isChangingDimension(), player.server.getTickCount());
    }

    private static void forget(final ServerPlayer player)
    {
        ALLOWED.remove(player.getUUID());
        LAST_MESSAGE.remove(player.getUUID());
    }

    /** In an arena with safe zones, the counter is for the sheltered; otherwise the lots 1 to 4 rule (just appeared). */
    private static boolean mayUseCounter(final ServerPlayer player)
    {
        if (ArenaIncognito.is(player))
        {
            return true;
        }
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
            if (ArenaIncognito.is(player))
            {
                if (zone != null)
                {
                    returnPortalCheck(player, zone, now);
                }
                continue;
            }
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
    // Return portal: a stone gate standing in the room, a way back to the hall of portals

    /** Frame columns along the side wall, from the wall behind the spawn; the opening is what is between them. */
    private static final int PORTAL_NEAR = 2;
    private static final int PORTAL_FAR = 5;
    /** The lintel's height: the opening under it is 2 wide and 3 high. */
    private static final int PORTAL_LINTEL = 3;

    /** Arenas whose return portals were put up since the start of the server: what a closing has to look for. */
    /** The words written over the gates: looked for in the world, those of a chunk whose entities still load would be missed. */
    private static final List<Display.TextDisplay> LABELS = new CopyOnWriteArrayList<>();
    private static final Set<String> PORTALS_UP = ConcurrentHashMap.newKeySet();

    /**
     * The gate of a zone: a frame around an opening 2 wide and 3 high from the floor, its surface, and the thin slab in
     * the middle of the opening that sends home whoever touches it. The room's own « SORTIE » board points at the arena:
     * the word written on the lintel, its bottom centre at {@code label}, says which way is home.
     */
    public record ReturnPortal(Direction.Axis axis, AABB threshold, List<BlockPos> frame, List<BlockPos> surface, Direction front, Vec3 label)
    {
    }

    /**
     * Derived from the layout, no new data. The 28 rooms are built alike: the players appear at the far wall under two
     * banners, look at the pad, and have the counter against the side wall 3 blocks from the pad's line. The gate stands
     * in the free column along the opposite side wall: in front of the wall, clear of the banners, and out of reach of a
     * player who appears and steps back.
     */
    public static ReturnPortal returnPortal(final ArenaLayout.SafeZone zone)
    {
        final BlockPos pad = zone.pad();
        final BlockPos exit = zone.exit();
        final BoundingBox box = zone.box();
        final int dx = exit.getX() - pad.getX();
        final int dz = exit.getZ() - pad.getZ();
        final boolean depthOnX = Math.abs(dx) >= Math.abs(dz);
        final int inwards = (depthOnX ? dx : dz) < 0 ? -1 : 1;
        final int wall = depthOnX ? (dx < 0 ? box.maxX() : box.minX()) : (dz < 0 ? box.maxZ() : box.minZ());
        final int plane = (depthOnX ? box.minZ() : box.minX()) + 1;
        final int y = box.minY();
        final List<BlockPos> frame = new ArrayList<>();
        final List<BlockPos> surface = new ArrayList<>();
        for (int d = PORTAL_NEAR; d <= PORTAL_FAR; d++)
        {
            for (int h = 0; h <= PORTAL_LINTEL; h++)
            {
                final int depth = wall + inwards * d;
                final BlockPos pos = depthOnX ? new BlockPos(depth, y + h, plane) : new BlockPos(plane, y + h, depth);
                (d > PORTAL_NEAR && d < PORTAL_FAR && h < PORTAL_LINTEL ? surface : frame).add(pos);
            }
        }
        final AABB opening = AABB.encapsulatingFullBlocks(surface.getFirst(), surface.getLast());
        final Direction front = depthOnX ? Direction.SOUTH : Direction.EAST;
        final Vec3 label = new Vec3(depthOnX ? opening.getCenter().x : plane + 1.03, y + PORTAL_LINTEL + 0.25, depthOnX ? plane + 1.03 : opening.getCenter().z);
        return new ReturnPortal(depthOnX ? Direction.Axis.X : Direction.Axis.Z,
          depthOnX ? opening.deflate(0, 0, 7 / 16.0) : opening.deflate(7 / 16.0, 0, 0), List.copyOf(frame), List.copyOf(surface),
          front, label);
    }

    /** The word over a gate, none when it is missing. */
    public static List<Display.TextDisplay> labels(final ServerLevel level, final ReturnPortal portal)
    {
        LABELS.removeIf(Entity::isRemoved);
        return LABELS.stream().filter(e -> e.level() == level && e.position().distanceToSqr(portal.label()) < 1).toList();
    }

    private static Display.TextDisplay label(final ServerLevel level, final ReturnPortal portal)
    {
        // Never saved: put back with the gate, none can outlive it in a chunk out of reach
        final Display.TextDisplay display = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level)
        {
            @Override
            public boolean shouldBeSaved()
            {
                return false;
            }
        };
        final CompoundTag tag = new CompoundTag();
        display.saveWithoutId(tag);
        tag.putString("text", Component.Serializer.toJson(Component.literal("Retour"), level.registryAccess()));
        tag.putInt("background", 0xB0000000);
        final CompoundTag light = new CompoundTag();
        light.putInt("sky", 15);
        light.putInt("block", 15);
        tag.put("brightness", light);
        final CompoundTag transformation = tag.getCompound("transformation");
        final ListTag scale = new ListTag();
        for (int i = 0; i < 3; i++)
        {
            scale.add(FloatTag.valueOf(2));
        }
        transformation.put("scale", scale);
        tag.put("transformation", transformation);
        display.load(tag);
        display.moveTo(portal.label().x, portal.label().y, portal.label().z, portal.front().toYRot(), 0);
        return display;
    }

    private static BlockState frameState()
    {
        return EgliseBlocks.PIERRE_RUNIQUE.get().defaultBlockState();
    }

    private static void placeReturnPortals(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ArenaLayout.SafeZone zone : ArenaLayouts.get(arena).safeZones())
        {
            mendWall(level, zone, false);
            final ReturnPortal portal = returnPortal(zone);
            for (final BlockPos pos : portal.frame())
            {
                ArenaRuntime.ensureBlock(level, pos, frameState());
            }
            for (final BlockPos pos : portal.surface())
            {
                ArenaRuntime.ensureBlock(level, pos, ArenaSafeZoneParts.RETURN_PORTAL.get().defaultBlockState().setValue(ArenaReturnPortalBlock.AXIS, portal.axis()));
            }
            if (level.isLoaded(BlockPos.containing(portal.label())) && labels(level, portal).isEmpty())
            {
                final Display.TextDisplay label = label(level, portal);
                if (level.addFreshEntity(label))
                {
                    LABELS.add(label);
                }
            }
            PORTALS_UP.add(arena.id());
        }
    }

    /**
     * Up to 1.0.1 the frame was sunk into the wall behind the spawn, and closing the arena dug it out: the worlds already
     * opened keep crying obsidian or holes there. The wall is the same block all over, so each column gets back the one
     * at its foot, which the old frame never touched.
     */
    private static void mendWall(final ServerLevel level, final ArenaLayout.SafeZone zone, final boolean load)
    {
        final BlockPos pad = zone.pad();
        final BlockPos exit = zone.exit();
        final BoundingBox box = zone.box();
        final int dx = exit.getX() - pad.getX();
        final int dz = exit.getZ() - pad.getZ();
        final boolean depthOnX = Math.abs(dx) >= Math.abs(dz);
        final int wall = depthOnX ? (dx < 0 ? box.maxX() : box.minX()) : (dz < 0 ? box.maxZ() : box.minZ());
        final int centre = depthOnX ? pad.getZ() : pad.getX();
        for (int l = centre - 2; l <= centre + 1; l++)
        {
            final BlockPos foot = depthOnX ? new BlockPos(wall, box.minY(), l) : new BlockPos(l, box.minY(), wall);
            if (!load && !level.isLoaded(foot))
            {
                continue;
            }
            final BlockState stone = level.getBlockState(foot);
            for (int h = 1; h <= 3; h++)
            {
                final BlockState there = level.getBlockState(foot.above(h));
                if (!there.equals(stone) && (there.is(Blocks.CRYING_OBSIDIAN) || there.isAir()))
                {
                    level.setBlock(foot.above(h), stone, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /**
     * The gates go: they must not outlive the layout that asked for them (a test's, a re-placed arena's). Nothing of the
     * room is lost, they stand where it is empty.
     *
     * @param load whether to load the chunks to find them
     */
    public static void removeReturnPortals(final ServerLevel level, final ArenaDefinition arena, final boolean load)
    {
        PORTALS_UP.remove(arena.id());
        // The layout in use too, which a test may have replaced
        final Set<ArenaLayout.SafeZone> zones = new LinkedHashSet<>(ArenaLayouts.fromFile(arena.id()).safeZones());
        zones.addAll(ArenaLayouts.get(arena).safeZones());
        for (final ArenaLayout.SafeZone zone : zones)
        {
            mendWall(level, zone, load);
            final ReturnPortal portal = returnPortal(zone);
            labels(level, portal).forEach(Entity::discard);
            for (final BlockPos pos : portal.surface())
            {
                clear(level, pos, ArenaSafeZoneParts.RETURN_PORTAL.get(), load);
            }
            for (final BlockPos pos : portal.frame())
            {
                clear(level, pos, frameState().getBlock(), load);
            }
        }
    }

    private static void takeDown(final MinecraftServer server)
    {
        for (final String id : List.copyOf(PORTALS_UP))
        {
            final ArenaDefinition arena = Arenas.get(id);
            final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
            if (level != null)
            {
                removeReturnPortals(level, arena, true);
            }
        }
        PORTALS_UP.clear();
    }

    private static void clear(final ServerLevel level, final BlockPos pos, final Block block, final boolean load)
    {
        if ((load || level.isLoaded(pos)) && level.getBlockState(pos).is(block))
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Stepping into the doorway of one's own zone leaves the arena (the same exit as /arene quitter). */
    private static void returnPortalCheck(final ServerPlayer player, final ArenaLayout.SafeZone zone, final int now)
    {
        if (!returnPortal(zone).threshold().intersects(player.getBoundingBox()))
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
        journal("eject", player, zone);
        stay.ejectedAt = now;
        player.closeContainer();
        player.playNotifySound(EJECT_SOUND, SoundSource.MASTER, 1, 1);
        ArenaLaunch.launchFrom(player, new ArenaLaunch.Pad(zone.pad(), zone.type(), zone.landing(), zone.apex(), zone), -1);
    }

    /** Out of their zone: no longer allowed, protected from now, and no fall damage down to the arena. */
    private static void left(final ServerPlayer player)
    {
        journal("left", player, zoneOf(player));
        ALLOWED.remove(player.getUUID());
        ArenaDeath.startProtection(player);
        ArenaLaunch.cushion(player);
        ArenaEvents.push(player);
    }

    /** Not allowed in this zone: sent at once to its way out, pushed towards the arena. */
    private static void repel(final ServerLevel level, final ArenaDefinition arena, final ServerPlayer player, final ArenaLayout.SafeZone zone,
      final int now)
    {
        journal("repel", player, zone);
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
        // An admin's tablet is no weapon: refused there, he could not run the arena from its balconies (retour S29)
        if (stack.isEmpty() || stack.has(DataComponents.FOOD) || fr.kodistan.interregne.admin.tablette.Tablette.mayHold(player, stack) || zoneOf(player) == null)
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
