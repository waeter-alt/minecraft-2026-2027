package fr.kodistan.interregne.arena.gimmick;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTraps;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The presses of Le Piège (retours 1, point 4, mod/docs/arenes-retours-1/4-presses.md): the brass heads over the belts
 * of the north and south corridors fall all game long, in cadence and offset one from the other, as the command-block
 * clock of the first build did.
 * <ul>
 *   <li>A blow: 20 ticks of warning (piston sound, a shadow on the floor, {@link #FX_SHADOW}), then the head comes down
 *   from {@code repos} to {@code bas} a layer every 2 ticks, holds, and goes back up a layer every 10 ticks.</li>
 *   <li>A fighter whose body meets a layer as it is laid dies ({@code interregne:arene_presse}): the puller of the
 *   console gets the kill when the blow is his and the victim his enemy, else the last hitter (the 10 s rule).</li>
 *   <li>A spared player (immune after the Noyau, or spared by the blow's {@link ArenaTraps.FireOptions}) stops the head
 *   above him for this blow: never a player walled in brass. Enemies in the same column die all the same.</li>
 *   <li>During the Surge the cadence doubles ({@link Cycle#period}); a blow under way always ends. The presses follow one
 *   common clock and their offsets shrink with the period ({@link Cycle#scaled}), so they stay offset during the Surge
 *   and after it.</li>
 *   <li>The console of a corridor's hammers ({@link #slam}) brings its heads down at once, outside the cadence.</li>
 * </ul>
 * Every block laid is remembered and taken back at {@code onClose} (the server stop goes through it, before the save),
 * at {@code onOpen} and when the layout changes. Called by {@link PiegeGimmick}; one instance, one arena open at a time.
 */
public final class PiegePresses
{
    public static final PiegePresses INSTANCE = new PiegePresses();

    /** The kind of {@link ArenaFxPayload} (channel {@link PiegeGimmick#FX_CHANNEL}) of the shadow under a head about to fall. */
    public static final String FX_SHADOW = "ombre";
    public static final int SHADOW_COLOR = 0x140C04;
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
      ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_presse"));
    /** Enough to kill through anything; not {@code Float.MAX_VALUE}, which a damage scaling would turn into infinity. */
    public static final float CRUSH = 1.0E6F;
    private static final ResourceLocation HEAD = ResourceLocation.fromNamespaceAndPath("create", "brass_casing");

    private static final SoundEvent RISE = ArenaSounds.of("arene.presse.monte");
    private static final SoundEvent STRIKE = ArenaSounds.of("arene.presse.frappe");

    /** The timing of a blow, pure (JUnit {@code PiegePressesTest}). Phases count ticks from the start of the warning. */
    public static final class Cycle
    {
        /** Ticks of warning before the head moves. */
        public static final int WARN = 20;
        public static final int LAYERS = 3;
        public static final int LAYER_STEP = 2;
        /** The head is at its lowest. */
        public static final int STRIKE = WARN + LAYER_STEP * (LAYERS - 1);
        public static final int HOLD = 10;
        public static final int RISE_STEP = 10;
        /** The head is back at rest. */
        public static final int END = STRIKE + HOLD + RISE_STEP * (LAYERS - 1);
        /** A period never shorter than a blow and a breath. */
        public static final int MIN_PERIOD = END + 6;
        /** The offsets of the arena file are written for this step between two presses ({@code pressOffsetTicks} scales them). */
        public static final int FILE_OFFSET_STEP = 20;

        private Cycle()
        {
        }

        /** The press's period: {@code pressPeriodTicks}, halved during the Surge, never below {@link #MIN_PERIOD}. */
        public static int period(final int base, final boolean surge)
        {
            return Math.max(MIN_PERIOD, surge ? base / 2 : base);
        }

        /** Where a press offset by {@code offset} stands in its cycle at tick {@code t}. */
        public static int phase(final int t, final int period, final int offset)
        {
            return Math.floorMod(t - offset, period);
        }

        /**
         * The offset at this period: the offsets are written for the period out of the Surge ({@code basePeriod}) and
         * shrink with it, so six presses spread over 120 ticks stay spread over 60, never two on the same tick.
         */
        public static int scaled(final int offset, final int period, final int basePeriod)
        {
            return basePeriod <= 0 ? offset : Math.round(offset * (float) period / basePeriod);
        }

        /**
         * The phase on tick {@code clock} of a press that stood at {@code phase}: a blow under way ({@code inBlow}) runs on
         * to its end whatever the period; otherwise the phase is the common clock's, offset. A change of period is so
         * never felt under a blow and never leaves two presses in step: resting, each one is set back on the clock.
         */
        public static int next(final int phase, final boolean inBlow, final int clock, final int period, final int offset)
        {
            return inBlow && phase + 1 < END ? phase + 1 : phase(clock, period, offset);
        }

        /** How many layers of the head are down at this phase (0 at rest, {@link #LAYERS} at the strike). */
        public static int depth(final int phase)
        {
            if (phase < WARN || phase >= END)
            {
                return 0;
            }
            if (phase < STRIKE)
            {
                return 1 + (phase - WARN) / LAYER_STEP;
            }
            if (phase < STRIKE + HOLD)
            {
                return LAYERS;
            }
            return LAYERS - 1 - (phase - STRIKE - HOLD) / RISE_STEP;
        }

        /** The offset of a press from the file's {@code decalage}, for the {@code pressOffsetTicks} setting. */
        public static int offset(final int fileOffset, final int offsetTicks)
        {
            return Math.round(fileOffset * (float) offsetTicks / FILE_OFFSET_STEP);
        }

        /** The y of the {@code k}-th layer laid (0 first, right under the head at rest). */
        public static int layerY(final int rest, final int k)
        {
            return rest - 1 - k;
        }
    }

    /**
     * One press of {@code gimmick.presses}: its head's footprint, the y of its underside at rest ({@code repos}) and the
     * lowest y it reaches ({@code bas}, where the feet stand), its offset in ticks.
     */
    public record Press(String id, String corridor, int minX, int minZ, int maxX, int maxZ, int rest, int low, int offset)
    {
        public AABB layer(final int y)
        {
            return new AABB(minX, y, minZ, maxX + 1, y + 1, maxZ + 1);
        }

        public Vec3 centre(final double y)
        {
            return new Vec3((minX + maxX + 1) / 2.0, y, (minZ + maxZ + 1) / 2.0);
        }
    }

    /** Where one press stands. */
    private static final class State
    {
        final Press press;
        int phase;
        /** The cadence's blow runs (it began with its warning, not halfway through a console's). */
        boolean armed;
        /** A console's blow: its phase, -1 for none. */
        int forced = -1;
        int laid;
        /** A spared player stopped the head for this blow. */
        boolean blocked;
        Set<UUID> spared = Set.of();
        @Nullable
        UUID puller;

        State(final Press press)
        {
            this.press = press;
        }

        int stage()
        {
            if (forced >= 0)
            {
                return forced;
            }
            return armed ? phase : Cycle.END;
        }

        boolean striking()
        {
            final int stage = stage();
            return stage >= Cycle.WARN && stage < Cycle.END;
        }

        void startBlow(final Set<UUID> spared, @Nullable final ServerPlayer puller)
        {
            this.blocked = false;
            this.spared = spared;
            this.puller = puller == null ? null : puller.getUUID();
        }
    }

    private final Map<String, State> states = new LinkedHashMap<>();
    /** Every block laid by a head and still there: taken back at close, open and when the layout changes. */
    private final Set<BlockPos> laid = new LinkedHashSet<>();
    @Nullable
    private ArenaLayout cachedLayout;
    private List<Press> cachedPresses = List.of();
    private boolean cycleRunning = true;
    /** The common clock of the cadence: ticks since the presses were set up, -1 before the first. */
    private int clock = -1;
    private boolean warnedHead;

    private PiegePresses()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The file

    /** @throws IllegalArgumentException naming the faulty press and field, in French */
    public static List<Press> parse(final ArenaLayout.Gimmick gimmick)
    {
        if (!gimmick.has("presses"))
        {
            return List.of();
        }
        final List<Press> presses = new ArrayList<>();
        final Set<String> ids = new HashSet<>();
        for (final JsonObject json : gimmick.objects("presses"))
        {
            final String id = json.has("id") && json.get("id").isJsonPrimitive() ? json.get("id").getAsString() : null;
            if (id == null || !ids.add(id))
            {
                throw new IllegalArgumentException("presse sans « id » ou en double : " + id);
            }
            final String where = "presse « " + id + " »";
            final int[] from = triple(json.get("de"), where + ".de");
            final int[] to = triple(json.get("a"), where + ".a");
            final int rest = integer(json, "repos", where);
            final int low = integer(json, "bas", where);
            if (rest - low != Cycle.LAYERS)
            {
                throw new IllegalArgumentException(where + " : « repos » - « bas » doit valoir " + Cycle.LAYERS + " (" + rest + " - " + low + ")");
            }
            final int minX = Math.min(from[0], to[0]);
            final int maxX = Math.max(from[0], to[0]);
            final int minZ = Math.min(from[2], to[2]);
            final int maxZ = Math.max(from[2], to[2]);
            if ((maxX - minX + 1) * (maxZ - minZ + 1) > 64)
            {
                throw new IllegalArgumentException(where + " : tête de plus de 64 blocs");
            }
            final int offset = json.has("decalage") ? integer(json, "decalage", where) : 0;
            final String corridor = json.has("couloir") && json.get("couloir").isJsonPrimitive() ? json.get("couloir").getAsString() : "";
            presses.add(new Press(id, corridor, minX, minZ, maxX, maxZ, rest, low, offset));
        }
        return List.copyOf(presses);
    }

    private static int[] triple(@Nullable final JsonElement element, final String where)
    {
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != 3)
        {
            throw new IllegalArgumentException(where + " : position [x, y, z] attendue");
        }
        final JsonArray array = element.getAsJsonArray();
        return new int[] {array.get(0).getAsInt(), array.get(1).getAsInt(), array.get(2).getAsInt()};
    }

    private static int integer(final JsonObject json, final String field, final String where)
    {
        final JsonElement element = json.get(field);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
        {
            throw new IllegalArgumentException(where + " : « " + field + " » doit être un nombre");
        }
        return element.getAsInt();
    }

    /** The presses of the layout; none when the file has none or a faulty one (the error is in the log). */
    public synchronized List<Press> presses(final ArenaLayout layout)
    {
        if (layout != cachedLayout)
        {
            List<Press> presses = List.of();
            if (layout.gimmick() != null)
            {
                try
                {
                    presses = parse(layout.gimmick());
                }
                catch (final IllegalArgumentException e)
                {
                    InterregneMod.LOGGER.error("Piège : presses illisibles, aucune ne tombe : {}", e.getMessage());
                }
            }
            cachedLayout = layout;
            cachedPresses = presses;
        }
        return cachedPresses;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing

    public void onOpen(final ServerLevel level, final ArenaLayout layout)
    {
        giveBack(level);
        states.clear();
        cycleRunning = true;
        sync(level, layout);
    }

    public void onClose(final ServerLevel level)
    {
        giveBack(level);
        states.clear();
    }

    /** The heads back up: every block a head laid is air again (if it is still the head's). */
    public void giveBack(final ServerLevel level)
    {
        final Block head = headBlock();
        for (final BlockPos pos : laid)
        {
            if (level.isLoaded(pos) && level.getBlockState(pos).is(head))
            {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        laid.clear();
        for (final State state : states.values())
        {
            state.laid = 0;
            state.forced = -1;
            state.armed = false;
        }
    }

    /** The states follow the layout's presses: a new layout gives its blocks back and starts its presses at their offset. */
    private void sync(final ServerLevel level, final ArenaLayout layout)
    {
        final List<Press> presses = presses(layout);
        boolean same = presses.size() == states.size();
        for (final Press press : presses)
        {
            final State state = states.get(press.id());
            same &= state != null && state.press.equals(press);
        }
        if (same)
        {
            return;
        }
        giveBack(level);
        states.clear();
        clock = -1;
        final int period = Cycle.period(Config.ARENA_PIEGE_PRESS_PERIOD_TICKS.get(), false);
        for (final Press press : presses)
        {
            final State state = new State(press);
            // one tick before its phase at t = 0: a press with no offset starts its warning on the first tick
            state.phase = Cycle.phase(-1, period, Cycle.offset(press.offset(), Config.ARENA_PIEGE_PRESS_OFFSET_TICKS.get()));
            states.put(press.id(), state);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The clock

    /** One tick of every press of the layout (from {@link PiegeGimmick#tick}, or the GameTests). */
    public void tick(final ServerLevel level, final ArenaLayout layout, final List<ServerPlayer> fighters, final boolean surge)
    {
        sync(level, layout);
        if (states.isEmpty())
        {
            return;
        }
        final int base = Config.ARENA_PIEGE_PRESS_PERIOD_TICKS.get();
        final int basePeriod = Cycle.period(base, false);
        final int period = Cycle.period(base, surge);
        final int offsetTicks = Config.ARENA_PIEGE_PRESS_OFFSET_TICKS.get();
        if (cycleRunning)
        {
            clock++;
        }
        for (final State state : states.values())
        {
            if (cycleRunning)
            {
                final boolean inBlow = state.armed && state.phase + 1 < Cycle.END;
                final int offset = Cycle.scaled(Cycle.offset(state.press.offset(), offsetTicks), period, basePeriod);
                state.phase = Cycle.next(state.phase, state.armed, clock, period, offset);
                if (!inBlow)
                {
                    // resting: a blow starts only from its warning, never halfway (a press set back mid-blow waits)
                    state.armed = false;
                    if (state.phase == 0 && state.forced < 0)
                    {
                        state.armed = true;
                        state.startBlow(Set.of(), null);
                        warn(level, state.press, Cycle.STRIKE);
                    }
                }
            }
            final int stage = state.stage();
            move(level, fighters, state, Cycle.depth(stage));
            if (stage == Cycle.STRIKE)
            {
                strike(level, state);
            }
            if (state.forced >= 0 && ++state.forced >= Cycle.END)
            {
                state.forced = -1;
            }
        }
    }

    /** Lays or takes back layers until {@code depth} are down; a spared player in the way stops the head for this blow. */
    private void move(final ServerLevel level, final List<ServerPlayer> fighters, final State state, final int depth)
    {
        final Press press = state.press;
        while (state.laid < depth && !state.blocked)
        {
            final int y = Cycle.layerY(press.rest(), state.laid);
            final AABB box = press.layer(y);
            boolean stop = false;
            for (final ServerPlayer player : fighters)
            {
                if (player.level() != level || ArenaDeath.isDead(player) || !box.intersects(player.getBoundingBox()))
                {
                    continue;
                }
                if (state.spared.contains(player.getUUID()) || ArenaTraps.trapImmune(player))
                {
                    stop = true;
                }
                else
                {
                    crush(level, state, player);
                }
            }
            if (stop)
            {
                state.blocked = true;
                final Vec3 at = press.centre(y + 1);
                level.playSound(null, at.x, at.y, at.z, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.2F, 0.5F);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 14, 0.8, 0.05, 0.8, 0.12);
                break;
            }
            lay(level, press, y);
            state.laid++;
        }
        while (state.laid > depth)
        {
            state.laid--;
            unlay(level, press, Cycle.layerY(press.rest(), state.laid));
        }
    }

    private void lay(final ServerLevel level, final Press press, final int y)
    {
        final Block head = headBlock();
        for (int x = press.minX(); x <= press.maxX(); x++)
        {
            for (int z = press.minZ(); z <= press.maxZ(); z++)
            {
                final BlockPos pos = new BlockPos(x, y, z);
                if (level.isLoaded(pos) && level.getBlockState(pos).isAir())
                {
                    level.setBlock(pos, head.defaultBlockState(), Block.UPDATE_CLIENTS);
                    laid.add(pos);
                }
            }
        }
    }

    private void unlay(final ServerLevel level, final Press press, final int y)
    {
        final Block head = headBlock();
        for (int x = press.minX(); x <= press.maxX(); x++)
        {
            for (int z = press.minZ(); z <= press.maxZ(); z++)
            {
                final BlockPos pos = new BlockPos(x, y, z);
                if (laid.remove(pos) && level.isLoaded(pos) && level.getBlockState(pos).is(head))
                {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** Crushed: dead whatever the protection; the console's puller is the author when the victim is his enemy. */
    private static void crush(final ServerLevel level, final State state, final ServerPlayer victim)
    {
        ServerPlayer author = null;
        if (state.puller != null)
        {
            final ServerPlayer puller = level.getServer().getPlayerList().getPlayer(state.puller);
            // A dead puller or one of the victim's colony as author would cancel the damage (ArenaCombat): no author then
            if (puller != null && puller != victim && ArenaCamps.hasSession(puller) && !ArenaDeath.isDead(puller) && !ArenaCamps.sameColony(victim, puller))
            {
                author = puller;
            }
        }
        victim.invulnerableTime = 0;
        victim.hurt(damage(level, author), CRUSH);
    }

    /** The press's damage, with its author or none. */
    public static DamageSource damage(final ServerLevel level, @Nullable final ServerPlayer author)
    {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), author);
    }

    private static void warn(final ServerLevel level, final Press press, final int ticksToStrike)
    {
        final Vec3 at = press.centre(press.rest());
        level.playSound(null, at.x, at.y, at.z, RISE, SoundSource.BLOCKS, 1.6F, 0.8F);
        PacketDistributor.sendToPlayersInDimension(level, new ArenaFxPayload(PiegeGimmick.FX_CHANNEL, FX_SHADOW,
          List.of(new Vec3(press.minX(), press.low(), press.minZ()), new Vec3(press.maxX() + 1, press.low(), press.maxZ() + 1)), SHADOW_COLOR,
          Math.max(1, ticksToStrike), 1.0F));
    }

    private static void strike(final ServerLevel level, final State state)
    {
        if (state.blocked)
        {
            return;
        }
        final Vec3 at = state.press.centre(state.press.low());
        level.playSound(null, at.x, at.y, at.z, STRIKE, SoundSource.BLOCKS, 2.0F, 0.7F);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.2, at.z, 2, 0.6, 0.1, 0.6, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.1, at.z, 18, 1.0, 0.05, 1.0, 0.04);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The consoles

    /**
     * The {@link ArenaTraps.HammerHandler} of Le Piège: the console's signal is over, every press under the trap's
     * volume comes down at once. A press already in a blow ends it; the cadence takes over again after.
     */
    public void slam(final ServerLevel level, final ArenaDefinition arena, final ArenaTraps.Trap trap, @Nullable final ServerPlayer puller,
      final ArenaTraps.FireOptions options)
    {
        sync(level, ArenaLayouts.get(arena));
        for (final State state : states.values())
        {
            final Press press = state.press;
            if (press.maxX() < trap.volume().minX() || press.minX() > trap.volume().maxX() || press.maxZ() < trap.volume().minZ()
              || press.minZ() > trap.volume().maxZ() || state.striking())
            {
                continue;
            }
            state.armed = false;
            state.forced = Cycle.WARN;
            state.startBlow(options.spared(), puller);
            warn(level, press, Cycle.STRIKE - Cycle.WARN);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Blocks

    /** Create's brass casing, or a copper block when Create is not there (said once in the log). */
    public Block headBlock()
    {
        final Block block = BuiltInRegistries.BLOCK.getOptional(HEAD).orElse(null);
        if (block != null && block != Blocks.AIR)
        {
            return block;
        }
        if (!warnedHead)
        {
            warnedHead = true;
            InterregneMod.LOGGER.error("Piège : {} introuvable (Create absent ?), les presses tombent en bloc de cuivre", HEAD);
        }
        return Blocks.COPPER_BLOCK;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // GameTests

    /** The cadence on or off: off, only the consoles' blows move the heads. */
    public void setCycleForTest(final boolean running)
    {
        cycleRunning = running;
    }

    /** How many layers of this press are down now (-1 for an unknown press). */
    public int laidForTest(final String id)
    {
        final State state = states.get(id);
        return state == null ? -1 : state.laid;
    }

    public void resetForTest(@Nullable final ServerLevel level)
    {
        if (level != null)
        {
            giveBack(level);
        }
        laid.clear();
        states.clear();
        clock = -1;
        cachedLayout = null;
        cachedPresses = List.of();
        cycleRunning = true;
    }
}
