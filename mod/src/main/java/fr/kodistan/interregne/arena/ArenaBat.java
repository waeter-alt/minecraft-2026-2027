package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.arena.item.ArenaBatItem;
import fr.kodistan.interregne.network.ArenaBatHitPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The baseball bat in play (mod/docs/mode-pvp.md, 5.5; docs/oneshot/mode-pvp-conception.md, 8).
 * <ul>
 *   <li>Picked up, it takes the slot of the item in hand, which is set aside here, in the session, and given back when
 *   the bat breaks: after one hit that lands, or after batSeconds. Never in the survival inventory: at a death or an
 *   exit, the item set aside (a kit item) is forgotten with the rest of the arena inventory.</li>
 *   <li>It stays in its slot: thrown, the toss is cancelled (which destroys the thrown stack) and a new bat is made in
 *   the slot; moved anywhere else, it is taken back each tick. Its timer lives here, so a new stack loses nothing.</li>
 *   <li>The hit is a real blow ({@code hurt} with a player attack): the arena's guards (same colony, spawn protection,
 *   the dead) cancel it, and then nothing happens, the bat stays. A blow that lands credits the batter as the last
 *   hitter, so a fall under the arena after the throw is their kill.</li>
 *   <li>Freeze frame for both players, then the throw, FREEZE_TICKS later, only if the victim is still in this game,
 *   alive, in the same level. Stars follow the flight.</li>
 * </ul>
 */
public final class ArenaBat
{
    /** One dealt by the bat itself: the throw is the point, not the damage. */
    private static final float DAMAGE = 1F;
    /** How long stars may follow a victim, at most. */
    private static final int FLIGHT_TICKS = 40;

    /** A player carrying the bat: its slot, the item set aside, from when to when (server ticks). */
    private record Carry(int slot, ItemStack setAside, int start, int end)
    {
    }

    /** A throw waiting for the end of the freeze frame; no game for a training dummy. */
    private record Launch(UUID victim, @Nullable UUID game, ResourceKey<Level> level, Vec3 speed, int at)
    {
    }

    /** A victim in flight, followed by stars until it lands or {@code until}. */
    private record Flight(ResourceKey<Level> level, int start, int until)
    {
    }

    private static final Map<UUID, Carry> CARRIED = new ConcurrentHashMap<>();
    private static final Map<UUID, Launch> PENDING = new ConcurrentHashMap<>();
    private static final Map<UUID, Flight> FLYING = new ConcurrentHashMap<>();
    /** The last speed a victim was thrown at, for the GameTests. */
    private static final Map<UUID, Vec3> LAUNCHED = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3> TAPPED = new ConcurrentHashMap<>();

    private ArenaBat()
    {
    }

    public static boolean isBat(final ItemStack stack)
    {
        return stack.getItem() instanceof ArenaBatItem;
    }

    public static ItemStack newBat()
    {
        return new ItemStack(ArenaBatParts.BAT.get());
    }

    public static boolean carries(final ServerPlayer player)
    {
        return CARRIED.containsKey(player.getUUID());
    }

    /** Server tick at which the player's bat breaks, -1 without one. */
    public static int endTick(final ServerPlayer player)
    {
        final Carry carry = CARRIED.get(player.getUUID());
        return carry == null ? -1 : carry.end();
    }

    /** The slot the bat holds, -1 without one. */
    public static int slot(final ServerPlayer player)
    {
        final Carry carry = CARRIED.get(player.getUUID());
        return carry == null ? -1 : carry.slot();
    }

    /** What the bat took the place of (a copy), empty without one. */
    public static ItemStack setAside(final ServerPlayer player)
    {
        final Carry carry = CARRIED.get(player.getUUID());
        return carry == null ? ItemStack.EMPTY : carry.setAside().copy();
    }

    /** The speed the player was last thrown at by a bat, null if never: for the GameTests. */
    @Nullable
    public static Vec3 launched(final UUID player)
    {
        return LAUNCHED.get(player);
    }

