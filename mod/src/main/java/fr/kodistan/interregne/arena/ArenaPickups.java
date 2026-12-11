package fr.kodistan.interregne.arena;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import fr.kodistan.interregne.arena.item.ArenaCrystalItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.profiling.ProfilerFiller;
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
import java.util.HashMap;
import java.util.HashSet;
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

    /** What a pedestal may hold besides crystals and bonuses: an arena item ({@link ArenaItemParts}). */
    public static final String ITEM_PREFIX = "objet:";
    public static final String GRENADE = ITEM_PREFIX + "grenade";
    public static final String SMOKE = ITEM_PREFIX + "fumigene";
    public static final String LIGHTNING_FLASK = ITEM_PREFIX + "fiole_foudre";
    public static final String JUMP_PEARL = ITEM_PREFIX + "perle_saut";
    public static final String TOTEM = ITEM_PREFIX + "totem";
    public static final List<String> ITEMS = List.of(GRENADE, SMOKE, LIGHTNING_FLASK, JUMP_PEARL, TOTEM);

    /**
     * The ten things the « item or effect » half of a draw picks from, at equal weights (retours 1, point 10). The
     * bonuses are written out: the constants of {@link ArenaBonuses} are the same words, and this list must stay
     * readable by the JUnit draw test without loading the game.
     */
    public static final List<String> DRAWS = List.of(GRENADE, SMOKE, LIGHTNING_FLASK, JUMP_PEARL, TOTEM,
      "invisibilite", "vampirisme", "peau_de_fer", "hate", "bond");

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
        /** {@code "fixe": true} in the file: never drawn, it holds what its type held before the draws. */
        final boolean fixed;

        Slot(final BlockPos pos, final String type, final boolean fixed)
        {
            this.pos = pos;
            this.type = type;
            this.fixed = fixed;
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
    /**
     * The fixed pedestals of the arena files, by arena id, read by {@link FixedReader} beside {@link Arenas} (the
     * {@code "fixe"} field of a pedestal), and those the GameTests fix for arenas of their own.
     */
    private static volatile Map<String, Set<BlockPos>> fileFixed = Map.of();
    private static final Map<String, Set<BlockPos>> TEST_FIXED = new ConcurrentHashMap<>();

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
                final Slot slot = new Slot(pedestal.pos(), pedestal.type(), fixed(arena.id(), pedestal.pos()));
                fill(slot, level.random);
                state.slots.add(slot);
            }
            arm(state, arena, level.random);
            return state;
        });
    }

    private static void fill(final Slot slot, final RandomSource random)
    {
        slot.content = slot.fixed ? undrawn(slot.type, random) : draw(slot.type, random, Config.ARENA_PICKUPS_ITEM_SHARE.get());
        slot.left = 0;
    }

    /** What a pedestal of this type held before the draws: its crystal, or one of its two bonuses. */
    static String undrawn(final String type, final RandomSource random)
    {
        return switch (type)
        {
            case BONUS_SMALL -> random.nextBoolean() ? ArenaBonuses.HASTE : ArenaBonuses.LEAP;
            case BONUS_LARGE -> random.nextBoolean() ? ArenaBonuses.RAGE : ArenaBonuses.SHIELD;
            default -> type;
        };
    }

    /**
     * What a pedestal of this type gets at its (re)appearance (retours 1, point 10). Crystals and small bonuses: an item
     * or an effect {@code itemShare} of the time, one of {@link #DRAWS} at equal weights, ammunition otherwise (the
     * crystal of their size; a small crystal for a small bonus). Big bonuses keep their Rage or Shield, and a type this
     * class does not know stays itself. Pure: the random source is the only state.
     */
    public static String draw(final String type, final RandomSource random, final double itemShare)
    {
        return switch (type)
        {
            case CRYSTAL_SMALL, CRYSTAL_LARGE, BONUS_SMALL -> random.nextDouble() < itemShare ? DRAWS.get(random.nextInt(DRAWS.size())) : ammo(type);
            case BONUS_LARGE -> random.nextBoolean() ? ArenaBonuses.RAGE : ArenaBonuses.SHIELD;
            default -> type;
        };
    }

    /** The ammunition a pedestal of this type gives: its own crystal, a small one for a small bonus. */
    static String ammo(final String type)
    {
        return CRYSTAL_LARGE.equals(type) ? CRYSTAL_LARGE : CRYSTAL_SMALL;
    }

    /** Whether a pedestal's content is one of the drawn items or effects: it shines « rare », blue. */
    static boolean drawn(final String content)
    {
        return DRAWS.contains(content);
    }

    private static boolean fixed(final String arenaId, final BlockPos pos)
    {
        final Set<BlockPos> file = fileFixed.get(arenaId);
        final Set<BlockPos> test = TEST_FIXED.get(arenaId);
        return file != null && file.contains(pos) || test != null && test.contains(pos);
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

    /** The rarity of what a pedestal holds: « rare » for a drawn item or effect, its type's otherwise. */
    private static String rarity(final Slot slot)
    {
        return !slot.content.isEmpty() && drawn(slot.content) ? "rare" : rarity(slot.type);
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
        entity.show(display, color(rarity(slot)), slot.left, slot.total, false);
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

    /** What the pedestal's block entity draws for a content: an item id, or {@code bonus:<type>}. */
    static String display(final String content)
    {
        if (content.startsWith(ITEM_PREFIX))
        {
            final net.minecraft.world.item.Item item = ArenaItemParts.item(content);
            return item == null ? "" : BuiltInRegistries.ITEM.getKey(item).toString();
        }
        return switch (content)
        {
            case CRYSTAL_SMALL -> BuiltInRegistries.ITEM.getKey(ArenaPickupParts.CRYSTAL_SMALL.get()).toString();
            case CRYSTAL_LARGE -> BuiltInRegistries.ITEM.getKey(ArenaPickupParts.CRYSTAL_LARGE.get()).toString();
            default -> "bonus:" + content;
        };
    }

    /**
     * /arene dev socle: a pedestal block at {@code pos} showing {@code content}, full, for a look at it (a RouteShot);
     * it is no pedestal of the arena, nothing can be taken from it.
     *
     * @return false for an unknown content
     */
    static boolean showForDev(final ServerLevel level, final BlockPos pos, final String content)
    {
        final boolean known = content.equals(CRYSTAL_SMALL) || content.equals(CRYSTAL_LARGE) || ArenaBonuses.TYPES.contains(content)
          || ITEMS.contains(content);
        if (!known)
        {
            return false;
        }
        level.setBlock(pos, ArenaPickupParts.PEDESTAL.get().defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos) instanceof ArenaPedestalBlockEntity entity))
        {
            return false;
        }
        final String rarity = drawn(content) ? "rare" : switch (content)
        {
            case CRYSTAL_LARGE -> "rare";
            case ArenaBonuses.RAGE, ArenaBonuses.SHIELD -> "epique";
            default -> "courant";
        };
        entity.show(display(content), color(rarity), 0, 0, false);
        return true;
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
     * Every empty crystal pedestal of the arena full again at once (the Frenzy), always with ammunition: the « crystal
     * pedestals full » it promises, never a rain of grenades and totems. Bonus pedestals and the golden one do not move:
     * the big bonuses keep their 3 minutes without announcement.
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
                slot.content = ammo(slot.type);
                slot.left = 0;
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

    /**
     * The GameTests' {@code "fixe": true} for pedestals of an arena of their own (built by hand, without a file): their
     * content is never drawn. Before the arena's state is made (place, or forget first).
     */
    public static void fixForTest(final ArenaDefinition arena, final BlockPos... positions)
    {
        TEST_FIXED.computeIfAbsent(arena.id(), id -> ConcurrentHashMap.newKeySet()).addAll(List.of(positions));
    }

    /** The GameTests: every pedestal of the arena empty, coming back after its usual delay. */
    public static void drainForTest(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final Slot slot : state(level, arena).slots)
        {
            slot.content = "";
            slot.total = respawnTicks(slot.type);
            slot.left = slot.total;
            show(level, slot);
        }
    }

    /** The GameTests: a pedestal of the arena holds this content now. */
    public static void setForTest(final ServerLevel level, final ArenaDefinition arena, final BlockPos pos, final String content)
    {
        for (final Slot slot : state(level, arena).slots)
        {
            if (slot.pos.equals(pos))
            {
                slot.content = content;
                slot.left = 0;
                show(level, slot);
            }
        }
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
        final String rarity = rarity(slot);
        final boolean taken = switch (slot.content)
        {
            case CRYSTAL_SMALL -> ArenaLoadout.applyCrystal(player, false);
            case CRYSTAL_LARGE -> ArenaLoadout.applyCrystal(player, true);
            default -> slot.content.startsWith(ITEM_PREFIX) ? ArenaItemParts.give(player, slot.content) : ArenaBonuses.apply(player, slot.content);
        };
        if (!taken)
        {
            return false;
        }
        slot.content = "";
        slot.total = respawnTicks(slot.type);
        slot.left = slot.total;
        show(level, slot);
        level.playSound(null, slot.pos, ArenaSounds.pedestal(rarity), SoundSource.PLAYERS, 1, 1);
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

    // ---------------------------------------------------------------------------------------------------------------
    // Fixed pedestals of the files

    /**
     * Reads the {@code "fixe"} field of each pedestal of the arena files, beside {@link Arenas} which reads the rest
     * (its {@code ArenaDefinition.Pedestal} has no room for it). A file Arenas refuses is read here all the same: its
     * arena never opens, the set is never asked for.
     */
    static final class FixedReader extends SimpleJsonResourceReloadListener
    {
        FixedReader()
        {
            super(new Gson(), "arene");
        }

        @Override
        protected void apply(final Map<ResourceLocation, JsonElement> files, final ResourceManager manager, final ProfilerFiller profiler)
        {
            final Map<String, Set<BlockPos>> read = new HashMap<>();
            files.forEach((location, json) -> {
                final Set<BlockPos> fixed = fixedOf(json);
                if (!fixed.isEmpty())
                {
                    read.put(location.getPath(), Set.copyOf(fixed));
                }
            });
            fileFixed = Map.copyOf(read);
        }
    }

    /** The positions of the pedestals marked {@code "fixe": true} in an arena file; a malformed entry is skipped. */
    static Set<BlockPos> fixedOf(final JsonElement json)
    {
        final Set<BlockPos> fixed = new HashSet<>();
        if (!json.isJsonObject() || !json.getAsJsonObject().has("socles") || !json.getAsJsonObject().get("socles").isJsonArray())
        {
            return fixed;
        }
        for (final JsonElement element : json.getAsJsonObject().getAsJsonArray("socles"))
        {
            try
            {
                final JsonObject pedestal = element.getAsJsonObject();
                if (pedestal.has("fixe") && pedestal.get("fixe").getAsBoolean())
                {
                    final var pos = pedestal.getAsJsonArray("pos");
                    fixed.add(new BlockPos(pos.get(0).getAsInt(), pos.get(1).getAsInt(), pos.get(2).getAsInt()));
                }
            }
            catch (final RuntimeException e)
            {
                // ArenaDefinition says what is wrong with the entry
            }
        }
        return fixed;
    }
}
