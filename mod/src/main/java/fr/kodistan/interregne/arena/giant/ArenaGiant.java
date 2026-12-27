package fr.kodistan.interregne.arena.giant;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBat;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.arena.gimmick.TenebresGimmick;
import fr.kodistan.interregne.arena.gimmick.TenebresParts;
import fr.kodistan.interregne.network.ArenaGiantPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Rage turned into a playable giant, server side (docs/oneshot/arenes-geant-conception.md, 2.3): its hands emptied
 * and given back, the sweep (left click), the hammer (right click held then released) and the breath after it. The
 * client only sends intentions ({@code ArenaGiantInputPayload}); everything is decided here, in server ticks. The
 * GameTests call the same methods as the payloads.
 */
public final class ArenaGiant
{
    /** The slow walk while catching breath. Starts with {@code arene_}: the arena sweeps it at the exit too. */
    public static final ResourceLocation BREATH_SPEED = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_geant_souffle");
    /** The crawl while charging the hammer ("très très ralenti", Duncan 2026-12-14). Swept at the arena's exit too. */
    public static final ResourceLocation CHARGE_SPEED = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_geant_charge");

    /** An item taken out of the giant's hands, given back at the end of the Rage. */
    private record SetAside(int slot, ItemStack stack)
    {
    }

    private static final class Giant
    {
        int lastSide = -1;
        int lastSweep = Integer.MIN_VALUE / 2;
        /** Server tick the hammer charge started, -1 when not charging. */
        int chargeStart = -1;
        /** Server tick the breath ends, -1 when not catching it. */
        int breathUntil = -1;
        final List<SetAside> setAside = new ArrayList<>();
        List<UUID> lastSweepHits = List.of();
    }

    /**
     * A hammer's wave on its way: it hurts each target when it reaches it, {@link GiantNumbers#WAVE_SPEED} blocks a tick
     * from the giant's feet, as its blocks rise on the clients. Kept apart from the giant: a wave already launched goes on
     * if the Rage ends meanwhile.
     */
    private static final class Wave
    {
        final UUID giant;
        final ServerLevel level;
        final Vec3 feet;
        final float yaw;
        final int start;
        final double range;
        final GiantNumbers.Tier tier;
        final float damage;
        final int stunTicks;
        final AABB zone;
        final java.util.Set<UUID> reached = new java.util.HashSet<>();
        final List<UUID> hits = new ArrayList<>();

        Wave(final ServerPlayer player, final int start, final double range, final double charge)
        {
            this.giant = player.getUUID();
            this.level = player.serverLevel();
            this.feet = player.position();
            this.yaw = player.getYRot();
            this.start = start;
            this.range = range;
            this.tier = GiantNumbers.tier(charge);
            this.damage = GiantNumbers.slamDamage(charge);
            this.stunTicks = GiantNumbers.stunTicks(charge);
            // The wedge's box, with room for the widest point and a target's half width
            final double reach = range + 1;
            this.zone = new AABB(feet.x - reach, feet.y - GiantNumbers.SLAM_BELOW - 1, feet.z - reach, feet.x + reach,
              feet.y + GiantNumbers.SLAM_HEIGHT + 2, feet.z + reach);
        }

        /** How far the wave has gone {@code now}; half a block ahead so the column under a target's feet counts. */
        double front(final int now)
        {
            return (now - start) * GiantNumbers.WAVE_SPEED + 0.5;
        }

        boolean over(final int now)
        {
            return front(now) > range + 1;
        }
    }

    private static final Map<UUID, Giant> GIANTS = new ConcurrentHashMap<>();
    private static final List<Wave> WAVES = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Who each giant's last hammer hurt, kept after its wave is over: for the GameTests. */
    private static final Map<UUID, List<UUID>> LAST_SLAM_HITS = new ConcurrentHashMap<>();
    /** The victim being hurt by a hammer right now: its knockback is cancelled ({@link #slamming(LivingEntity)}). */
    @Nullable
    private static LivingEntity slamming;

    private ArenaGiant()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Reading

