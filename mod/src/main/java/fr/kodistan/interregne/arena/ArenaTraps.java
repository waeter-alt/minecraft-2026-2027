package fr.kodistan.interregne.arena;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaHitPayload;
import fr.kodistan.interregne.arena.gimmick.PiegeGimmick;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Traps fired from a console (mod/docs/arenes-gameplay.md, 4.4 and 5, item 8). A trap is declared in the arena's file,
 * under {@code gimmick.pieges}, and needs no code of its own:
 * <pre>
 * { "id": "marteaux_nord", "type": "marteaux", "consoles": [[x, y, z]], "volume": { "de": [..], "a": [..] },
 *   "plancher": { "de": [..], "a": [..] }, "secondes": 3, "degats": 12, "force": 1.6 }   (the last four optional)
 * </pre>
 * A pull on one of its consoles gives {@code trapSignalTicks} of red signal over the volume (siren), then the effect;
 * the trap fires again {@code trapCooldownSeconds} after the pull (the console's light, red then green). Credit: when
 * the effect starts and at each of its ticks, every enemy of the puller in the volume gets
 * {@link ArenaKillCredit#hit} from the puller, so that a death by fall or lava (no author) goes to the puller by the
 * 10 s rule, and a kill by a trap shows as {@code TRAP_KILL} in the feed. The traps that hurt (hammers, darts, gas)
 * spare the puller and their allies; the ones that move the ground (trapdoor, spring) take everyone, puller and allies
 * included, and credit nothing on an ally. An immune player who falls through a trapdoor is put back on its edge, whoever fired it.
 * <p>
 * Per arena (retours 1, mod/docs/arenes-retours-1/3-pieges.md): its gimmick may register a {@link Tuning} (darts, gas,
 * spring's crash and landing) and a {@link HammerHandler} (real presses instead of the abstract hammers); without them a
 * trap keeps its type's values. {@link FireOptions} let the Noyau's Surcharge spare a side, keep a platform in the
 * trapdoor and restart a trap already running; {@link #grantTrapImmunity} shelters a player from every trap.
 */
public final class ArenaTraps
{
    /** The channel of the {@link ArenaFxPayload}s ({@code signal}, {@code actif}), drawn by {@code TrapClientParts}. */
    public static final String CHANNEL = "piege";
    public static final int SIGNAL_COLOR = 0xFF3030;

    /** The trap types, by their word in the file. */
    public enum Type
    {
        /** The floor opens for a while: whoever stands there falls (everyone). */
        TRAPPE("trappe", false, 60, 0, 0, 0x8A5A2B),
        /** Three hammers strike one after the other along the volume: damage and a side push (enemies only). */
        MARTEAUX("marteaux", true, 20, 12, 1.2, 0xC0C0C0),
        /** Three volleys of darts along the volume (enemies only). */
        FLECHETTES("flechettes", true, 30, 4, 0, 0xE0D080),
        /** A cloud: Slowness and Nausea while one stays in it (enemies only). */
        GAZ("gaz", true, 80, 0, 0, 0x70D040),
        /** Throws whoever stands on it into the air (everyone). */
        RESSORT("ressort", false, 10, 0, 1.6, 0x40A0FF);

        public final String id;
        /** Hurts: spares the puller's side. Otherwise it moves the ground, and takes everyone. */
        public final boolean direct;
        final int effectTicks;
        final float damage;
        final double force;
        public final int color;

        Type(final String id, final boolean direct, final int effectTicks, final float damage, final double force, final int color)
        {
            this.id = id;
            this.direct = direct;
            this.effectTicks = effectTicks;
            this.damage = damage;
            this.force = force;
            this.color = color;
        }

        @Nullable
        public static Type of(final String id)
        {
            for (final Type type : values())
            {
                if (type.id.equals(id))
                {
                    return type;
                }
            }
            return null;
        }

        public SoundEvent sound()
        {
            return ArenaSounds.of("arene.piege." + id);
        }
    }

    /**
     * One trap of an arena's file.
     *
     * @param floor     the blocks a trapdoor takes away (default: the bottom layer of the volume), null for the other types
     * @param damageSet the file writes its {@code degats}: they win over the arena's {@link Tuning}
     */
    public record Trap(String id, Type type, List<BlockPos> consoles, BoundingBox volume, @Nullable BoundingBox floor, int effectTicks,
      float damage, double force, boolean damageSet)
    {
        /** A copy made by code: its damage counts as written when it differs from the type's. */
        public Trap(final String id, final Type type, final List<BlockPos> consoles, final BoundingBox volume, @Nullable final BoundingBox floor,
          final int effectTicks, final float damage, final double force)
        {
            this(id, type, consoles, volume, floor, effectTicks, damage, force, damage != type.damage);
        }

        public AABB aabb()
        {
            return AABB.of(volume);
        }

        public Vec3 centre()
        {
            return aabb().getCenter();
        }
    }

    /** What a pull on a console did. */
    public enum Pull
    {
        FIRED,
        /** Still recharging. */
        COOLDOWN,
        /** Its signal or effect still runs. */
        BUSY,
        /** No trap of the open arena has a console here. */
        NO_TRAP,
        /** A hidden admin's pull, with a player in the way. */
        OCCUPIED,
        /** The player is not fighting in the open arena (out of a game, dead, on a safe balcony). */
        NOT_PLAYING
    }

    /**
     * The values of an arena's traps, registered by its gimmick ({@link #setTuning}). Without one, a trap keeps its type's
     * values: Les Portes never change. The file's {@code degats}, when written, win over both.
     */
    public interface Tuning
    {
        Tuning DEFAULT = new Tuning()
        {
        };

        /** The damage of a hurting trap of this type (hammer blow, dart volley). */
        default float damage(final Type type, final float fallback)
        {
            return fallback;
        }

        /** What the gas deals every 10 ticks, on top of Slowness and Nausea; 0 for none. */
        default float gasDamage()
        {
            return 0;
        }

        /** The Poison the gas gives (0 = Poison I), renewed every 10 ticks; below 0 for none. */
        default int gasPoison()
        {
            return -1;
        }

        /** What a spring's throw deals when the head hits a ceiling on the way up; 0 for none. */
        default float ceilingDamage()
        {
            return 0;
        }

        /** What a spring's throw deals when it lands within {@link ArenaTraps#LANDING_WINDOW} ticks (no ceiling met); 0 for none. */
        default float landingDamage()
        {
            return 0;
        }
    }

    /** What strikes when a console fires a hammers trap of an arena that registered one ({@link #setHammerHandler}). */
    @FunctionalInterface
    public interface HammerHandler
    {
        /**
         * The signal is over: the hammers strike now. Credit and the spared side are the handler's to respect
         * ({@link #trapImmune}, {@link FireOptions#spared()}).
         */
        void slam(ServerLevel level, ArenaDefinition arena, Trap trap, @Nullable ServerPlayer puller, FireOptions options);
    }

    /**
     * How a trap is fired beyond the usual pull.
     *
     * @param spared    players the trap never touches (no harm, no throw; a trapdoor gives them to {@code rescue})
     * @param keepFloor the trapdoor's blocks that stay in place (a platform), null for none
     * @param rescue    what happens to a spared or immune player who falls through the open trapdoor anyway, null to put
     *                  them back on its edge
     * @param force     a run of this trap in progress is stopped (floor put back) and the trap fired at once, recharge or not
     */
    public record FireOptions(Set<UUID> spared, @Nullable Predicate<BlockPos> keepFloor, @Nullable Consumer<ServerPlayer> rescue, boolean force)
    {
        public static final FireOptions NONE = new FireOptions(Set.of(), null, null, false);

        public FireOptions
        {
            spared = spared == ArenaIncognito.EVERYONE ? spared : Set.copyOf(spared);
        }
    }

    private enum Phase
    {
        SIGNAL,
        ACTIVE
    }

    /** A trap firing: its signal, then its effect. */
    private static final class Running
    {
        final String arena;
        final Trap trap;
        @Nullable
        final UUID puller;
        @Nullable
        final Integer pullerColony;
        final int signalTicks;
        final Tuning tuning;
        final FireOptions options;
        Phase phase = Phase.SIGNAL;
        int start;
        /** The trapdoor's blocks taken away, to put back. */
        final Map<BlockPos, BlockState> opened = new LinkedHashMap<>();
        /** Who stood over the trapdoor since it opened: whoever walks in the room below did not fall. */
        final Set<UUID> above = new HashSet<>();
        @Nullable
        Consumer<ServerPlayer> rescue;
        /** Who a hammer already struck this time. */
        final Set<UUID> struck = new HashSet<>();

        Running(final String arena, final Trap trap, @Nullable final ServerPlayer puller, final int signalTicks, final int now, final Tuning tuning,
          final FireOptions options)
        {
            this.arena = arena;
            this.trap = trap;
            this.puller = puller == null ? null : puller.getUUID();
            this.pullerColony = puller == null ? null : ArenaCamps.colonyOf(puller);
            this.signalTicks = signalTicks;
            this.start = now;
            this.tuning = tuning;
            this.options = options;
        }
    }

    /** A player thrown by a spring whose crash or landing hurts (a {@link Tuning} with ceiling or landing damage). */
    private static final class Launch
    {
        final String arena;
        @Nullable
        final UUID puller;
        final float ceiling;
        final float landing;
        final int start;
        double lastY;
        double lastDy;
        boolean airborne;

        Launch(final String arena, @Nullable final UUID puller, final float ceiling, final float landing, final int start, final double y)
        {
            this.arena = arena;
            this.puller = puller;
            this.ceiling = ceiling;
            this.landing = landing;
            this.start = start;
            this.lastY = y;
        }
    }

    private record Pending(String arena, Trap trap, int readyAt)
    {
    }

    /** A victim's last credit from a trap, for the {@code TRAP_KILL} line of the feed. */
    private record TrapHit(UUID puller, int tick)
    {
    }

    private static final Map<String, Running> RUNNING = new ConcurrentHashMap<>();
    private static final Map<String, Pending> RECHARGING = new ConcurrentHashMap<>();
    /**
     * The scientist's key, kept only until PiegeGimmick and ArenaPiegeTests (the Surcharge task) stop calling it: the
     * Noyau no longer gives it (retours 1, point 5).
     */
    @Deprecated(forRemoval = true)
    private static final Map<UUID, Integer> KEYS = new ConcurrentHashMap<>();
    private static final Map<UUID, TrapHit> TRAP_HITS = new ConcurrentHashMap<>();
    /** By gimmick type ({@code gimmick.type} of the arena's file). */
    private static final Map<String, Tuning> TUNINGS = new ConcurrentHashMap<>();
    private static final Map<String, HammerHandler> HAMMERS = new ConcurrentHashMap<>();
    /** Players no trap touches until that tick (the side that took the Noyau). */
    private static final Map<UUID, Integer> IMMUNE = new ConcurrentHashMap<>();
    private static final Map<UUID, Launch> LAUNCHED = new ConcurrentHashMap<>();
    /** How long after a spring's throw its landing still hurts. */
    public static final int LANDING_WINDOW = 60;
    /** How high over a trapdoor a jump still falls into it. */
    private static final int OVER_TRAPDOOR = 8;

    private static final SoundEvent SIGNAL = ArenaSounds.of("arene.piege.signal");
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1.0F, 0.15F, 0.15F), 1.6F);
    private static final DustParticleOptions GREEN = new DustParticleOptions(new Vector3f(0.45F, 0.85F, 0.2F), 2.5F);

    @Nullable
    private static ArenaLayout cachedLayout;
    private static List<Trap> cachedTraps = List.of();

    private ArenaTraps()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Per arena

    /** The values of the traps of every arena whose gimmick is of this type; null puts the types' values back. */
    public static void setTuning(final String gimmickType, @Nullable final Tuning tuning)
    {
        if (tuning == null)
        {
            TUNINGS.remove(gimmickType);
        }
        else
        {
            TUNINGS.put(gimmickType, tuning);
        }
    }

    /** What the hammers traps of the arenas of this gimmick type do; null puts the abstract hammers back. */
    public static void setHammerHandler(final String gimmickType, @Nullable final HammerHandler handler)
    {
        if (handler == null)
        {
            HAMMERS.remove(gimmickType);
        }
        else
        {
            HAMMERS.put(gimmickType, handler);
        }
    }

    @Nullable
    private static String gimmickType(final ArenaDefinition arena)
    {
        final ArenaLayout.Gimmick gimmick = ArenaLayouts.get(arena).gimmick();
        return gimmick == null ? null : gimmick.type();
    }

    public static Tuning tuning(final ArenaDefinition arena)
    {
        final String type = gimmickType(arena);
        final Tuning tuning = type == null ? null : TUNINGS.get(type);
        return tuning == null ? Tuning.DEFAULT : tuning;
    }

    /** The damage this run's trap deals: the file's, else the arena's tuning, else the type's. */
    private static float damageOf(final Running run)
    {
        return run.trap.damageSet() ? run.trap.damage() : run.tuning.damage(run.trap.type(), run.trap.damage());
    }

    /** No trap touches this player for {@code ticks}: no harm, no throw, no credit (the Noyau's Surcharge). */
    public static void grantTrapImmunity(final ServerPlayer player, final int ticks)
    {
        IMMUNE.merge(player.getUUID(), player.server.getTickCount() + ticks, Math::max);
    }

    public static boolean trapImmune(final ServerPlayer player)
    {
        final Integer until = IMMUNE.get(player.getUUID());
        return until != null && player.server.getTickCount() < until;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The file

    /** The traps of a layout; none when its {@code gimmick.pieges} is faulty (the error is in the log and {@link #problems}). */
    public static synchronized List<Trap> traps(final ArenaLayout layout)
    {
        if (layout != cachedLayout)
        {
            List<Trap> traps;
            try
            {
                traps = parse(layout);
            }
            catch (final IllegalArgumentException e)
            {
                InterregneMod.LOGGER.error("Arène : pièges illisibles, aucun n'est actif : {}", e.getMessage());
                traps = List.of();
            }
            cachedLayout = layout;
            cachedTraps = traps;
        }
        return cachedTraps;
    }

    /** What is wrong with the layout's traps, for {@code /arene verifier}; empty when all is well. */
    public static List<String> problems(final ArenaLayout layout)
    {
        try
        {
            parse(layout);
            return List.of();
        }
        catch (final IllegalArgumentException e)
        {
            return List.of("pièges : " + e.getMessage());
        }
    }

    @Nullable
    public static Trap trap(final ArenaLayout layout, final String id)
    {
        for (final Trap trap : traps(layout))
        {
            if (trap.id().equals(id))
            {
                return trap;
            }
        }
        return null;
    }

    /** The trap a console at this position fires, null when none. */
    @Nullable
    public static Trap trapAt(final ArenaLayout layout, final BlockPos console)
    {
        for (final Trap trap : traps(layout))
        {
            if (trap.consoles().contains(console))
            {
                return trap;
            }
        }
        return null;
    }

    /** @throws IllegalArgumentException naming the faulty trap and field, in French */
    static List<Trap> parse(final ArenaLayout layout)
    {
        final ArenaLayout.Gimmick gimmick = layout.gimmick();
        if (gimmick == null || !gimmick.has("pieges"))
        {
            return List.of();
        }
        final List<Trap> traps = new ArrayList<>();
        final Set<String> ids = new HashSet<>();
        final Set<BlockPos> consoles = new HashSet<>();
        for (final JsonObject json : gimmick.objects("pieges"))
        {
            final String id = text(json, "id", "pieges");
            final String where = "piège « " + id + " »";
            if (!ids.add(id))
            {
                throw new IllegalArgumentException("deux pièges « " + id + " »");
            }
            final String word = text(json, "type", where).toLowerCase(Locale.ROOT);
            final Type type = Type.of(word);
            if (type == null)
            {
                throw new IllegalArgumentException(where + " : type inconnu " + word + " (attendu : trappe, marteaux, flechettes, gaz, ressort)");
            }
            final JsonElement consoleList = json.get("consoles");
            if (consoleList == null || !consoleList.isJsonArray() || consoleList.getAsJsonArray().isEmpty())
            {
                throw new IllegalArgumentException(where + " : « consoles » doit être une liste d'au moins une position");
            }
            final List<BlockPos> positions = new ArrayList<>();
            for (final JsonElement element : consoleList.getAsJsonArray())
            {
                final BlockPos pos = ArenaLayout.pos(element, where + ".consoles");
                if (!consoles.add(pos))
                {
                    throw new IllegalArgumentException(where + " : la console " + pos.toShortString() + " sert déjà à un autre piège");
                }
                positions.add(pos);
            }
            if (!json.has("volume"))
            {
                throw new IllegalArgumentException(where + " : champ « volume » manquant");
            }
            final BoundingBox volume = ArenaLayout.box(json.get("volume"), where + ".volume");
            BoundingBox floor = null;
            if (type == Type.TRAPPE)
            {
                floor = json.has("plancher") ? ArenaLayout.box(json.get("plancher"), where + ".plancher")
                  : new BoundingBox(volume.minX(), volume.minY(), volume.minZ(), volume.maxX(), volume.minY(), volume.maxZ());
                if (floor.getXSpan() * floor.getYSpan() * floor.getZSpan() > 4096)
                {
                    throw new IllegalArgumentException(where + " : « plancher » de plus de 4096 blocs");
                }
            }
            final int ticks = json.has("secondes") ? (int) Math.round(number(json, "secondes", where) * 20) : type.effectTicks;
            if (ticks < 1 || ticks > 20 * 60)
            {
                throw new IllegalArgumentException(where + " : « secondes » hors de 0,05 à 60");
            }
            final float damage = json.has("degats") ? (float) number(json, "degats", where) : type.damage;
            final double force = json.has("force") ? number(json, "force", where) : type.force;
            traps.add(new Trap(id, type, List.copyOf(positions), volume, floor, ticks, damage, force, json.has("degats")));
        }
        return List.copyOf(traps);
    }

    private static String text(final JsonObject json, final String field, final String where)
    {
        final JsonElement element = json.get(field);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
        {
            throw new IllegalArgumentException(where + " : « " + field + " » doit être un texte");
        }
        return element.getAsString();
    }

    private static double number(final JsonObject json, final String field, final String where)
    {
        final JsonElement element = json.get(field);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
        {
            throw new IllegalArgumentException(where + " : « " + field + " » doit être un nombre");
        }
        return element.getAsDouble();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Pulling

    private static String key(final String arena, final Trap trap)
    {
        return arena + "/" + trap.id();
    }

    /** A player's right click on a console: fires its trap if it may, and tells them why not otherwise. */
    public static Pull pull(final ServerPlayer player, final BlockPos console)
    {
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        if (arena == null || !ArenaTargets.isPresent(player, arena))
        {
            return Pull.NOT_PLAYING;
        }
        final Trap trap = trapAt(ArenaLayouts.get(arena), console);
        if (trap == null)
        {
            return Pull.NO_TRAP;
        }
        final Pull result = fire(player.serverLevel(), arena, trap, player, false);
        final int now = player.server.getTickCount();
        switch (result)
        {
            case FIRED -> player.displayClientMessage(Component.translatable("interregne.arena.trap.fired").append(" : ")
              .append(Component.translatable("interregne.arena.trap." + trap.type().id)).withStyle(ChatFormatting.RED), true);
            case COOLDOWN, BUSY ->
            {
                final Pending pending = RECHARGING.get(key(arena.id(), trap));
                final int seconds = pending == null ? 1 : Math.max(1, (pending.readyAt() - now + 19) / 20);
                player.displayClientMessage(Component.translatable("interregne.arena.trap.cooldown", seconds).withStyle(ChatFormatting.GRAY), true);
            }
            default ->
            {
            }
        }
        return result;
    }

    /**
     * Fires a trap of the open arena.
     *
     * @param puller         who gets the credit and whose side the hurting traps spare; null for nobody (a dev command
     *                       typed out of a game: then they hurt everyone, and credit nobody)
     * @param ignoreCooldown a dev command: fires even while recharging (never while it runs)
     */
    public static Pull fire(final ServerLevel level, final ArenaDefinition arena, final Trap trap, @Nullable final ServerPlayer puller,
      final boolean ignoreCooldown)
    {
        if (!ArenaIncognito.is(puller))
        {
            return fire(level, arena, trap, puller, ignoreCooldown, FireOptions.NONE);
        }
        if (!inVolume(level, arena, trap).isEmpty())
        {
            puller.displayClientMessage(Component.literal("Un joueur est dessus : attends qu'il s'écarte.").withStyle(ChatFormatting.RED), true);
            return Pull.OCCUPIED;
        }
        // The trap works and touches nobody; its noise is the arena's, everyone hears it
        final FireOptions harmless = new FireOptions(ArenaIncognito.EVERYONE, null, PiegeGimmick.rescue(level, List.of(trap), null, trap.centre()), false);
        final Pull[] result = new Pull[1];
        ArenaIncognito.aloud(() -> result[0] = fire(level, arena, trap, puller, ignoreCooldown, harmless));
        return result[0];
    }

    /** {@link #fire(ServerLevel, ArenaDefinition, Trap, ServerPlayer, boolean)} with its options (the Noyau's Surcharge). */
    public static Pull fire(final ServerLevel level, final ArenaDefinition arena, final Trap trap, @Nullable final ServerPlayer puller,
      final boolean ignoreCooldown, final FireOptions options)
    {
        final String key = key(arena.id(), trap);
        final Running current = RUNNING.get(key);
        if (current != null)
        {
            if (!options.force())
            {
                return Pull.BUSY;
            }
            finish(level, current);
            RUNNING.remove(key);
        }
        final int now = level.getServer().getTickCount();
        final Pending pending = RECHARGING.get(key);
        if (!ignoreCooldown && !options.force() && pending != null && now < pending.readyAt() && (puller == null || !hasKey(puller)))
        {
            return Pull.COOLDOWN;
        }
        final int signal = Config.ARENA_TRAP_SIGNAL_TICKS.get();
        final int cooldown = Config.ARENA_TRAP_COOLDOWN_SECONDS.get() * 20;
        final Running run = new Running(arena.id(), trap, puller, signal, now, tuning(arena), options);
        RUNNING.put(key, run);
        RECHARGING.put(key, new Pending(arena.id(), trap, now + Math.max(cooldown, signal + trap.effectTicks())));
        setConsoles(level, trap, false);
        InterregneMod.LOGGER.info("Arène {} : piège {} tiré par {}", arena.id(), trap.id(), puller == null ? "personne" : puller.getGameProfile().getName());

        for (final BlockPos console : trap.consoles())
        {
            level.playSound(null, console, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1.0F, 0.6F);
        }
        final Vec3 centre = trap.centre();
        level.playSound(null, centre.x, centre.y, centre.z, SIGNAL, SoundSource.BLOCKS, 2.0F, 1.0F);
        fx(level, trap, "signal", SIGNAL_COLOR, Math.max(1, signal));
        if (signal == 0)
        {
            begin(level, arena, run, now);
        }
        else
        {
            signalParticles(level, trap);
        }
        return Pull.FIRED;
    }

    /** The scientist's key: this player's pulls skip the recharge for {@code ticks}. To go with its last callers. */
    @Deprecated(forRemoval = true)
    public static void grantKey(final ServerPlayer player, final int ticks)
    {
        KEYS.put(player.getUUID(), player.server.getTickCount() + ticks);
        player.displayClientMessage(Component.translatable("interregne.arena.trap.key").withStyle(ChatFormatting.GOLD), true);
    }

    @Deprecated(forRemoval = true)
    public static boolean hasKey(final ServerPlayer player)
    {
        final Integer until = KEYS.get(player.getUUID());
        return until != null && player.server.getTickCount() < until;
    }

    /** Whether the trap's signal or effect runs now. */
    public static boolean running(final ArenaDefinition arena, final Trap trap)
    {
        return RUNNING.containsKey(key(arena.id(), trap));
    }

    /** Whether a pull now would be refused for the recharge (a key aside). */
    public static boolean recharging(final ServerLevel level, final ArenaDefinition arena, final Trap trap)
    {
        final Pending pending = RECHARGING.get(key(arena.id(), trap));
        return pending != null && level.getServer().getTickCount() < pending.readyAt();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Running

    /** Every server tick. */
    static void tick(final MinecraftServer server)
    {
        final int now = server.getTickCount();
        IMMUNE.values().removeIf(until -> until <= now);
        if (!LAUNCHED.isEmpty())
        {
            landings(server, now);
        }
        if (RUNNING.isEmpty() && RECHARGING.isEmpty())
        {
            return;
        }
        final String open = ArenaRuntime.open();
        for (final Iterator<Running> it = RUNNING.values().iterator(); it.hasNext(); )
        {
            final Running run = it.next();
            final ArenaDefinition arena = Arenas.get(run.arena);
            final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
            if (level == null || !run.arena.equals(open))
            {
                if (level != null)
                {
                    finish(level, run);
                }
                it.remove();
                continue;
            }
            try
            {
                if (step(level, arena, run, now))
                {
                    it.remove();
                }
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : piège {} en échec", run.arena, run.trap.id(), e);
                finish(level, run);
                it.remove();
            }
        }
        for (final Iterator<Map.Entry<String, Pending>> it = RECHARGING.entrySet().iterator(); it.hasNext(); )
        {
            final Map.Entry<String, Pending> entry = it.next();
            final Pending pending = entry.getValue();
            if (now < pending.readyAt() || RUNNING.containsKey(entry.getKey()))
            {
                continue;
            }
            final ArenaDefinition arena = Arenas.get(pending.arena());
            final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
            if (level != null)
            {
                setConsoles(level, pending.trap(), true);
                final Vec3 at = Vec3.atCenterOf(pending.trap().consoles().getFirst());
                level.playSound(null, at.x, at.y, at.z, ArenaSounds.TRAP_READY, SoundSource.BLOCKS, 0.8F, 1F);
            }
            it.remove();
        }
        KEYS.values().removeIf(until -> until <= now);
    }

    /** The springs' throws: a head against a ceiling on the way up, or the landing, hurts once. */
    private static void landings(final MinecraftServer server, final int now)
    {
        final String open = ArenaRuntime.open();
        for (final Iterator<Map.Entry<UUID, Launch>> it = LAUNCHED.entrySet().iterator(); it.hasNext(); )
        {
            final Map.Entry<UUID, Launch> entry = it.next();
            final Launch launch = entry.getValue();
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !launch.arena.equals(open) || now - launch.start > LANDING_WINDOW || ArenaDeath.isDead(player) || trapImmune(player))
            {
                it.remove();
                continue;
            }
            if (now <= launch.start)
            {
                continue;
            }
            final double y = player.getY();
            final double dy = y - launch.lastY;
            final ServerLevel level = player.serverLevel();
            if (launch.ceiling > 0 && launch.lastDy > 0.15 && dy <= 0.02
              && !level.noCollision(player, player.getBoundingBox().move(0, 0.2, 0)))
            {
                impact(level, launch, player, launch.ceiling, player.getY() + player.getBbHeight());
                it.remove();
                continue;
            }
            if (launch.airborne && dy <= 0 && (player.onGround() || player.isInWater()))
            {
                if (launch.landing > 0)
                {
                    impact(level, launch, player, launch.landing, player.getY());
                }
                it.remove();
                continue;
            }
            if (dy > 0.05 || !player.onGround())
            {
                launch.airborne = true;
            }
            launch.lastDy = dy;
            launch.lastY = y;
        }
    }

    private static void impact(final ServerLevel level, final Launch launch, final ServerPlayer victim, final float amount, final double atY)
    {
        if (launch.puller != null)
        {
            final ServerPlayer puller = level.getServer().getPlayerList().getPlayer(launch.puller);
            if (puller != null && ArenaCamps.hasSession(puller))
            {
                ArenaKillCredit.hit(victim, puller);
                TRAP_HITS.put(victim.getUUID(), new TrapHit(launch.puller, level.getServer().getTickCount()));
            }
        }
        level.sendParticles(ParticleTypes.CRIT, victim.getX(), atY, victim.getZ(), 20, 0.4, 0.1, 0.4, 0.3);
        level.playSound(null, victim.getX(), atY, victim.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.0F, 0.7F);
        hurt(level, launch.puller, victim, amount);
    }

    /** @return whether the trap is done */
    private static boolean step(final ServerLevel level, final ArenaDefinition arena, final Running run, final int now)
    {
        if (run.phase == Phase.SIGNAL)
        {
            final int elapsed = now - run.start;
            if (elapsed >= run.signalTicks)
            {
                begin(level, arena, run, now);
                return false;
            }
            if (elapsed % 4 == 0)
            {
                signalParticles(level, run.trap);
            }
            return false;
        }
        final int t = now - run.start;
        if (t == 0)
        {
            return false;
        }
        credit(level, arena, run, now);
        effect(level, arena, run, t);
        if (t >= run.trap.effectTicks())
        {
            if (run.trap.type() == Type.TRAPPE)
            {
                rescue(level, arena, run, true);
            }
            finish(level, run);
            return true;
        }
        return false;
    }

    /** The signal is over: the effect starts. */
    private static void begin(final ServerLevel level, final ArenaDefinition arena, final Running run, final int now)
    {
        run.phase = Phase.ACTIVE;
        run.start = now;
        final Trap trap = run.trap;
        final Vec3 centre = trap.centre();
        level.playSound(null, centre.x, centre.y, centre.z, trap.type().sound(), SoundSource.BLOCKS, 2.0F, 1.0F);
        fx(level, trap, "actif", trap.type().color, trap.effectTicks());
        credit(level, arena, run, now);
        switch (trap.type())
        {
            case TRAPPE -> openFloor(level, run);
            case RESSORT -> launch(level, arena, run, now);
            case MARTEAUX ->
            {
                final HammerHandler handler = hammers(arena);
                if (handler != null)
                {
                    handler.slam(level, arena, trap, run.puller == null ? null : level.getServer().getPlayerList().getPlayer(run.puller), run.options);
                }
            }
            default ->
            {
            }
        }
        effect(level, arena, run, 0);
    }

    @Nullable
    private static HammerHandler hammers(final ArenaDefinition arena)
    {
        final String type = gimmickType(arena);
        return type == null ? null : HAMMERS.get(type);
    }

    /** The effect at its tick {@code t} (0 when it starts). */
    private static void effect(final ServerLevel level, final ArenaDefinition arena, final Running run, final int t)
    {
        final Trap trap = run.trap;
        switch (trap.type())
        {
            case MARTEAUX ->
            {
                if (t % 6 == 0 && t / 6 < 3 && hammers(arena) == null)
                {
                    strike(level, arena, run, t / 6);
                }
            }
            case TRAPPE -> rescue(level, arena, run, false);
            case FLECHETTES ->
            {
                if (t % 10 == 0 && t / 10 < 3)
                {
                    volley(level, arena, run);
                }
            }
            case GAZ ->
            {
                if (t % 5 == 0)
                {
                    final AABB box = trap.aabb();
                    final Vec3 c = box.getCenter();
                    level.sendParticles(GREEN, c.x, c.y, c.z, 40, box.getXsize() / 3, box.getYsize() / 3, box.getZsize() / 3, 0);
                }
                if (t % 10 == 0)
                {
                    final int poison = run.tuning.gasPoison();
                    final float damage = run.tuning.gasDamage();
                    for (final ServerPlayer victim : inVolume(level, arena, trap))
                    {
                        if (enemy(run, victim))
                        {
                            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                            victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0));
                            if (poison >= 0)
                            {
                                victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, poison));
                            }
                            hurt(level, run.puller, victim, damage);
                        }
                    }
                }
            }
            default ->
            {
            }
        }
    }

    /** Hammer {@code index} of 3, along the volume's long side: its third of the volume. */
    private static void strike(final ServerLevel level, final ArenaDefinition arena, final Running run, final int index)
    {
        final Trap trap = run.trap;
        final AABB box = trap.aabb();
        final boolean alongX = box.getXsize() >= box.getZsize();
        final double length = (alongX ? box.getXsize() : box.getZsize()) / 3;
        final AABB segment = alongX ? new AABB(box.minX + index * length, box.minY, box.minZ, box.minX + (index + 1) * length, box.maxY, box.maxZ)
          : new AABB(box.minX, box.minY, box.minZ + index * length, box.maxX, box.maxY, box.minZ + (index + 1) * length);
        final Vec3 c = segment.getCenter();
        level.playSound(null, c.x, c.y, c.z, trap.type().sound(), SoundSource.BLOCKS, 1.6F, 0.8F + index * 0.15F);
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, segment.minY + 1, c.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.CRIT, c.x, segment.minY + 1, c.z, 25, segment.getXsize() / 3, 0.5, segment.getZsize() / 3, 0.4);
        for (final ServerPlayer victim : inVolume(level, arena, trap))
        {
            if (!segment.intersects(victim.getBoundingBox()) || !enemy(run, victim) || !run.struck.add(victim.getUUID()))
            {
                continue;
            }
            if (hurt(level, run.puller, victim, damageOf(run)))
            {
                // Sideways, away from the hammers' line
                final double side = alongX ? Math.signum(victim.getZ() - box.getCenter().z) : Math.signum(victim.getX() - box.getCenter().x);
                final double push = (side == 0 ? 1 : side) * trap.force();
                victim.push(alongX ? 0 : push, 0.35, alongX ? push : 0);
                victim.hurtMarked = true;
            }
        }
    }

    private static void volley(final ServerLevel level, final ArenaDefinition arena, final Running run)
    {
        final Trap trap = run.trap;
        final AABB box = trap.aabb();
        final boolean alongX = box.getXsize() >= box.getZsize();
        final Vec3 c = box.getCenter();
        level.playSound(null, c.x, c.y, c.z, trap.type().sound(), SoundSource.BLOCKS, 1.6F, 1.0F);
        // Streaks from one end to the other, three lanes at body height
        for (int lane = -1; lane <= 1; lane++)
        {
            final double x = alongX ? box.minX : c.x + lane * box.getXsize() / 4;
            final double z = alongX ? c.z + lane * box.getZsize() / 4 : box.minZ;
            for (int i = 0; i < 6; i++)
            {
                level.sendParticles(ParticleTypes.CRIT, x, box.minY + 1.4, z, 0, alongX ? 1 : 0, 0, alongX ? 0 : 1, 1.6 + i * 0.25);
            }
        }
        for (final ServerPlayer victim : inVolume(level, arena, trap))
        {
            if (enemy(run, victim))
            {
                hurt(level, run.puller, victim, damageOf(run));
            }
        }
    }

    private static void launch(final ServerLevel level, final ArenaDefinition arena, final Running run, final int now)
    {
        final Trap trap = run.trap;
        final float ceiling = run.tuning.ceilingDamage();
        final float landing = run.tuning.landingDamage();
        for (final ServerPlayer player : inVolume(level, arena, trap))
        {
            if (sheltered(run, player))
            {
                continue;
            }
            if ((ceiling > 0 || landing > 0) && enemy(run, player))
            {
                LAUNCHED.put(player.getUUID(), new Launch(run.arena, run.puller, ceiling, landing, now, player.getY()));
            }
            final Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, trap.force(), motion.z);
            player.hurtMarked = true;
            level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 12, 0.4, 0.05, 0.4, 0.05);
        }
    }

    private static void openFloor(final ServerLevel level, final Running run)
    {
        final BoundingBox floor = run.trap.floor();
        if (floor == null)
        {
            return;
        }
        final Predicate<BlockPos> keep = run.options.keepFloor();
        int particles = 0;
        for (final BlockPos pos : BlockPos.betweenClosed(floor.minX(), floor.minY(), floor.minZ(), floor.maxX(), floor.maxY(), floor.maxZ()))
        {
            if (!level.isLoaded(pos) || keep != null && keep.test(pos))
            {
                continue;
            }
            final BlockState state = level.getBlockState(pos);
            if (state.isAir())
            {
                continue;
            }
            final BlockPos at = pos.immutable();
            run.opened.put(at, state);
            if (particles++ < 64)
            {
                level.levelEvent(2001, at, Block.getId(state));
            }
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * A spared or immune player who fell through the open floor anyway goes to the run's rescue.
     *
     * @param closing the floor comes back at this tick: whoever is still going through it is caught too
     */
    private static void rescue(final ServerLevel level, final ArenaDefinition arena, final Running run, final boolean closing)
    {
        final BoundingBox floor = run.trap.floor();
        if (floor == null || run.opened.isEmpty())
        {
            return;
        }
        final AABB below = new AABB(floor.minX(), floor.minY() - 64, floor.minZ(), floor.maxX() + 1,
          closing ? floor.maxY() + 0.99 : floor.minY() - 1, floor.maxZ() + 1);
        final AABB over = new AABB(floor.minX(), floor.minY(), floor.minZ(), floor.maxX() + 1, floor.maxY() + 1 + OVER_TRAPDOOR, floor.maxZ() + 1);
        for (final ServerPlayer player : ArenaTargets.fighters(level, arena))
        {
            if (player.level() != level)
            {
                continue;
            }
            if (over.contains(player.position()))
            {
                run.above.add(player.getUUID());
            }
            if (run.above.contains(player.getUUID()) && below.contains(player.position()) && sheltered(run, player))
            {
                if (run.rescue == null)
                {
                    run.rescue = run.options.rescue() != null ? run.options.rescue() : PiegeGimmick.rescue(level, List.of(run.trap), null, run.trap.centre());
                }
                run.rescue.accept(player);
            }
        }
    }

    /** The effect is over (or cut short): the trapdoor's floor back, where nothing else stands now. */
    private static void finish(final ServerLevel level, final Running run)
    {
        if (run.opened.isEmpty())
        {
            return;
        }
        for (final Map.Entry<BlockPos, BlockState> entry : run.opened.entrySet())
        {
            if (level.isLoaded(entry.getKey()) && level.getBlockState(entry.getKey()).isAir())
            {
                level.setBlock(entry.getKey(), entry.getValue(), Block.UPDATE_CLIENTS);
            }
        }
        final Vec3 c = run.trap.centre();
        level.playSound(null, c.x, c.y, c.z, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1.2F, 0.7F);
        run.opened.clear();
    }

    /** Trap damage has no author: the credit given just before is what makes the kill the puller's. */
    private static boolean hurt(final ServerLevel level, @Nullable final UUID pullerId, final ServerPlayer victim, final float amount)
    {
        if (amount <= 0)
        {
            return false;
        }
        victim.invulnerableTime = 0;
        final float before = victim.getHealth();
        final boolean hurt = victim.hurt(level.damageSources().generic(), amount);
        if (hurt && pullerId != null)
        {
            final ServerPlayer puller = level.getServer().getPlayerList().getPlayer(pullerId);
            if (puller != null && ArenaCamps.hasSession(puller))
            {
                final boolean killed = ArenaDeath.isDead(victim) || victim.isDeadOrDying();
                PacketDistributor.sendToPlayer(puller, new ArenaHitPayload(killed ? ArenaHitPayload.Kind.KILL : ArenaHitPayload.Kind.NORMAL,
                  Math.max(0, before - victim.getHealth())));
            }
        }
        return hurt;
    }

    /** Every enemy of the puller in the volume gets the hit from the puller, for the 10 s rule. */
    private static void credit(final ServerLevel level, final ArenaDefinition arena, final Running run, final int now)
    {
        if (run.puller == null)
        {
            return;
        }
        final ServerPlayer puller = level.getServer().getPlayerList().getPlayer(run.puller);
        if (puller == null || !ArenaCamps.hasSession(puller))
        {
            return;
        }
        for (final ServerPlayer victim : inVolume(level, arena, run.trap))
        {
            if (enemy(run, victim))
            {
                ArenaKillCredit.hit(victim, puller);
                TRAP_HITS.put(victim.getUUID(), new TrapHit(run.puller, now));
            }
        }
    }

    /** Out of this run's reach whatever the trap: spared by its options, or immune (the Noyau's side). */
    private static boolean sheltered(final Running run, final ServerPlayer player)
    {
        return run.options.spared().contains(player.getUUID()) || trapImmune(player);
    }

    /** Not the puller, nor of the puller's colony, nor sheltered; everyone else is, for a trap nobody pulled. */
    private static boolean enemy(final Running run, final ServerPlayer victim)
    {
        if (sheltered(run, victim))
        {
            return false;
        }
        if (run.puller == null)
        {
            return true;
        }
        if (victim.getUUID().equals(run.puller))
        {
            return false;
        }
        return run.pullerColony == null || !run.pullerColony.equals(ArenaCamps.colonyOf(victim));
    }

    /** The fighters of the arena ({@link ArenaTargets}) whose body is in the volume. */
    private static List<ServerPlayer> inVolume(final ServerLevel level, final ArenaDefinition arena, final Trap trap)
    {
        final AABB box = trap.aabb();
        final List<ServerPlayer> list = new ArrayList<>();
        for (final ServerPlayer player : ArenaTargets.fighters(level, arena))
        {
            if (player.level() == level && box.intersects(player.getBoundingBox()))
            {
                list.add(player);
            }
        }
        return list;
    }

    private static void setConsoles(final ServerLevel level, final Trap trap, final boolean ready)
    {
        for (final BlockPos pos : trap.consoles())
        {
            if (!level.isLoaded(pos))
            {
                continue;
            }
            final BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof ArenaConsoleBlock && state.getValue(ArenaConsoleBlock.READY) != ready)
            {
                level.setBlock(pos, state.setValue(ArenaConsoleBlock.READY, ready), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void fx(final ServerLevel level, final Trap trap, final String kind, final int color, final int ticks)
    {
        final AABB box = trap.aabb();
        PacketDistributor.sendToPlayersInDimension(level, new ArenaFxPayload(CHANNEL, kind,
          List.of(new Vec3(box.minX, box.minY, box.minZ), new Vec3(box.maxX, box.maxY, box.maxZ)), color, ticks, 1.0F));
    }

    /** Red dust along the volume's edges at the floor and at the top. */
    private static void signalParticles(final ServerLevel level, final Trap trap)
    {
        final AABB box = trap.aabb();
        for (final double y : new double[] {box.minY + 1.05, box.maxY})
        {
            for (double x = box.minX; x <= box.maxX; x += 1)
            {
                level.sendParticles(RED, x, y, box.minZ, 1, 0, 0, 0, 0);
                level.sendParticles(RED, x, y, box.maxZ, 1, 0, 0, 0, 0);
            }
            for (double z = box.minZ; z <= box.maxZ; z += 1)
            {
                level.sendParticles(RED, box.minX, y, z, 1, 0, 0, 0, 0);
                level.sendParticles(RED, box.maxX, y, z, 1, 0, 0, 0, 0);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hooks

    /** At each arena death: a kill the puller got from a trap goes to the feed as {@code TRAP_KILL} too. */
    static void onDeath(final LivingEntity dead, @Nullable final ServerPlayer killer, @Nullable final ArenaScore.Result result)
    {
        // A trap hits players only: the training dummy has no trap kill of its own
        if (!(dead instanceof ServerPlayer victim))
        {
            return;
        }
        final TrapHit hit = TRAP_HITS.remove(victim.getUUID());
        if (killer == null || hit == null || !hit.puller().equals(killer.getUUID())
          || victim.server.getTickCount() - hit.tick() >= Config.ARENA_KILL_CREDIT_SECONDS.get() * 20)
        {
            return;
        }
        final Integer killerColony = ArenaCamps.colonyOf(killer);
        final Integer victimColony = ArenaCamps.colonyOf(victim);
        PacketDistributor.sendToPlayersInDimension(victim.serverLevel(), new ArenaEventPayload(ArenaEventPayload.Kind.TRAP_KILL, killer.getUUID(),
          killer.getGameProfile().getName(), killerColony == null ? -1 : killerColony, victim.getUUID(), victim.getGameProfile().getName(),
          victimColony == null ? -1 : victimColony, ArenaScoring.streak(killer), 0, false, result != null && result.paid()));
    }

    static void onExit(final ServerPlayer player)
    {
        final UUID id = player.getUUID();
        KEYS.remove(id);
        IMMUNE.remove(id);
        LAUNCHED.remove(id);
        TRAP_HITS.remove(id);
        TRAP_HITS.values().removeIf(hit -> hit.puller().equals(id));
    }

    /** At the opening and as a fixture: the consoles of the traps at rest show green. */
    static void restConsoles(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final Trap trap : traps(ArenaLayouts.get(arena)))
        {
            final String key = key(arena.id(), trap);
            if (!RUNNING.containsKey(key) && !RECHARGING.containsKey(key))
            {
                setConsoles(level, trap, true);
            }
        }
    }

    /** The arena closes: trapdoors shut, consoles green, nothing left running. */
    static void onClosed(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final Iterator<Running> it = RUNNING.values().iterator(); it.hasNext(); )
        {
            final Running run = it.next();
            if (run.arena.equals(arena.id()))
            {
                finish(level, run);
                it.remove();
            }
        }
        RECHARGING.values().removeIf(pending -> {
            if (!pending.arena().equals(arena.id()))
            {
                return false;
            }
            setConsoles(level, pending.trap(), true);
            return true;
        });
        KEYS.clear();
        IMMUNE.clear();
        LAUNCHED.clear();
        TRAP_HITS.clear();
    }

    /** Before the levels are saved: no trapdoor stays open in the save. */
    static void stopping(final MinecraftServer server)
    {
        for (final Running run : RUNNING.values())
        {
            final ArenaDefinition arena = Arenas.get(run.arena);
            final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
            if (level != null)
            {
                finish(level, run);
            }
        }
        RUNNING.clear();
        RECHARGING.clear();
        KEYS.clear();
        IMMUNE.clear();
        LAUNCHED.clear();
        TRAP_HITS.clear();
    }

    /** For the GameTests: everything put back and forgotten. */
    public static void reset(final MinecraftServer server)
    {
        stopping(server);
        synchronized (ArenaTraps.class)
        {
            cachedLayout = null;
            cachedTraps = List.of();
        }
    }
}
