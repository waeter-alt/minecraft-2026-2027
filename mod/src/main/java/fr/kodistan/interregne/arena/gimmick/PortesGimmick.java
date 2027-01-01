package fr.kodistan.interregne.arena.gimmick;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaEquipment;
import fr.kodistan.interregne.arena.ArenaLaunch;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaStreakRewards;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The gimmick of Les Portes (type {@code portes}, mod/docs/arenes-gameplay.md, 4.5): never lose one's speed.
 * <ul>
 *   <li><b>Standing rule, speed kept.</b> The 16 portals of the build ({@code gimmick.portails}, two of each colour) are
 *   Java now, no command block: whoever goes through one comes out in front of its twin, facing away from it, with the
 *   speed they had, turned along the way out, plus {@code portes.boost}, at most {@code portes.maxSpeed} a tick (never
 *   less than {@link #MIN_EXIT_SPEED}: a walk through still shoots out). The speed is set after the teleport (which sets
 *   the client's to zero), and the landing is cushioned. Arrows and other projectiles go through too. A pass is noticed
 *   along the segment of the tick, so a fast player never skips the opening.</li>
 *   <li><b>Event, the Scrambling</b> ({@code brouillage}): for {@code portes.scrambleDuration} s the portals lead
 *   elsewhere (a permutation where none leads to itself nor to its usual way out), their frames flicker through random
 *   colours. Everything is put back at the end.</li>
 *   <li><b>Objective, the Porte dorée</b> (objective {@code porte_doree} of type {@code porte}, run by
 *   {@link ArenaObjectives}, reopening {@code portes.goldenDoorSeconds} s after it closed): its frame lights up where it
 *   is open; the first one through is thrown high above the crossroads (cushioned), with full ammunition and Speed 8 s.
 *   No rare item.</li>
 * </ul>
 * The frames it changes are put back at the opening and at the closing (also at the server stop).
 */
public final class PortesGimmick implements ArenaGimmick
{
    public static final PortesGimmick INSTANCE = new PortesGimmick();

    public static final String TYPE = "portes";
    /** The channel of its {@link ArenaFxPayload}s ({@code passage}, {@code brouillage}, {@code gerbe}), drawn by PortesFx. */
    public static final String CHANNEL = "portes";
    public static final String SCRAMBLE = "brouillage";
    public static final String DOOR = "porte_doree";

    public static final SoundEvent PASS_SOUND = ArenaSounds.of("arene.portes.passage");
    public static final SoundEvent SCRAMBLE_SOUND = ArenaSounds.of("arene.portes.brouillage");

    /** Out of a portal, never slower than this (blocks a tick): a walk through still throws out. */
    public static final double MIN_EXIT_SPEED = 0.35;
    /** The upward speed given at the exit, at least: the feet clear the lip of the floor. */
    public static final double EXIT_LIFT = 0.12;
    /** An upward speed kept through a portal, at most (a jump into it). */
    public static final double MAX_LIFT = 0.8;
    /** A step longer than this in one tick is a teleport (death, respawn, another portal), never a pass. */
    public static final double MAX_STEP = 5;
    /** The portal one came out of, and the one one went into, do nothing for this long to the same entity. */
    public static final int COOLDOWN_TICKS = 20;
    /** The coloured trail behind someone who just went through. */
    public static final int TRAIL_TICKS = 40;
    /** The frames flicker to new colours this often during a Scrambling. */
    public static final int FLICKER_TICKS = 10;
    public static final int GOLDEN_HASTE_TICKS = 8 * 20;
    public static final int GOLD = 0xFFC830;
    /** The apex of the golden jump when the file gives none. */
    public static final double GOLDEN_APEX = 14;

    public static final Map<String, Integer> COLOURS = Map.of(
      "red", 0xFF1A1A, "orange", 0xFF8C0D, "yellow", 0xFFE61A, "lime", 0x66FF1A,
      "cyan", 0x1AE6E6, "blue", 0x264DFF, "purple", 0xA626FF, "pink", 0xFF73BF);
    private static final List<String> COLOUR_NAMES = List.of("red", "orange", "yellow", "lime", "cyan", "blue", "purple", "pink");

    /**
     * A portal of the build.
     *
     * @param entry   the opening (2 wide, 3 high), whole blocks
     * @param arrival where one comes out when going in here: in front of the twin, feet
     * @param yaw     facing out of the twin there
     * @param frame   the concrete blocks of its frame, in its colour
     */
    public record Portal(int index, String colour, String place, AABB entry, Vec3 arrival, float yaw, List<BlockPos> frame)
    {
        public int rgb()
        {
            return COLOURS.getOrDefault(colour, 0xFFFFFF);
        }

        public Vec3 centre()
        {
            return entry.getCenter();
        }

        /** Whether a point going from {@code from} to {@code to} in a tick went through the opening (a body's width around it). */
        public boolean crossed(final Vec3 from, final Vec3 to)
        {
            final AABB box = entry.inflate(0.3, 0, 0.3).expandTowards(0, -0.5, 0);
            return box.contains(to) || box.clip(from, to).isPresent();
        }
    }

    /** A place of the golden door: where the first one through is thrown ({@code saut}), the frame that lights up. */
    public record GoldenDoor(BlockPos pos, BlockPos landing, List<BlockPos> frame)
    {
    }

    /**
     * What the file gives, read once per layout.
     *
     * @param twin for each portal, the index of the other one of its colour
     */
    public record Data(List<Portal> portals, int[] twin, List<GoldenDoor> doors, double apex)
    {
        /** Where one comes out when going in at {@code index} and leaving by portal {@code out}: in front of {@code out}. */
        public Vec3 exitPoint(final int out)
        {
            return portals.get(twin[out]).arrival();
        }

        public float exitYaw(final int out)
        {
            return portals.get(twin[out]).yaw();
        }
    }

    private record Pass(int tick, int in, int out)
    {
    }

    private record Trail(int until, int rgb)
    {
    }

    private final Random random = new Random();
    @Nullable
    private volatile ArenaLayout.Gimmick parsedFrom;
    @Nullable
    private volatile Data parsed;
    /** During a Scrambling, where each portal leads; null otherwise. */
    @Nullable
    private volatile int[] scrambled;
    private final Map<UUID, Vec3> lastPos = new ConcurrentHashMap<>();
    private final Map<UUID, Pass> passes = new ConcurrentHashMap<>();
    private final Map<UUID, Trail> trails = new ConcurrentHashMap<>();
    /** The place the golden frames show open, -1 for none, -2 before the first look. */
    private volatile int shownDoor = -2;

    private PortesGimmick()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Reading the file

    @Override
    public void validate(final ArenaLayout.Gimmick data)
    {
        parse(data);
    }

    /** The data of a layout, null when it has no gimmick of this type. Read once, kept while the layout is the same. */
    @Nullable
    public Data data(final ArenaLayout layout)
    {
        final ArenaLayout.Gimmick gimmick = layout.gimmick();
        if (gimmick == null || !TYPE.equals(gimmick.type()))
        {
            return null;
        }
        if (gimmick != parsedFrom)
        {
            parsed = parse(gimmick);
            parsedFrom = gimmick;
        }
        return parsed;
    }

    /** Reads {@code portails}, {@code portesDorees} and {@code apogeePorte}; throws naming the faulty field. */
    public static Data parse(final ArenaLayout.Gimmick gimmick)
    {
        final List<Portal> portals = new ArrayList<>();
        final List<JsonObject> entries = gimmick.has("portails") ? gimmick.objects("portails") : List.of();
        for (int i = 0; i < entries.size(); i++)
        {
            final JsonObject e = entries.get(i);
            final String where = "gimmick.portails[" + i + "]";
            final String colour = text(e, "couleur", where).toLowerCase(Locale.ROOT);
            final BlockPos from = pos(field(e, "de", where), where + ".de");
            final BlockPos to = pos(field(e, "a", where), where + ".a");
            final AABB entry = new AABB(Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()), Math.min(from.getZ(), to.getZ()),
              Math.max(from.getX(), to.getX()) + 1, Math.max(from.getY(), to.getY()) + 1, Math.max(from.getZ(), to.getZ()) + 1);
            final Vec3 arrival = vec(field(e, "arrivee", where), where + ".arrivee");
            final float yaw = (float) number(e, "angle", where);
            final List<BlockPos> frame = new ArrayList<>();
            if (e.has("cadre"))
            {
                for (final JsonElement p : array(e, "cadre", where))
                {
                    frame.add(pos(p, where + ".cadre"));
                }
            }
            final String place = e.has("lieu") ? e.get("lieu").getAsString() : colour;
            portals.add(new Portal(i, colour, place, entry, arrival, yaw, List.copyOf(frame)));
        }
        final int[] twin = new int[portals.size()];
        for (int i = 0; i < portals.size(); i++)
        {
            twin[i] = -1;
            for (int j = 0; j < portals.size(); j++)
            {
                if (j != i && portals.get(j).colour().equals(portals.get(i).colour()))
                {
                    if (twin[i] >= 0)
                    {
                        throw new IllegalArgumentException("« gimmick.portails » : plus de deux portails " + portals.get(i).colour());
                    }
                    twin[i] = j;
                }
            }
            if (twin[i] < 0)
            {
                throw new IllegalArgumentException("« gimmick.portails » : le portail " + portals.get(i).colour() + " n'a pas de jumeau");
            }
        }
        final List<GoldenDoor> doors = new ArrayList<>();
        final List<JsonObject> doorEntries = gimmick.has("portesDorees") ? gimmick.objects("portesDorees") : List.of();
        for (int i = 0; i < doorEntries.size(); i++)
        {
            final JsonObject e = doorEntries.get(i);
            final String where = "gimmick.portesDorees[" + i + "]";
            final List<BlockPos> frame = new ArrayList<>();
            if (e.has("cadre"))
            {
                for (final JsonElement p : array(e, "cadre", where))
                {
                    frame.add(pos(p, where + ".cadre"));
                }
            }
            doors.add(new GoldenDoor(pos(field(e, "pos", where), where + ".pos"), pos(field(e, "saut", where), where + ".saut"), List.copyOf(frame)));
        }
        return new Data(List.copyOf(portals), twin, List.copyOf(doors), gimmick.number("apogeePorte", GOLDEN_APEX));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, closing, the event

    @Override
    public void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        applyDoorInterval(layout);
        rest(level, layout);
    }

    /**
     * {@code portes.goldenDoorSeconds} wins over the file's {@code intervalle}: ArenaObjectives reads that field each time
     * the door closes, so writing it here (at the opening and every tick, for a config changed live) is enough.
     */
    public static void applyDoorInterval(final ArenaLayout layout)
    {
        final ArenaLayout.Objective door = layout.objective(DOOR);
        if (door == null || !ArenaObjectives.DOOR.equals(door.type()))
        {
            return;
        }
        final int seconds = Config.ARENA_PORTES_GOLDEN_DOOR_SECONDS.get();
        final JsonElement current = door.options().get("intervalle");
        if (current == null || !current.isJsonPrimitive() || !current.getAsJsonPrimitive().isNumber() || current.getAsDouble() != seconds)
        {
            door.options().addProperty("intervalle", seconds);
        }
    }

    @Override
    public void onClose(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        rest(level, layout);
    }

    /** Every frame in its colour, every golden frame closed, the usual ways out, nothing remembered. */
    private void rest(final ServerLevel level, final ArenaLayout layout)
    {
        scrambled = null;
        lastPos.clear();
        passes.clear();
        trails.clear();
        shownDoor = -2;
        final Data data = data(layout);
        if (data != null)
        {
            paintOwnColours(level, data);
            showDoor(level, data, -1);
        }
    }

    @Override
    public List<ArenaEventClock.Spec> events()
    {
        return List.of(ArenaEventClock.Spec.around(SCRAMBLE, Config.ARENA_PORTES_SCRAMBLE_PERIOD.get(), Config.ARENA_EVENT_JITTER.get(),
          Config.ARENA_EVENT_NOTICE_SECONDS.get(), Config.ARENA_PORTES_SCRAMBLE_DURATION.get()));
    }

    @Override
    public void onEventPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String event,
      final ArenaEventClock.Phase phase)
    {
        if (!SCRAMBLE.equals(event))
        {
            return;
        }
        final Data data = data(layout);
        if (data == null)
        {
            return;
        }
        if (phase == ArenaEventClock.Phase.WARNING)
        {
            ArenaEvents.noticeSound(level, arena);
        }
        else if (phase == ArenaEventClock.Phase.ACTIVE)
        {
            scrambled = scramble(data.twin(), random);
            flicker(level, data);
            for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
            {
                player.playNotifySound(SCRAMBLE_SOUND, SoundSource.MASTER, 1, 1);
            }
            final List<Vec3> centres = data.portals().stream().map(Portal::centre).toList();
            PacketDistributor.sendToPlayersInDimension(level, new ArenaFxPayload(CHANNEL, "brouillage", centres, 0xA626FF,
              Config.ARENA_PORTES_SCRAMBLE_DURATION.get() * 20, 1));
        }
        else if (phase == ArenaEventClock.Phase.END)
        {
            scrambled = null;
            paintOwnColours(level, data);
            PacketDistributor.sendToPlayersInDimension(level, new ArenaFxPayload(CHANNEL, "brouillage", List.of(), 0xA626FF, 0, 0));
        }
    }

    /**
     * A Scrambling's ways out: a permutation of the portals where none leads to itself nor to its twin (its usual way
     * out). Tried at random, then built by a shift if luck runs out (never with fewer than 4 portals... nor needed).
     */
    public static int[] scramble(final int[] twin, final Random random)
    {
        final int n = twin.length;
        final int[] out = new int[n];
        for (int attempt = 0; attempt < 200; attempt++)
        {
            for (int i = 0; i < n; i++)
            {
                out[i] = i;
            }
            for (int i = n - 1; i > 0; i--)
            {
                final int j = random.nextInt(i + 1);
                final int t = out[i];
                out[i] = out[j];
                out[j] = t;
            }
            if (valid(out, twin))
            {
                return out;
            }
        }
        // A shift by a step that is neither 0 nor a twin's distance for anyone: always exists with 8 pairs or more
        for (int step = 1; step < n; step++)
        {
            for (int i = 0; i < n; i++)
            {
                out[i] = (i + step) % n;
            }
            if (valid(out, twin))
            {
                return out;
            }
        }
        throw new IllegalStateException("aucun brouillage possible pour " + n + " portails");
    }

    /** A permutation where no portal leads to itself nor to its twin. */
    public static boolean valid(final int[] ways, final int[] twin)
    {
        final boolean[] used = new boolean[ways.length];
        for (int i = 0; i < ways.length; i++)
        {
            if (ways[i] == i || ways[i] == twin[i] || ways[i] < 0 || ways[i] >= ways.length || used[ways[i]])
            {
                return false;
            }
            used[ways[i]] = true;
        }
        return true;
    }

    /** Where going in at {@code index} leads now: its twin, or the Scrambling's way. */
    public int wayOut(final Data data, final int index)
    {
        final int[] ways = scrambled;
        return ways == null ? data.twin()[index] : ways[index];
    }

    public boolean scrambling()
    {
        return scrambled != null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The tick: passes, trails, flicker, golden frames

    @Override
    public void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        applyDoorInterval(layout);
        final Data data = data(layout);
        if (data == null)
        {
            return;
        }
        final int now = level.getServer().getTickCount();
        final List<ServerPlayer> present = ArenaTargets.present(level, arena);
        for (final ServerPlayer player : present)
        {
            final Vec3 at = player.position();
            final Vec3 before = lastPos.put(player.getUUID(), at);
            if (before == null || before.distanceToSqr(at) > MAX_STEP * MAX_STEP || player.isSpectator())
            {
                continue;
            }
            final Portal portal = crossed(data, player.getUUID(), before, at, now);
            if (portal != null)
            {
                ArenaIncognito.quietly(player, () -> send(level, player, data, portal.index(), wayOut(data, portal.index()), at.subtract(before), now));
            }
        }
        for (final Portal portal : data.portals())
        {
            for (final Projectile projectile : level.getEntitiesOfClass(Projectile.class, portal.entry().inflate(4)))
            {
                if (!projectile.isAlive() || isHook(projectile))
                {
                    continue;
                }
                final Vec3 at = projectile.position();
                final Vec3 before = new Vec3(projectile.xo, projectile.yo, projectile.zo);
                if (before.distanceToSqr(at) > MAX_STEP * MAX_STEP || !portal.crossed(before, at) || cooling(projectile.getUUID(), portal.index(), now))
                {
                    continue;
                }
                send(level, projectile, data, portal.index(), wayOut(data, portal.index()), projectile.getDeltaMovement(), now);
            }
        }
        trails.entrySet().removeIf(entry -> entry.getValue().until() < now);
        for (final ServerPlayer player : present)
        {
            final Trail trail = trails.get(player.getUUID());
            if (trail != null)
            {
                ArenaIncognito.quietly(player, () -> level.sendParticles(dust(trail.rgb(), 1.3F), player.getX(), player.getY() + 0.9, player.getZ(), 3,
                  0.25, 0.45, 0.25, 0));
            }
        }
        if (scrambled != null && now % FLICKER_TICKS == 0)
        {
            flicker(level, data);
        }
        if (now % 5 == 0)
        {
            final int place = ArenaObjectives.doorPlace(DOOR);
            if (place != shownDoor)
            {
                showDoor(level, data, place);
            }
        }
    }

    @Nullable
    private Portal crossed(final Data data, final UUID id, final Vec3 from, final Vec3 to, final int now)
    {
        for (final Portal portal : data.portals())
        {
            if (portal.crossed(from, to) && !cooling(id, portal.index(), now))
            {
                return portal;
            }
        }
        return null;
    }

    private boolean cooling(final UUID id, final int portal, final int now)
    {
        final Pass pass = passes.get(id);
        return pass != null && now - pass.tick() < COOLDOWN_TICKS && (pass.in() == portal || pass.out() == portal);
    }

    private static boolean isHook(final Entity entity)
    {
        final ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return ArenaEquipment.HOOK.equals(type);
    }

    /**
     * The speed out of a portal: the speed in (its length), plus the boost, capped, never under {@link #MIN_EXIT_SPEED},
     * along the way out's yaw; upwards at least {@link #EXIT_LIFT}, an upward speed in kept up to {@link #MAX_LIFT}.
     */
    public static Vec3 exitSpeed(final Vec3 in, final float yaw, final double boost, final double max)
    {
        final double speed = in.length();
        final double out = Math.max(MIN_EXIT_SPEED, Math.min(max, speed * (1 + boost)));
        final Vec3 forward = forward(yaw);
        final double lift = Math.max(EXIT_LIFT, Math.min(MAX_LIFT, in.y));
        return new Vec3(forward.x * out, lift, forward.z * out);
    }

    /** The horizontal direction of a Minecraft yaw (0 south, -90 east). */
    public static Vec3 forward(final float yaw)
    {
        final float r = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(r), 0, Mth.cos(r));
    }

    /**
     * Sends an entity in at portal {@code in} out by portal {@code out}, with {@code speed} as its speed in: a player
     * comes out at the feet's arrival with {@link #exitSpeed}, cushioned, trailed; a projectile at chest height with its
     * own speed turned.
     */
    public void send(final ServerLevel level, final Entity entity, final Data data, final int in, final int out, final Vec3 speed, final int now)
    {
        final Portal entry = data.portals().get(in);
        final Portal exit = data.portals().get(out);
        final Vec3 at = data.exitPoint(out);
        final float yaw = data.exitYaw(out);
        final Vec3 from = entity.position();
        passes.put(entity.getUUID(), new Pass(now, in, out));
        if (entity instanceof ServerPlayer player)
        {
            final Vec3 velocity = exitSpeed(speed, yaw, Config.ARENA_PORTES_BOOST.get(), Config.ARENA_PORTES_MAX_SPEED.get());
            player.teleportTo(level, at.x, at.y, at.z, yaw, player.getXRot());
            // The teleport sets the client's speed to zero: the motion packet of hurtMarked comes after it
            player.setDeltaMovement(velocity);
            player.hurtMarked = true;
            player.fallDistance = 0;
            ArenaLaunch.cushion(player);
            lastPos.put(player.getUUID(), player.position());
            trails.put(player.getUUID(), new Trail(now + TRAIL_TICKS, exit.rgb()));
            PacketDistributor.sendToPlayer(player, ArenaFxPayload.at(CHANNEL, "flash", at, exit.rgb(), 8, (float) velocity.horizontalDistance()));
        }
        else
        {
            final Vec3 forward = forward(yaw);
            final double horizontal = Math.max(0.5, speed.horizontalDistance());
            entity.teleportTo(at.x, at.y + 1.3, at.z);
            entity.setDeltaMovement(forward.x * horizontal, speed.y, forward.z * horizontal);
            entity.hasImpulse = true;
            entity.hurtMarked = true;
        }
        level.playSound(null, from.x, from.y, from.z, PASS_SOUND, SoundSource.PLAYERS, 0.8F, 1.1F);
        level.playSound(null, at.x, at.y, at.z, PASS_SOUND, SoundSource.PLAYERS, 1F, 1.3F);
        level.sendParticles(dust(entry.rgb(), 1.6F), entry.centre().x, entry.centre().y, entry.centre().z, 24, 0.6, 1.0, 0.6, 0);
        level.sendParticles(dust(exit.rgb(), 1.6F), at.x, at.y + 1, at.z, 24, 0.5, 0.8, 0.5, 0);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 16, 0.3, 0.6, 0.3, 0.15);
        final ArenaFxPayload passage = new ArenaFxPayload(CHANNEL, "passage", List.of(entry.centre(), at.add(0, 1, 0)), exit.rgb(), 12, 1);
        if (ArenaIncognito.is(entity))
        {
            PacketDistributor.sendToPlayer((ServerPlayer) entity, passage);
        }
        else
        {
            PacketDistributor.sendToPlayersInDimension(level, passage);
        }
    }

    private static DustParticleOptions dust(final int rgb, final float scale)
    {
        return new DustParticleOptions(new Vector3f(((rgb >> 16) & 0xFF) / 255F, ((rgb >> 8) & 0xFF) / 255F, (rgb & 0xFF) / 255F), scale);
    }

    /** Forgets a player (out of the arena): their last position, their cooldown, their trail. */
    public void forget(final ServerPlayer player)
    {
        lastPos.remove(player.getUUID());
        passes.remove(player.getUUID());
        trails.remove(player.getUUID());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Frames

    /** During a Scrambling: each frame takes a random colour, never its own (one sees at once that it is scrambled). */
    public void flicker(final ServerLevel level, final Data data)
    {
        for (final Portal portal : data.portals())
        {
            String colour;
            do
            {
                colour = COLOUR_NAMES.get(random.nextInt(COLOUR_NAMES.size()));
            }
            while (colour.equals(portal.colour()));
            paint(level, portal, colour);
            final Vec3 c = portal.centre();
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 10, 0.8, 1.2, 0.8, 0.2);
        }
    }

    public void paintOwnColours(final ServerLevel level, final Data data)
    {
        for (final Portal portal : data.portals())
        {
            paint(level, portal, portal.colour());
        }
    }

    private static void paint(final ServerLevel level, final Portal portal, final String colour)
    {
        final Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(colour + "_concrete"));
        final BlockState state = block.defaultBlockState();
        for (final BlockPos pos : portal.frame())
        {
            // Never a chunk loaded for this, and never a block that is not a frame's (a broken build stays as it is)
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock().getDescriptionId().endsWith("_concrete") && !level.getBlockState(pos).equals(state))
            {
                level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    /** Lights the golden frame of place {@code place} (-1: none), puts the others out. */
    public void showDoor(final ServerLevel level, final Data data, final int place)
    {
        shownDoor = place;
        for (int i = 0; i < data.doors().size(); i++)
        {
            final boolean open = i == place;
            for (final BlockPos pos : data.doors().get(i).frame())
            {
                final BlockState state = level.isLoaded(pos) ? level.getBlockState(pos) : null;
                if (state != null && state.is(PortesParts.GOLDEN_DOOR.get()) && state.getValue(PortesParts.GoldenDoorBlock.OPEN) != open)
                {
                    level.setBlock(pos, state.setValue(PortesParts.GoldenDoorBlock.OPEN, open), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The golden door

    /** From {@link ArenaObjectives}: the golden door of Les Portes was taken. */
    void onCapture(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout.Objective objective, final Vec3 where,
      final List<ServerPlayer> winners)
    {
        if (!ArenaObjectives.DOOR.equals(objective.type()))
        {
            return;
        }
        final Data data = data(ArenaLayouts.get(arena));
        if (data == null || data.doors().isEmpty())
        {
            return;
        }
        GoldenDoor nearest = data.doors().get(0);
        for (final GoldenDoor door : data.doors())
        {
            if (Vec3.atBottomCenterOf(door.pos()).distanceToSqr(where) < Vec3.atBottomCenterOf(nearest.pos()).distanceToSqr(where))
            {
                nearest = door;
            }
        }
        for (final ServerPlayer winner : winners)
        {
            goldenJump(winner, nearest, data.apex());
        }
        showDoor(level, data, -1);
    }

    /**
     * The reward of the golden door: thrown high above the crossroads (cushioned), full ammunition, Speed 8 s, a golden
     * spray everyone in the arena sees. No rare item (the bat and the reinforcements stay rare).
     */
    public void goldenJump(final ServerPlayer player, final GoldenDoor door, final double apex)
    {
        final ServerLevel level = player.serverLevel();
        final Vec3 from = player.position();
        ArenaLaunch.launch(player, ArenaLayout.Exit.ARC, door.landing(), apex, -1);
        ArenaStreakRewards.refill(player);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, GOLDEN_HASTE_TICKS, 1, false, true, true));
        level.playSound(null, from.x, from.y, from.z, ArenaSounds.GOLDEN_DOOR, SoundSource.PLAYERS, 2F, 1F);
        level.playSound(null, from.x, from.y, from.z, ArenaSounds.GOLDEN_DOOR_REWARD, SoundSource.PLAYERS, 1F, 1F);
        level.sendParticles(ParticleTypes.WAX_ON, from.x, from.y + 1, from.z, 40, 0.8, 1.2, 0.8, 0.4);
        PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(CHANNEL, "gerbe", from, GOLD, 40, 1));
        InterregneMod.LOGGER.info("Arène Les Portes : {} passe la Porte dorée et saute vers {}", player.getGameProfile().getName(),
          door.landing().toShortString());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dev

    /** {@code /arene dev gimmick porte} opens the golden door at once (its frame lit), {@code cadres} flickers once. */
    @Override
    public boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        final Data data = data(layout);
        if (data == null)
        {
            return false;
        }
        return switch (what)
        {
            case "porte" ->
            {
                final boolean done = ArenaObjectives.trigger(level, arena, DOOR, null);
                showDoor(level, data, ArenaObjectives.doorPlace(DOOR));
                yield done;
            }
            case "cadres" ->
            {
                flicker(level, data);
                yield true;
            }
            case "repos" ->
            {
                paintOwnColours(level, data);
                showDoor(level, data, ArenaObjectives.doorPlace(DOOR));
                yield true;
            }
            default -> false;
        };
    }

    // ---------------------------------------------------------------------------------------------------------------
    // JSON helpers (ArenaLayout's own are not visible from here)

    private static JsonElement field(final JsonObject json, final String name, final String where)
    {
        final JsonElement element = json.get(name);
        if (element == null || element.isJsonNull())
        {
            throw new IllegalArgumentException("champ « " + where + "." + name + " » manquant");
        }
        return element;
    }

    private static String text(final JsonObject json, final String name, final String where)
    {
        final JsonElement element = field(json, name, where);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
        {
            throw new IllegalArgumentException("« " + where + "." + name + " » doit être un texte");
        }
        return element.getAsString();
    }

    private static double number(final JsonObject json, final String name, final String where)
    {
        final JsonElement element = field(json, name, where);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
        {
            throw new IllegalArgumentException("« " + where + "." + name + " » doit être un nombre");
        }
        return element.getAsDouble();
    }

    private static JsonArray array(final JsonObject json, final String name, final String where)
    {
        final JsonElement element = field(json, name, where);
        if (!element.isJsonArray())
        {
            throw new IllegalArgumentException("« " + where + "." + name + " » doit être une liste [ … ]");
        }
        return element.getAsJsonArray();
    }

    private static double[] three(final JsonElement element, final String name)
    {
        if (!element.isJsonArray() || element.getAsJsonArray().size() != 3)
        {
            throw new IllegalArgumentException("« " + name + " » doit être une position [x, y, z]");
        }
        final double[] xyz = new double[3];
        for (int i = 0; i < 3; i++)
        {
            final JsonElement value = element.getAsJsonArray().get(i);
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            {
                throw new IllegalArgumentException("« " + name + " » doit être une position [x, y, z] en nombres");
            }
            xyz[i] = value.getAsDouble();
        }
        return xyz;
    }

    private static BlockPos pos(final JsonElement element, final String name)
    {
        final double[] xyz = three(element, name);
        return BlockPos.containing(xyz[0], xyz[1], xyz[2]);
    }

    private static Vec3 vec(final JsonElement element, final String name)
    {
        final double[] xyz = three(element, name);
        return new Vec3(xyz[0], xyz[1], xyz[2]);
    }

    /** For the GameTests: what the gimmick holds now, forgotten. */
    public void resetForTest()
    {
        scrambled = null;
        lastPos.clear();
        passes.clear();
        trails.clear();
        shownDoor = -2;
    }

    /** For the GameTests: the ways of the Scrambling running, or null. */
    @Nullable
    public int[] scrambledForTest()
    {
        final int[] ways = scrambled;
        return ways == null ? null : ways.clone();
    }
}