    /** An arena player under the Rage. */
    public static boolean isGiant(final ServerPlayer player)
    {
        return ArenaBonuses.active(player, ArenaBonuses.RAGE);
    }

    public static boolean charging(final ServerPlayer player)
    {
        final Giant giant = GIANTS.get(player.getUUID());
        return giant != null && giant.chargeStart >= 0;
    }

    /** Ticks of breath left, 0 when not catching it. */
    public static int breathLeft(final ServerPlayer player)
    {
        final Giant giant = GIANTS.get(player.getUUID());
        return giant == null || giant.breathUntil < 0 ? 0 : Math.max(0, giant.breathUntil - player.server.getTickCount());
    }

    /** Who the last sweep hurt: for the GameTests. */
    public static List<UUID> lastSweepHits(final ServerPlayer player)
    {
        final Giant giant = GIANTS.get(player.getUUID());
        return giant == null ? List.of() : giant.lastSweepHits;
    }

    /** Who the last hammer hurt so far (its wave may still be on its way): for the GameTests. */
    public static List<UUID> lastSlamHits(final ServerPlayer player)
    {
        return List.copyOf(LAST_SLAM_HITS.getOrDefault(player.getUUID(), List.of()));
    }

    /** For the GameTests: this giant's waves run to their end now, as if their time had gone by. */
    public static void finishWavesForTest(final ServerPlayer player)
    {
        for (final Wave wave : WAVES)
        {
            if (wave.giant.equals(player.getUUID()))
            {
                advance(wave, Double.MAX_VALUE);
                WAVES.remove(wave);
            }
        }
    }

