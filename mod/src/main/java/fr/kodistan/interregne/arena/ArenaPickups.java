package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import fr.kodistan.interregne.arena.item.ArenaCrystalItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The pedestals of the open arena (mod/docs/mode-pvp.md, 5.1, 5.2 and 5.7): what each holds, when it comes back, the
 * golden pedestal of the closed arenas, the pickup by passing over, and the crystals a victim drops.
 * <p>
 * The state lives here, in memory, per arena; the pedestals' block entities only show it. Its timers count the ticks
 * of {@link ArenaRuntime}'s timer, which runs only while someone plays in the open arena: an empty arena waits. A
 * restart forgets everything: the pedestals come back full.
 */
public final class ArenaPickups
{
    public static final String CRYSTAL_SMALL = "cristal_petit";
    public static final String CRYSTAL_LARGE = "cristal_gros";
    public static final String BONUS_SMALL = "bonus_petit";
    public static final String BONUS_LARGE = "bonus_gros";

    /** Pickups are looked for this often. */
    static final int CHECK_TICKS = 4;
    /** A dropped crystal stays this long on the ground. */
    public static final int DROPPED_LIFESPAN = 30 * 20;

    public static final int COMMON = 0xFFFFFF;
    public static final int RARE = 0x4AA8FF;
    public static final int EPIC = 0xB45CFF;
    public static final int LEGENDARY = 0xFFC21F;

    private static final class Slot
    {
        final BlockPos pos;
        final String type;
        /** cristal_petit, cristal_gros, or a bonus; empty while it comes back. */
        String content = "";
        int left;
        int total;
        /** The rare item of a golden pedestal, empty otherwise; the usual content stays under it, and its timer runs. */
        ItemStack golden = ItemStack.EMPTY;

        Slot(final BlockPos pos, final String type)
        {
            this.pos = pos;
            this.type = type;
        }
    }

    private static final class State
    {
        final List<Slot> slots = new ArrayList<>();
        /** Ticks before a pedestal turns golden, -1 while none is armed (an open arena, or one golden now). */
        int goldLeft = -1;
        int ticks;
    }

    private static final Map<String, State> STATES = new ConcurrentHashMap<>();
    /** What the last HUD push said of each player's ammunition, to send it again when it changes. */
    private static final Map<UUID, Integer> LAST_AMMO = new ConcurrentHashMap<>();
    /** Players whose last hit was the void's: their death drops no crystal (it would fall after them). */
    private static final Set<UUID> VOID_HIT = ConcurrentHashMap.newKeySet();

    /** Where the golden pedestals' items come from; the GameTests put their own. */
    private static Function<RandomSource, ItemStack> rewards = ArenaRewards::draw;

    private ArenaPickups()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // State

    private static State state(final ServerLevel level, final ArenaDefinition arena)
    {
        return STATES.computeIfAbsent(arena.id(), id -> {
            final State state = new State();
            for (final ArenaDefinition.Pedestal pedestal : arena.pedestals())
            {
                final Slot slot = new Slot(pedestal.pos(), pedestal.type());
                fill(slot, level.random);
                state.slots.add(slot);
            }
            arm(state, arena, level.random);
            return state;
        });
    }

    private static void fill(final Slot slot, final RandomSource random)
    {
        slot.content = switch (slot.type)
        {
            case BONUS_SMALL -> random.nextBoolean() ? ArenaBonuses.HASTE : ArenaBonuses.LEAP;
            case BONUS_LARGE -> random.nextBoolean() ? ArenaBonuses.RAGE : ArenaBonuses.SHIELD;
            default -> slot.type;
        };
        slot.left = 0;
    }