    /** For the GameTests: the bat breaks in {@code ticks}, as if its time had run. */
    public static void expireIn(final ServerPlayer player, final int ticks)
    {
        CARRIED.computeIfPresent(player.getUUID(), (id, carry) -> new Carry(carry.slot(), carry.setAside(), carry.start(),
          player.server.getTickCount() + ticks));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Getting and losing it

    /**
     * Puts a bat in the player's hand, the item there set aside; a player who already carries one gets their full time
     * again. Only for a living player in an arena game.
     */
    public static boolean give(final ServerPlayer player)
    {
        if (!ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            return false;
        }
        final int now = player.server.getTickCount();
        final int total = Config.ARENA_BAT_SECONDS.get() * 20;
        final Carry carried = CARRIED.get(player.getUUID());
        if (carried != null)
        {
            CARRIED.put(player.getUUID(), new Carry(carried.slot(), carried.setAside(), now, now + total));
            keepInSlot(player, CARRIED.get(player.getUUID()));
        }
        else
        {
            removeEveryBat(player);
            final Inventory inventory = player.getInventory();
            final int slot = inventory.selected;
            final ItemStack held = inventory.getItem(slot).copy();
            inventory.setItem(slot, newBat());
            CARRIED.put(player.getUUID(), new Carry(slot, held, now, now + total));
            player.inventoryMenu.broadcastChanges();
        }
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, total, 0, false, false, true));
        ArenaHud.push(player);
        return true;
    }

    /** The bat breaks: after a hit, or when its time is up. The item set aside comes back in its slot. */
    static void breakBat(final ServerPlayer player, final boolean afterHit)
    {
        final Carry carry = CARRIED.remove(player.getUUID());
        if (carry == null)
        {
            return;
        }
        removeEveryBat(player);
        final Inventory inventory = player.getInventory();
        if (!carry.setAside().isEmpty())
        {
            if (inventory.getItem(carry.slot()).isEmpty())
            {
                inventory.setItem(carry.slot(), carry.setAside());
            }
            else if (!inventory.add(carry.setAside()))
            {
                InterregneMod.LOGGER.warn("Arène : plus de place pour rendre {} à {} après la batte", carry.setAside(), player.getGameProfile().getName());
            }
        }
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
        player.removeEffect(MobEffects.GLOWING);
        if (!afterHit)
        {
            player.displayClientMessage(Component.translatableWithFallback("interregne.arena.bat.broken", "La batte s'est brisée")
              .withStyle(ChatFormatting.GRAY), true);
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8F, 1F);
        ArenaHud.push(player);
    }

    /**
     * At an arena death and at the exit: the bat and the item set aside go with the kit. The inventory is not touched
     * here (cleared by the death or the exit itself). Harmless when run twice.
     */
    static void clear(final ServerPlayer player)
    {
        CARRIED.remove(player.getUUID());
        PENDING.remove(player.getUUID());
        FLYING.remove(player.getUUID());
    }

    static void reset()
    {
        CARRIED.clear();
        PENDING.clear();
        FLYING.clear();
        LAUNCHED.clear();
        TAPPED.clear();
    }

    /** A thrown bat: the toss is cancelled (the stack is already out of the inventory, it is lost) and a new one made. */
    static void onToss(final ItemTossEvent event)
    {
        if (!isBat(event.getEntity().getItem()))
        {
            return;
        }
        event.setCanceled(true);
        if (event.getPlayer() instanceof ServerPlayer player)
        {
            final Carry carry = CARRIED.get(player.getUUID());
            if (carry != null)
            {
                keepInSlot(player, carry);
            }
            player.displayClientMessage(Component.translatableWithFallback("interregne.arena.bat.no_drop", "La batte ne se lâche pas")
              .withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** No bat ever lies on the ground, however it got there (a death, a full inventory). */
    static void onJoin(final EntityJoinLevelEvent event)
    {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ItemEntity item && isBat(item.getItem()))
        {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Where the bat may be

    /** Puts the bat back in its slot: from anywhere else in the player's reach, or new when it is nowhere. */
    private static void keepInSlot(final ServerPlayer player, final Carry carry)
    {
        final Inventory inventory = player.getInventory();
        boolean inSlot = isBat(inventory.getItem(carry.slot()));
        boolean changed = false;
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            if (i == carry.slot() || !isBat(inventory.getItem(i)))
            {
                continue;
            }
            if (inSlot)
            {
                inventory.setItem(i, ItemStack.EMPTY);
            }
            else
            {
                // Swapped with another slot: swapped back
                final ItemStack other = inventory.getItem(carry.slot());
                inventory.setItem(carry.slot(), inventory.getItem(i));
                inventory.setItem(i, other);
                inSlot = true;
            }
            changed = true;
        }
        if (isBat(player.containerMenu.getCarried()))
        {
            if (inSlot)
            {
                player.containerMenu.setCarried(ItemStack.EMPTY);
            }
            else
            {
                final ItemStack other = inventory.getItem(carry.slot());
                inventory.setItem(carry.slot(), player.containerMenu.getCarried());
                player.containerMenu.setCarried(other);
                inSlot = true;
            }
            changed = true;
        }
        changed |= removeFromGrid(player);
        changed |= removeFromOpenContainer(player);
        if (!inSlot)
        {
            final ItemStack other = inventory.getItem(carry.slot());
            inventory.setItem(carry.slot(), newBat());
            if (!other.isEmpty() && !inventory.add(other))
            {
                InterregneMod.LOGGER.warn("Arène : plus de place pour {} de {}, chassé par la batte", other, player.getGameProfile().getName());
            }
            changed = true;
        }
        if (changed)
        {
            player.inventoryMenu.broadcastChanges();
            player.containerMenu.broadcastChanges();
        }
    }

    private static boolean removeFromGrid(final ServerPlayer player)
    {
        boolean removed = false;
        final CraftingContainer grid = player.inventoryMenu.getCraftSlots();
        for (int i = 0; i < grid.getContainerSize(); i++)
        {
            if (isBat(grid.getItem(i)))
            {
                grid.removeItemNoUpdate(i);
                removed = true;
            }
        }
        return removed;
    }

    /** A bat put in a chest or any other open container than the player's own inventory. */
    private static boolean removeFromOpenContainer(final ServerPlayer player)
    {
        if (player.containerMenu == player.inventoryMenu)
        {
            return false;
        }
        boolean removed = false;
        for (final Slot slot : player.containerMenu.slots)
        {
            final Container container = slot.container;
            if (container != player.getInventory() && isBat(slot.getItem()))
            {
                slot.set(ItemStack.EMPTY);
                removed = true;
            }
        }
        return removed;
    }

    /** Every bat in the player's reach: inventory, cursor, grid, open container. */
    private static boolean removeEveryBat(final ServerPlayer player)
    {
        boolean removed = false;
        final Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            if (isBat(inventory.getItem(i)))
            {
                inventory.setItem(i, ItemStack.EMPTY);
                removed = true;
            }
        }
        if (isBat(player.containerMenu.getCarried()))
        {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            removed = true;
        }
        removed |= removeFromGrid(player);
        removed |= removeFromOpenContainer(player);
        return removed;
    }

    private static boolean holdsBatSomewhere(final ServerPlayer player)
    {
        return player.getInventory().contains(ArenaBat::isBat) || isBat(player.containerMenu.getCarried());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The swing

    public static void onChargeStart(final ServerPlayer player)
    {
        if (CARRIED.containsKey(player.getUUID()))
        {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ArenaSounds.BAT_CHARGE, SoundSource.PLAYERS, 1F, 1F);
        }
    }

    /**
     * The release of a charged swing. Nothing happens without a target, below the minimum charge, or when the arena
     * refuses the blow: the bat stays. A blow that lands throws the victim and breaks the bat.
     *
     * @return whether the blow landed
     */
    public static boolean swing(final ServerPlayer batter, final double charge)
    {
        final Carry carry = CARRIED.get(batter.getUUID());
        if (carry == null || charge < BatKnockback.MIN_CHARGE || ArenaDeath.isDead(batter) || !isBat(batter.getMainHandItem()))
        {
            return false;
        }
        final LivingEntity victim = target(batter);
        if (victim == null || !victim.hurt(batter.damageSources().playerAttack(batter), DAMAGE))
        {
            return false;
        }
        final double strength = BatKnockback.of(Config.ARENA_BAT_KNOCKBACK_BASE.get(), Config.ARENA_BAT_KNOCKBACK_FACTOR.get(),
          BatKnockback.missing(victim.getHealth(), victim.getMaxHealth()), charge);
        // Aimed: looking up sends the victim up, over the walls at full charge (out of the arena, which kills)
        final double[] speed = BatKnockback.launch(batter.getYRot(), batter.getXRot(), strength);
        final UUID game = victim instanceof ServerPlayer player ? ArenaSessions.gameOf(player) : null;
        if (game != null || victim instanceof ArenaMannequin)
        {
            PENDING.put(victim.getUUID(), new Launch(victim.getUUID(), game, victim.level().dimension(), new Vec3(speed[0], speed[1], speed[2]),
              batter.server.getTickCount() + BatKnockback.FREEZE_TICKS));
        }
        // Both clients write « HOME RUN » in big at this payload (BatClientParts)
        final ArenaBatHitPayload freeze = new ArenaBatHitPayload(BatKnockback.FREEZE_TICKS, batter.getId(), victim.getId());
        PacketDistributor.sendToPlayer(batter, freeze);
        if (victim instanceof ServerPlayer player)
        {
            PacketDistributor.sendToPlayer(player, freeze);
        }
        final ServerLevel level = (ServerLevel) victim.level();
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), ArenaSounds.BAT_IMPACT, SoundSource.PLAYERS, 1.5F, 1F);
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), ArenaSounds.BAT_HOME_RUN, SoundSource.PLAYERS, 1.5F, 1F);
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), ArenaSounds.CROWD_BIG, SoundSource.PLAYERS, 1F, 1F);
        breakBat(batter, true);
        return true;
    }

    /**
     * The nearest enemy in the cone in front of the batter: a living arena player of another colony, or a training
     * dummy of the arena (which stands for one).
     */
    @Nullable
    private static LivingEntity target(final ServerPlayer batter)
    {
        final Vec3 eye = batter.getEyePosition();
        final Vec3 look = batter.getLookAngle();
        final AABB around = batter.getBoundingBox().inflate(BatKnockback.REACH + 1);
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final LivingEntity other : batter.serverLevel().getEntitiesOfClass(LivingEntity.class, around,
          e -> e instanceof ServerPlayer p ? p != batter && p.isAlive() && !p.isSpectator() && ArenaCamps.hasSession(p) && !ArenaDeath.isDead(p)
            && !ArenaCamps.sameColony(p, batter) : e instanceof ArenaMannequin dummy && dummy.isAlive() && dummy.arena() != null))
        {
            final AABB box = other.getBoundingBox();
            final Vec3 nearest = new Vec3(Math.max(box.minX, Math.min(eye.x, box.maxX)), Math.max(box.minY, Math.min(eye.y, box.maxY)),
              Math.max(box.minZ, Math.min(eye.z, box.maxZ)));
            final Vec3 to = nearest.subtract(eye);
            if (BatKnockback.inCone(to.x, to.y, to.z, look.x, look.y, look.z) && to.length() < bestDistance)
            {
                best = other;
                bestDistance = to.length();
            }
        }
        return best;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick

    static void tick(final MinecraftServer server)
    {
        final int now = server.getTickCount();
        for (final Map.Entry<UUID, Carry> entry : CARRIED.entrySet())
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !ArenaSessions.inGame(player))
            {
                CARRIED.remove(entry.getKey());
            }
            else if (now >= entry.getValue().end())
            {
                ArenaSessions.safely(player, "batte cassée à la fin de son temps", () -> breakBat(player, false));
            }
            else
            {
                ArenaSessions.safely(player, "batte gardée dans sa case", () -> keepInSlot(player, entry.getValue()));
            }
        }
        for (final Launch launch : PENDING.values())
        {
            if (now >= launch.at())
            {
                PENDING.remove(launch.victim());
                throwVictim(server, launch, now);
            }
        }
        for (final Map.Entry<UUID, Flight> entry : FLYING.entrySet())
        {
            final Flight flight = entry.getValue();
            final LivingEntity victim = living(server, flight.level(), entry.getKey());
            if (victim == null || !victim.isAlive() || victim instanceof ServerPlayer player && (ArenaDeath.isDead(player) || !ArenaSessions.inGame(player))
                  || now >= flight.until() || victim.onGround() && now - flight.start() > 3)
            {
                FLYING.remove(entry.getKey());
            }
            else
            {
                final ServerLevel level = (ServerLevel) victim.level();
                level.sendParticles(ParticleTypes.FIREWORK, victim.getX(), victim.getY() + 1, victim.getZ(), 3, 0.25, 0.25, 0.25, 0.02);
                level.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1, victim.getZ(), 2, 0.3, 0.3, 0.3, 0.1);
            }
        }
        // A bat given by any other way (golden pedestal, airdrop crate) is turned into a carried one; anywhere else, gone
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (CARRIED.containsKey(player.getUUID()))
            {
                continue;
            }
            final boolean playing = ArenaSessions.inGame(player) && !ArenaDeath.isDead(player);
            if ((playing || now % 20 == 0) && holdsBatSomewhere(player))
            {
                ArenaSessions.safely(player, "batte reçue", () -> {
                    removeEveryBat(player);
                    if (playing)
                    {
                        give(player);
                    }
                    player.inventoryMenu.broadcastChanges();
                });
            }
        }
    }

    /**
     * For the RouteShot captures ({@code /arene dev ejecter}): the dummies near {@code at} are thrown as by a full swing
     * aimed up, as steep as a batter may aim, with no batter (nobody gets the kill).
     *
     * @return how many were thrown
     */
    public static int ejectForDev(final ServerLevel level, final Vec3 at, final float yaw)
    {
        int thrown = 0;
        final double[] speed = BatKnockback.launch(yaw, (float) -BatKnockback.MAX_AIM_UP_DEGREES, BatKnockback.FULL_STRENGTH);
        for (final ArenaMannequin dummy : level.getEntitiesOfClass(ArenaMannequin.class, new AABB(at, at).inflate(3), ArenaMannequin::isAlive))
        {
            PENDING.put(dummy.getUUID(), new Launch(dummy.getUUID(), null, level.dimension(), new Vec3(speed[0], speed[1], speed[2]),
              level.getServer().getTickCount() + BatKnockback.FREEZE_TICKS));
            level.playSound(null, dummy.getX(), dummy.getY(), dummy.getZ(), ArenaSounds.BAT_IMPACT, SoundSource.PLAYERS, 1.5F, 1F);
            thrown++;
        }
        return thrown;
    }

    /** A player online or a creature of that level, by id; null when gone. */
    @Nullable
    private static LivingEntity living(final MinecraftServer server, final ResourceKey<Level> level, final UUID id)
    {
        final ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null)
        {
            return player.level().dimension().equals(level) ? player : null;
        }
        final ServerLevel where = server.getLevel(level);
        return where != null && where.getEntity(id) instanceof LivingEntity entity ? entity : null;
    }

    /**
     * The throw after the freeze frame, only for a victim still alive in the same level: a player still in the same
     * game and online, a dummy not removed.
     */
    private static void throwVictim(final MinecraftServer server, final Launch launch, final int now)
    {
        final LivingEntity victim = living(server, launch.level(), launch.victim());
        if (victim == null || victim.isRemoved() || !victim.isAlive()
              || victim instanceof ServerPlayer player && (ArenaDeath.isDead(player) || launch.game() == null || !launch.game().equals(ArenaSessions.gameOf(player))))
        {
            return;
        }
        victim.setDeltaMovement(launch.speed());
        // Without it a server player never hears of a speed set on the server
        victim.hurtMarked = true;
        victim.hasImpulse = true;
        LAUNCHED.put(victim.getUUID(), launch.speed());
        FLYING.put(victim.getUUID(), new Flight(launch.level(), now, now + FLIGHT_TICKS));
    }

    /**
     * A plain left click with the bat that lands (demande du 2026-12-12): a knockback on top of the blow's own, along
     * the batter's look, so the victim is plainly pushed back, about 3 blocks. The bat stays.
     */
    public static void tap(final LivingEntity batter, final LivingEntity victim)
    {
        final double[] push = BatKnockback.tap(batter.getYRot());
        victim.setDeltaMovement(push[0], push[1], push[2]);
        // A player's own client moves them: without it the push never reaches it
        victim.hurtMarked = true;
        victim.hasImpulse = true;
        TAPPED.put(victim.getUUID(), victim.getDeltaMovement());
    }

    /** The speed a victim had right after the last left click of a bat, null if never: for the GameTests. */
    @Nullable
    public static Vec3 tapped(final UUID victim)
    {
        return TAPPED.get(victim);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // HUD

    static void fillHud(final ServerPlayer player, final ArenaHud.State state)
    {
        final Carry carry = CARRIED.get(player.getUUID());
        if (carry != null)
        {
            state.batTicks = Math.max(0, carry.end() - player.server.getTickCount());
            state.batTotalTicks = Math.max(1, carry.end() - carry.start());
        }
    }
}