    /** Whether a hammer of this giant is still on its way: for the GameTests. */
    public static boolean waveRunning(final ServerPlayer player)
    {
        return WAVES.stream().anyMatch(wave -> wave.giant.equals(player.getUUID()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Settings (server config, read on the client too: GiantWaveFx, GiantClientParts)

    /** The giant's size under the Rage (config {@code rageScale}). */
    public static double rageScale()
    {
        return setting(Config.ARENA_RAGE_SCALE, 2.2);
    }

    public static double sweepReach()
    {
        return setting(Config.ARENA_GIANT_SWEEP_REACH, GiantNumbers.SWEEP_REACH);
    }

    public static double slamRange()
    {
        return setting(Config.ARENA_GIANT_SLAM_RANGE, GiantNumbers.SLAM_RANGE);
    }

    /** Ticks of charge for a full hammer. */
    public static int chargeTicks()
    {
        return (int) Math.round(setting(Config.ARENA_GIANT_SLAM_CHARGE_SECONDS, GiantNumbers.CHARGE_SECONDS) * 20);
    }

    public static double chargeSpeed()
    {
        return setting(Config.ARENA_GIANT_CHARGE_SPEED, GiantNumbers.CHARGE_SPEED_FACTOR);
    }

    /** A server setting, or its default where none is loaded (a client before it joins a world). */
    private static double setting(final net.neoforged.neoforge.common.ModConfigSpec.DoubleValue value, final double fallback)
    {
        try
        {
            return value.get();
        }
        catch (final IllegalStateException e)
        {
            return fallback;
        }
    }

    /** The items set aside (copies): for the GameTests. */
    public static List<ItemStack> setAside(final ServerPlayer player)
    {
        final Giant giant = GIANTS.get(player.getUUID());
        return giant == null ? List.of() : giant.setAside.stream().map(entry -> entry.stack().copy()).toList();
    }

    /**
     * For the GameTests: the hammer as if held {@code ticks} already, through the same guards as a CHARGE.
     *
     * @return false when the charge is refused
     */
    public static boolean chargeForTest(final ServerPlayer player, final int ticks)
    {
        if (!charging(player) && !chargeStart(player))
        {
            return false;
        }
        GIANTS.get(player.getUUID()).chargeStart = player.server.getTickCount() - ticks;
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Rage start and end

    /**
     * From {@code ArenaBonuses.apply(RAGE)}, also when a Rage already running is picked up again: the state goes on, so
     * the items already set aside are kept.
     */
    public static void onRageStart(final ServerPlayer player)
    {
        final Giant giant = GIANTS.computeIfAbsent(player.getUUID(), id -> new Giant());
        player.stopUsingItem();
        emptyHands(player, giant);
    }

    /**
     * From {@code ArenaBonuses.end(RAGE)}: a charge stops, the breath goes, every item set aside comes back, in its slot
     * when it is free, anywhere in the inventory otherwise, at the player's feet as a last resort: never lost.
     */
    public static void onRageEnd(final ServerPlayer player, final boolean quietly)
    {
        final Giant giant = GIANTS.remove(player.getUUID());
        if (giant == null)
        {
            return;
        }
        if (giant.chargeStart >= 0)
        {
            send(player, ArenaGiantPayload.of(player.getId(), ArenaGiantPayload.CANCEL));
        }
        removeBreath(player);
        removeChargeSlow(player);
        giveBack(player, giant);
    }

    /**
     * At an arena death, the exit, a logout: the state goes, and with it the items set aside, which belong to the arena
     * inventory cleared there (as the bat does). Harmless when run twice.
     */
    public static void clear(final ServerPlayer player)
    {
        final Giant giant = GIANTS.remove(player.getUUID());
        removeBreath(player);
        removeChargeSlow(player);
        if (giant != null && giant.chargeStart >= 0)
        {
            send(player, ArenaGiantPayload.of(player.getId(), ArenaGiantPayload.CANCEL));
        }
    }

    /** Server stopped. */
    public static void reset()
    {
        GIANTS.clear();
        WAVES.clear();
        LAST_SLAM_HITS.clear();
        slamming = null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Empty hands

    /**
     * Main hand: an empty slot of the hotbar is selected; without one, the item is set aside. The off hand (spell book,
     * shield, torch) is always set aside. The bat is never set aside (it would fight {@code ArenaBat}'s own slot keeping):
     * it stays in its slot, and another slot is selected when there is a free one.
     */
    private static void emptyHands(final ServerPlayer player, final Giant giant)
    {
        final Inventory inventory = player.getInventory();
        boolean changed = false;
        final ItemStack offhand = inventory.offhand.get(0);
        if (!offhand.isEmpty() && !ArenaBat.isBat(offhand))
        {
            giant.setAside.add(new SetAside(Inventory.SLOT_OFFHAND, offhand.copy()));
            inventory.offhand.set(0, ItemStack.EMPTY);
            changed = true;
        }
        final int selected = inventory.selected;
        final ItemStack held = inventory.getItem(selected);
        if (!held.isEmpty())
        {
            final int free = freeHotbarSlot(inventory);
            if (free >= 0)
            {
                inventory.selected = free;
                player.connection.send(new ClientboundSetCarriedItemPacket(free));
            }
            else if (!ArenaBat.isBat(held))
            {
                giant.setAside.add(new SetAside(selected, held.copy()));
                inventory.setItem(selected, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed)
        {
            player.inventoryMenu.broadcastChanges();
            player.containerMenu.broadcastChanges();
        }
    }

    private static int freeHotbarSlot(final Inventory inventory)
    {
        for (int i = 0; i < Inventory.getSelectionSize(); i++)
        {
            if (inventory.getItem(i).isEmpty())
            {
                return i;
            }
        }
        return -1;
    }

    private static void giveBack(final ServerPlayer player, final Giant giant)
    {
        if (giant.setAside.isEmpty())
        {
            return;
        }
        final Inventory inventory = player.getInventory();
        for (final SetAside entry : giant.setAside)
        {
            final ItemStack stack = entry.stack().copy();
            if (entry.slot() == Inventory.SLOT_OFFHAND ? inventory.offhand.get(0).isEmpty() : inventory.getItem(entry.slot()).isEmpty())
            {
                inventory.setItem(entry.slot(), stack);
            }
            else if (!inventory.add(stack))
            {
                // Its slot was taken meanwhile and the inventory is full: at the feet rather than lost
                player.drop(stack, false);
            }
        }
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
    }

    /** A giant trying to use or hit with an item: said in the action bar. */
    public static void tellHands(final ServerPlayer player)
    {
        player.displayClientMessage(Component.translatableWithFallback("interregne.arena.giant.hands", "Tes mains de géant ne tiennent rien")
          .withStyle(ChatFormatting.GRAY), true);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Guards

    /** Whether the giant may start an attack now: alive, in play, not lying, not out of breath. */
    private static boolean canAct(final ServerPlayer player, final Giant giant)
    {
        return isGiant(player) && ArenaSessions.inGame(player) && player.isAlive() && !player.isRemoved() && !ArenaDeath.isDead(player)
          && !ArenaStun.lying(player) && !breathing(player, giant);
    }

    private static boolean breathing(final ServerPlayer player, final Giant giant)
    {
        return giant.breathUntil >= 0 && player.server.getTickCount() < giant.breathUntil;
    }

    /** The same rule as the bat's target, copied so the bat stays untouched: a living enemy arena player, or a dummy. */
    private static boolean isTarget(final ServerPlayer giant, final LivingEntity e)
    {
        return e instanceof ServerPlayer p ? p != giant && p.isAlive() && !p.isSpectator() && ArenaCamps.hasSession(p) && !ArenaDeath.isDead(p)
          && !ArenaIncognito.is(giant) && !ArenaCamps.sameColony(p, giant) : e instanceof ArenaMannequin dummy && dummy.isAlive() && dummy.arena() != null;
    }

    /** Still standing after the blow: a mortal blow ran the arena death inside {@code hurt}. */
    private static boolean stillAlive(final LivingEntity victim)
    {
        return victim.isAlive() && !victim.isRemoved() && !(victim instanceof ServerPlayer player && ArenaDeath.isDead(player));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The sweep

    /**
     * Left click: an arc in front of the giant, right arm then left arm, down to the ground. Each target is hurt with
     * the Rage's damage and pushed, the speed set like the bat's tap (only when it is still alive: a pushed corpse would
     * drift out of its death view).
     *
     * @return whether the sweep was made (refused while charging, out of breath, lying, too soon after the last)
     */
    public static boolean sweep(final ServerPlayer player)
    {
        final Giant giant = GIANTS.get(player.getUUID());
        final int now = player.server.getTickCount();
        if (giant == null || !canAct(player, giant) || giant.chargeStart >= 0 || now - giant.lastSweep < GiantNumbers.SWEEP_COOLDOWN_TICKS)
        {
            return false;
        }
        final int side = GiantNumbers.nextSide(giant.lastSide);
        final int variant = player.getRandom().nextInt(2);
        giant.lastSide = side;
        giant.lastSweep = now;

        final ServerLevel level = player.serverLevel();
        final float yaw = player.getYRot();
        final AABB own = player.getBoundingBox();
        final float damage = (float) (GiantNumbers.SWEEP_BASE_DAMAGE * (1 + Config.ARENA_RAGE_DAMAGE_BONUS.get()));
        final double[] push = GiantNumbers.sweepPush(yaw);
        final List<UUID> hits = new ArrayList<>();
        final double reach = sweepReach();
        final AABB around = own.inflate(reach + 1, 2, reach + 1);
        for (final LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, around, e -> isTarget(player, e)))
        {
            final AABB box = target.getBoundingBox();
            final double dx = Math.max(box.minX, Math.min(player.getX(), box.maxX)) - player.getX();
            final double dz = Math.max(box.minZ, Math.min(player.getZ(), box.maxZ)) - player.getZ();
            if (!GiantNumbers.inSweep(dx, box.minY - player.getY(), dz, yaw, box.minY, box.maxY, player.getY(), own.maxY, reach))
            {
                continue;
            }
            target.invulnerableTime = 0;
            if (target.hurt(player.damageSources().playerAttack(player), damage))
            {
                hits.add(target.getUUID());
                if (stillAlive(target))
                {
                    target.setDeltaMovement(push[0], push[1], push[2]);
                    // A player's own client moves them: without it the push never reaches it
                    target.hurtMarked = true;
                    target.hasImpulse = true;
                }
            }
        }
        giant.lastSweepHits = List.copyOf(hits);
        TenebresParts.heard(player, TenebresGimmick.Noise.BLOW);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2F, 0.6F);
        send(player, new ArenaGiantPayload(player.getId(), ArenaGiantPayload.SWEEP, side, variant, 0, 0, 0, 0, 0, yaw));
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The hammer

    /**
     * Right click down: the charge starts, counted in server ticks. Refused in the same cases as the sweep.
     *
     * @return whether the charge started
     */
    public static boolean chargeStart(final ServerPlayer player)
    {
        final Giant giant = GIANTS.get(player.getUUID());
        if (giant == null || !canAct(player, giant) || giant.chargeStart >= 0)
        {
            return false;
        }
        giant.chargeStart = player.server.getTickCount();
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null)
        {
            speed.addOrUpdateTransientModifier(new AttributeModifier(CHARGE_SPEED, chargeSpeed() - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        send(player, ArenaGiantPayload.of(player.getId(), ArenaGiantPayload.CHARGE));
        return true;
    }

    /** A charge stops without a blow: the giant was knocked down, the Rage ended. */
    public static void cancelCharge(final ServerPlayer player)
    {
        final Giant giant = GIANTS.get(player.getUUID());
        if (giant != null && giant.chargeStart >= 0)
        {
            giant.chargeStart = -1;
            removeChargeSlow(player);
            send(player, ArenaGiantPayload.of(player.getId(), ArenaGiantPayload.CANCEL));
        }
    }

    /**
     * Right click up. The charge start is read then reset in every case, and nothing happens without a charge accepted
     * before: otherwise a click held through the breath, or a forged RELEASE, would give a free red hammer. Below
     * {@link GiantNumbers#MIN_CHARGE}, nothing either. Otherwise the wave leaves the giant's feet: each target in the
     * wedge in front of it is hurt with no knockback at all, and stunned when still alive, when the wave reaches it
     * ({@link #advance}); then the breath.
     *
     * @return whether the hammer struck
     */
    public static boolean release(final ServerPlayer player)
    {
        final Giant giant = GIANTS.get(player.getUUID());
        if (giant == null)
        {
            return false;
        }
        final int start = giant.chargeStart;
        giant.chargeStart = -1;
        removeChargeSlow(player);
        if (start < 0)
        {
            return false;
        }
        final int now = player.server.getTickCount();
        final double charge = GiantNumbers.charge(now - start, chargeTicks());
        if (!canAct(player, giant) || charge < GiantNumbers.MIN_CHARGE)
        {
            send(player, ArenaGiantPayload.of(player.getId(), ArenaGiantPayload.CANCEL));
            return false;
        }
        final Wave wave = new Wave(player, now, slamRange(), charge);
        LAST_SLAM_HITS.put(player.getUUID(), wave.hits);
        WAVES.add(wave);
        // What the wave reaches on this very tick (the giant's own feet): a target there is hurt at once
        advance(wave, wave.front(now));

        TenebresParts.heard(player, TenebresGimmick.Noise.BLOW);
        final Vec3 feet = wave.feet;
        player.serverLevel().playSound(null, feet.x, feet.y, feet.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.5F, 0.7F);
        send(player, new ArenaGiantPayload(player.getId(), ArenaGiantPayload.SLAM, 0, 0, wave.tier.ordinal(), (float) charge, feet.x, feet.y, feet.z,
          wave.yaw));

        giant.breathUntil = now + GiantNumbers.BREATH_TICKS;
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null)
        {
            speed.addOrUpdateTransientModifier(new AttributeModifier(BREATH_SPEED, GiantNumbers.BREATH_SPEED_FACTOR - 1,
              AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        send(player, ArenaGiantPayload.of(player.getId(), ArenaGiantPayload.BREATH));
        return true;
    }

    /**
     * The wave goes as far as {@code front}: every target of the wedge it has now reached, and not yet hurt, is hurt and
     * stunned. One entity search a tick over the wedge's box, for about a second per hammer: nothing for the server.
     */
    private static void advance(final Wave wave, final double front)
    {
        final ServerPlayer player = wave.level.getServer().getPlayerList().getPlayer(wave.giant);
        if (player == null || player.level() != wave.level)
        {
            return;
        }
        final Vec3 feet = wave.feet;
        final Vec3 from = feet.add(0, 0.5, 0);
        for (final LivingEntity target : wave.level.getEntitiesOfClass(LivingEntity.class, wave.zone, e -> isTarget(player, e)))
        {
            if (wave.reached.contains(target.getUUID()))
            {
                continue;
            }
            final AABB box = target.getBoundingBox();
            final double dx = Math.max(box.minX, Math.min(feet.x, box.maxX)) - feet.x;
            final double dz = Math.max(box.minZ, Math.min(feet.z, box.maxZ)) - feet.z;
            final double dy = target.getY() - feet.y;
            // Feet higher than the wave: the target jumped over it; much lower, it is not on this ground
            if (dy > GiantNumbers.SLAM_HEIGHT || dy < -GiantNumbers.SLAM_BELOW || !GiantNumbers.inSlamZone(dx, dz, wave.yaw, wave.range))
            {
                continue;
            }
            if (GiantNumbers.forward(dx, dz, wave.yaw) > front)
            {
                // Not reached yet
                continue;
            }
            wave.reached.add(target.getUUID());
            // The wave does not go through walls
            if (wave.level.clip(new ClipContext(from, box.getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType()
              != HitResult.Type.MISS)
            {
                continue;
            }
            target.invulnerableTime = 0;
            final boolean hurt;
            slamming = target;
            try
            {
                hurt = target.hurt(player.damageSources().playerAttack(player), wave.damage);
            }
            finally
            {
                slamming = null;
            }
            if (hurt)
            {
                wave.hits.add(target.getUUID());
                if (stillAlive(target))
                {
                    ArenaStun.apply(target, wave.tier, wave.stunTicks);
                }
            }
        }
    }

    /** No knockback at all from a hammer, not even the one {@code hurt} gives. */
    public static boolean slamming(final LivingEntity victim)
    {
        return slamming == victim;
    }

    private static void removeBreath(final ServerPlayer player)
    {
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null)
        {
            speed.removeModifier(BREATH_SPEED);
        }
    }

    private static void removeChargeSlow(final ServerPlayer player)
    {
        final AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null)
        {
            speed.removeModifier(CHARGE_SPEED);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick

    /** Ends the breath (its puffs are drawn by each client, GiantRenderer), keeps the hands empty; a giant gone or no longer one is let go. */
    public static void tick(final MinecraftServer server)
    {
        GiantClearance.tick(server);
        final int now = server.getTickCount();
        for (final Wave wave : WAVES)
        {
            try
            {
                advance(wave, wave.front(now));
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : onde du marteau impossible", e);
                WAVES.remove(wave);
                continue;
            }
            if (wave.over(now) || server.getPlayerList().getPlayer(wave.giant) == null)
            {
                WAVES.remove(wave);
            }
        }
        for (final Map.Entry<UUID, Giant> entry : GIANTS.entrySet())
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !ArenaSessions.inGame(player))
            {
                GIANTS.remove(entry.getKey());
                continue;
            }
            try
            {
                tick(player, entry.getValue(), now);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : tick du géant {} impossible", player.getGameProfile().getName(), e);
            }
        }
    }

    private static void tick(final ServerPlayer player, final Giant giant, final int now)
    {
        if (!isGiant(player))
        {
            // The Rage went by another way than its end: given back all the same
            onRageEnd(player, true);
            return;
        }
        if (giant.breathUntil >= 0 && now >= giant.breathUntil)
        {
            giant.breathUntil = -1;
            removeBreath(player);
        }
        if (giant.chargeStart < 0)
        {
            removeChargeSlow(player);
        }
        if (!ArenaDeath.isDead(player))
        {
            emptyHands(player, giant);
        }
    }

    private static void send(final ServerPlayer player, final ArenaGiantPayload payload)
    {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, payload);
    }
}