    /** The next golden pedestal, in a closed arena only: {@code goldPedestalMinutes} ± {@code goldPedestalJitter}. */
    private static void arm(final State state, final ArenaDefinition arena, final RandomSource random)
    {
        if (arena.kind() != ArenaDefinition.Kind.FERMEE || state.slots.isEmpty())
        {
            state.goldLeft = -1;
            return;
        }
        final int minutes = Config.ARENA_GOLD_PEDESTAL_MINUTES.get();
        final int jitter = Math.min(Config.ARENA_GOLD_PEDESTAL_JITTER.get(), Math.max(0, minutes - 1));
        state.goldLeft = Math.max(20, minutes * 1200 + (jitter == 0 ? 0 : random.nextInt(2 * jitter * 1200 + 1) - jitter * 1200));
    }

    /** The respawn delay of a pedestal's type, in ticks. */
    public static int respawnTicks(final String type)
    {
        return 20 * switch (type)
        {
            case CRYSTAL_SMALL -> Config.ARENA_CRYSTAL_RESPAWN_SMALL_SECONDS.get();
            case CRYSTAL_LARGE -> Config.ARENA_CRYSTAL_RESPAWN_LARGE_SECONDS.get();
            case BONUS_SMALL -> Config.ARENA_SMALL_BONUS_RESPAWN_SECONDS.get();
            default -> Config.ARENA_BIG_BONUS_RESPAWN_SECONDS.get();
        };
    }

    /** The rarity of a pedestal's type: the colour of its beam and the sound of its pickup. */
    static String rarity(final String type)
    {
        return switch (type)
        {
            case CRYSTAL_LARGE, BONUS_SMALL -> "rare";
            case BONUS_LARGE -> "epique";
            default -> "courant";
        };
    }

    static int color(final String rarity)
    {
        return switch (rarity)
        {
            case "rare" -> RARE;
            case "epique" -> EPIC;
            case "legendaire" -> LEGENDARY;
            default -> COMMON;
        };
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing, fixtures

    /** An arena opens: every pedestal full, the golden one armed. */
    public static void onOpened(final ServerLevel level, final ArenaDefinition arena)
    {
        STATES.remove(arena.id());
        state(level, arena);
    }

    /** An arena closes: its state and the crystals on its ground go; the loaded pedestals show nothing. */
    public static void onClosed(final ServerLevel level, final ArenaDefinition arena)
    {
        STATES.remove(arena.id());
        level.getEntities(EntityType.ITEM, AABB.of(arena.box()).inflate(8), item -> item.getItem().getItem() instanceof ArenaCrystalItem)
          .forEach(ItemEntity::discard);
        for (final ArenaDefinition.Pedestal pedestal : arena.pedestals())
        {
            if (level.isLoaded(pedestal.pos()) && level.getBlockEntity(pedestal.pos()) instanceof ArenaPedestalBlockEntity entity)
            {
                entity.show("", COMMON, 0, 0, false);
            }
        }
    }

    /** The fixture: a pedestal block at each place of the file whose chunk is loaded, showing its state. */
    public static void place(final ServerLevel level, final ArenaDefinition arena)
    {
        final State state = state(level, arena);
        for (final Slot slot : state.slots)
        {
            ArenaRuntime.ensureBlock(level, slot.pos, ArenaPickupParts.PEDESTAL.get().defaultBlockState());
            show(level, slot);
        }
    }

    private static void show(final ServerLevel level, final Slot slot)
    {
        if (!level.isLoaded(slot.pos) || !(level.getBlockEntity(slot.pos) instanceof ArenaPedestalBlockEntity entity))
        {
            return;
        }
        if (!slot.golden.isEmpty())
        {
            entity.show(BuiltInRegistries.ITEM.getKey(slot.golden.getItem()).toString(), LEGENDARY, 0, 0, true);
            return;
        }
        final String display = slot.content.isEmpty() ? lastDisplay(slot) : display(slot.content);
        entity.show(display, color(rarity(slot.type)), slot.left, slot.total, false);
    }

    /** What an empty pedestal still shows, greyed by its ring: the kind of thing coming back. */
    private static String lastDisplay(final Slot slot)
    {
        return switch (slot.type)
        {
            case BONUS_SMALL, BONUS_LARGE -> "";
            default -> display(slot.type);
        };
    }

    private static String display(final String content)
    {
        return switch (content)
        {
            case CRYSTAL_SMALL -> BuiltInRegistries.ITEM.getKey(ArenaPickupParts.CRYSTAL_SMALL.get()).toString();
            case CRYSTAL_LARGE -> BuiltInRegistries.ITEM.getKey(ArenaPickupParts.CRYSTAL_LARGE.get()).toString();
            default -> "bonus:" + content;
        };
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The timer (only while someone plays in the arena)

    /** One tick of the open arena's pedestals, with the players in a game there. */
    public static void tick(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        if (players.isEmpty())
        {
            return;
        }
        final State state = state(level, arena);
        state.ticks++;
        advance(level, arena, state, 1);
        if (state.ticks % CHECK_TICKS == 0)
        {
            pickups(level, arena, state, players);
        }
    }

    /** The GameTests' clock: {@code ticks} ticks of the pedestals at once, players or not. */
    public static void advanceForTest(final ServerLevel level, final ArenaDefinition arena, final int ticks)
    {
        advance(level, arena, state(level, arena), ticks);
    }

    /** The GameTests' pickup check, at once. */
    public static void pickupsForTest(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        pickups(level, arena, state(level, arena), players);
    }

    private static void advance(final ServerLevel level, final ArenaDefinition arena, final State state, final int ticks)
    {
        for (final Slot slot : state.slots)
        {
            if (slot.content.isEmpty())
            {
                slot.left -= ticks;
                if (slot.left <= 0)
                {
                    fill(slot, level.random);
                    show(level, slot);
                }
            }
        }
        if (state.goldLeft >= 0)
        {
            state.goldLeft -= ticks;
            if (state.goldLeft <= 0)
            {
                state.goldLeft = -1;
                if (!gild(level, state))
                {
                    arm(state, arena, level.random);
                }
            }
        }
    }

    /**
     * Every empty crystal pedestal of the arena full again at once (the Frenzy). Bonus pedestals and the golden one do
     * not move: the big bonuses keep their 3 minutes without announcement.
     *
     * @return how many pedestals were filled
     */
    public static int refillCrystals(final ServerLevel level, final ArenaDefinition arena)
    {
        int filled = 0;
        for (final Slot slot : state(level, arena).slots)
        {
            if ((slot.type.equals(CRYSTAL_SMALL) || slot.type.equals(CRYSTAL_LARGE)) && slot.content.isEmpty() && slot.golden.isEmpty())
            {
                fill(slot, level.random);
                show(level, slot);
                filled++;
            }
        }
        return filled;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The golden pedestal

    /** Turns a pedestal golden, one that is not already: false when none can be, or there is no rare item. */
    private static boolean gild(final ServerLevel level, final State state)
    {
        final List<Slot> candidates = state.slots.stream().filter(slot -> slot.golden.isEmpty()).toList();
        if (candidates.isEmpty() || state.slots.stream().anyMatch(slot -> !slot.golden.isEmpty()))
        {
            return false;
        }
        final ItemStack reward = rewards.apply(level.random);
        if (reward.isEmpty())
        {
            return false;
        }
        final Slot slot = candidates.get(level.random.nextInt(candidates.size()));
        slot.golden = reward.copy();
        show(level, slot);
        level.playSound(null, slot.pos, ArenaSounds.GOLD_PEDESTAL, SoundSource.BLOCKS, 4, 1);
        for (final ServerPlayer player : level.players())
        {
            if (ArenaSessions.inGame(player))
            {
                player.displayClientMessage(Component.translatable("interregne.arena.gold_pedestal"), true);
            }
        }
        return true;
    }

    /**
     * /arene dev socledore: a pedestal of the open arena turns golden now, even in an open arena (where it never does
     * otherwise), and even with one golden already gone unpicked.
     */
    public static boolean forceGold(final ServerLevel level, final ArenaDefinition arena)
    {
        final State state = state(level, arena);
        for (final Slot slot : state.slots)
        {
            if (!slot.golden.isEmpty())
            {
                return true;
            }
        }
        state.goldLeft = -1;
        return gild(level, state);
    }

    /** Whether a pedestal of the arena is golden now. */
    public static boolean hasGolden(final ArenaDefinition arena)
    {
        final State state = STATES.get(arena.id());
        return state != null && state.slots.stream().anyMatch(slot -> !slot.golden.isEmpty());
    }

    /** Ticks before the next golden pedestal, -1 when none is armed. */
    public static int goldTicksLeft(final ArenaDefinition arena)
    {
        final State state = STATES.get(arena.id());
        return state == null ? -1 : state.goldLeft;
    }

    /** The GameTests' rare items, until {@link #resetRewardsForTest}. */
    public static void rewardsForTest(final Function<RandomSource, ItemStack> source)
    {
        rewards = source;
    }

    public static void resetRewardsForTest()
    {
        rewards = ArenaRewards::draw;
    }

    /** The GameTests' fresh state for an arena of their own. */
    public static void forgetForTest(final ArenaDefinition arena)
    {
        STATES.remove(arena.id());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Pickups

    /** What a pedestal holds now: a content id, the golden item's id, or empty while it comes back. */
    @Nullable
    public static String content(final ArenaDefinition arena, final BlockPos pos)
    {
        final State state = STATES.get(arena.id());
        if (state == null)
        {
            return null;
        }
        for (final Slot slot : state.slots)
        {
            if (slot.pos.equals(pos))
            {
                return slot.golden.isEmpty() ? slot.content : "dore:" + BuiltInRegistries.ITEM.getKey(slot.golden.getItem());
            }
        }
        return null;
    }

    private static void pickups(final ServerLevel level, final ArenaDefinition arena, final State state, final List<ServerPlayer> players)
    {
        for (final Slot slot : state.slots)
        {
            if (slot.content.isEmpty() && slot.golden.isEmpty())
            {
                continue;
            }
            final AABB over = new AABB(slot.pos.getX(), slot.pos.getY(), slot.pos.getZ(), slot.pos.getX() + 1, slot.pos.getY() + 2, slot.pos.getZ() + 1);
            for (final ServerPlayer player : players)
            {
                if (player.level() == level && player.isAlive() && !ArenaDeath.isDead(player) && ArenaSessions.inGame(player)
                  && player.getBoundingBox().intersects(over) && take(level, arena, state, slot, player))
                {
                    break;
                }
            }
        }
    }

    private static boolean take(final ServerLevel level, final ArenaDefinition arena, final State state, final Slot slot, final ServerPlayer player)
    {
        if (!slot.golden.isEmpty())
        {
            final ItemStack reward = slot.golden.copy();
            if (!player.getInventory().add(reward) || !reward.isEmpty())
            {
                // A full bag: it waits on its pedestal
                return false;
            }
            player.inventoryMenu.broadcastChanges();
            slot.golden = ItemStack.EMPTY;
            arm(state, arena, level.random);
            // What the pedestal held before it turned golden is still there, or goes on coming back
            show(level, slot);
            level.playSound(null, slot.pos, ArenaSounds.pedestal("legendaire"), SoundSource.PLAYERS, 1, 1);
            return true;
        }
        final boolean taken = switch (slot.content)
        {
            case CRYSTAL_SMALL -> ArenaLoadout.applyCrystal(player, false);
            case CRYSTAL_LARGE -> ArenaLoadout.applyCrystal(player, true);
            default -> ArenaBonuses.apply(player, slot.content);
        };
        if (!taken)
        {
            return false;
        }
        slot.content = "";
        slot.total = respawnTicks(slot.type);
        slot.left = slot.total;
        show(level, slot);
        level.playSound(null, slot.pos, ArenaSounds.pedestal(rarity(slot.type)), SoundSource.PLAYERS, 1, 1);
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Crystals dropped at a death, and picked up from the ground

    /**
     * Before the kit is cleared at an arena death: a share of the ammunition falls as small crystals, for 30 s. Not for
     * a fall into the void: they would fall after the victim, where nobody can pick them up.
     */
    static void dropCrystals(final ServerPlayer player)
    {
        final ArenaKit kit = ArenaLoadout.current(player);
        if (VOID_HIT.remove(player.getUUID()) || kit.recharge())
        {
            return;
        }
        final int crystals = ArenaAmmo.droppedCrystals(ArenaLoadout.ammo(player, kit), Config.ARENA_AMMO_DROP_SHARE.get(), Config.ARENA_AMMO_SMALL.get());
        final ServerLevel level = player.serverLevel();
        for (int i = 0; i < crystals; i++)
        {
            final ItemEntity crystal = new ItemEntity(level, player.getX(), player.getY() + 0.5, player.getZ(),
              new ItemStack(ArenaPickupParts.CRYSTAL_SMALL.get()), (level.random.nextDouble() - 0.5) * 0.25, 0.25,
              (level.random.nextDouble() - 0.5) * 0.25);
            crystal.lifespan = DROPPED_LIFESPAN;
            crystal.setPickUpDelay(10);
            level.addFreshEntity(crystal);
        }
    }

    /** The last hit a player took, before their death is decided: the void's, or another one. */
    static void onDamage(final LivingDamageEvent.Pre event)
    {
        if (event.getEntity() instanceof ServerPlayer player && ArenaSessions.inGame(player))
        {
            if (event.getSource().is(DamageTypes.FELL_OUT_OF_WORLD))
            {
                VOID_HIT.add(player.getUUID());
            }
            else
            {
                VOID_HIT.remove(player.getUUID());
            }
        }
    }

    /**
     * A crystal on the ground is never picked up as an item: it turns into the toucher's own ammunition (or shortens a
     * melee kit's cooldowns), and stays there for a player at their cap.
     */
    static void onItemPickup(final ItemEntityPickupEvent.Pre event)
    {
        final ItemEntity entity = event.getItemEntity();
        if (!(entity.getItem().getItem() instanceof ArenaCrystalItem crystal))
        {
            return;
        }
        event.setCanPickup(TriState.FALSE);
        if (!(event.getPlayer() instanceof ServerPlayer player) || entity.hasPickUpDelay() || !ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            return;
        }
        final ItemStack stack = entity.getItem().copy();
        boolean taken = false;
        while (!stack.isEmpty() && ArenaLoadout.applyCrystal(player, crystal.large()))
        {
            stack.shrink(1);
            taken = true;
        }
        if (!taken)
        {
            return;
        }
        player.serverLevel().playSound(null, entity.getX(), entity.getY(), entity.getZ(), ArenaSounds.CRYSTAL, SoundSource.PLAYERS, 1, 1);
        if (stack.isEmpty())
        {
            entity.discard();
        }
        else
        {
            entity.setItem(stack);
        }
    }

    /** Arrows shot in an arena are never picked up again: the cap would mean nothing. */
    static void onEntityJoin(final EntityJoinLevelEvent event)
    {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof AbstractArrow arrow && ArenaDimensions.isArena(event.getLevel()))
        {
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        }
    }

    /** Once a second: a player whose ammunition count changed (a spell spent runes, an arrow left) gets their HUD again. */
    static void watchAmmo(final MinecraftServer server)
    {
        if (server.getTickCount() % 20 != 0)
        {
            return;
        }
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (!ArenaSessions.inGame(player))
            {
                continue;
            }
            final int ammo = ArenaLoadout.ammo(player, ArenaLoadout.current(player));
            final Integer last = LAST_AMMO.put(player.getUUID(), ammo);
            if (last == null || last != ammo)
            {
                ArenaHud.push(player);
            }
        }
    }

    static void forgetAmmo(final ServerPlayer player)
    {
        LAST_AMMO.remove(player.getUUID());
        VOID_HIT.remove(player.getUUID());
    }

    /** The block entity at a pedestal, for the GameTests. */
    @Nullable
    public static ArenaPedestalBlockEntity entity(final ServerLevel level, final BlockPos pos)
    {
        final BlockEntity entity = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
        return entity instanceof ArenaPedestalBlockEntity pedestal ? pedestal : null;
    }
}
