package fr.kodistan.interregne.arena.gimmick;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaShakePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The gimmick of les Abysses (type {@code abysses}, mod/docs/arenes-gameplay.md, 4.7): fighting in three dimensions
 * under water.
 * <ul>
 *   <li><b>Standing rule.</b> Everyone gets the weighted cape and a Riptide trident from the arena file's
 *   {@code equipement}; as a net, every living player of the arena gets Water Breathing again each second (hidden, no
 *   particles), so the arena stays playable when the cape is missing, and an opening without
 *   {@code donjon:cape_lestee} known says so in the log and to the admins in game. The {@code courants} of the file are
 *   water highways through the rings of the build: a fighter inside one is swept along it (the arena crossed in about
 *   4 s) and shot out at its end (mod/docs/arenes-retours-1/7-8-abysses.md).</li>
 *   <li><b>Event: the Maelstrom</b> ({@code maelstrom}, every {@code abysses.vortexPeriod} s): for
 *   {@code abysses.vortexDuration} s a whirlpool above the pit pulls every fighter of the arena, wherever he is, in a
 *   spiral down towards the Heart, harder near the axis ({@code rayonMaelstrom} only grades the pull). The weighted, and
 *   those in the cape's whirl, resist in part. Never the dead nor the players in a safe zone: only
 *   {@link ArenaTargets#fighters}.</li>
 *   <li><b>Objective: the Heart</b> ({@code coeur}, a hill). While it is held at the bottom of the pit, the Heart beats
 *   faster as the bar fills; at each capture it lets out a pulse: every enemy of the winners within
 *   {@link #PULSE_RADIUS} blocks is thrown far away, and a flash seen from the whole arena.</li>
 * </ul>
 * Nothing in the world is changed: there is nothing to put back.
 */
public final class AbyssesGimmick implements ArenaGimmick
{
    public static final AbyssesGimmick INSTANCE = new AbyssesGimmick();

    public static final String TYPE = "abysses";
    public static final String MAELSTROM = "maelstrom";
    public static final String HEART = "coeur";
    /** The channel of this arena's {@link ArenaFxPayload}s. */
    public static final String FX = "abysses";

    public static final SoundEvent MAELSTROM_SOUND = ArenaSounds.of("arene.abysses.maelstrom");
    public static final SoundEvent PULSE_SOUND = ArenaSounds.of("arene.abysses.pulsation");
    public static final SoundEvent RUMBLE_SOUND = ArenaSounds.of("arene.abysses.maelstrom_grondement");

    /** The cape of the {@code donjon} mod: without it the arena still plays (the net), the admins are told. */
    public static final ResourceLocation CAPE = ResourceLocation.fromNamespaceAndPath("donjon", "cape_lestee");
    /** The gravity modifier the {@code donjon} mod puts on a weighted player (only while weighted and in water). */
    public static final ResourceLocation WEIGHTED = ResourceLocation.fromNamespaceAndPath("donjon", "cape_lestee_lest_gravite");

    /** Enemies this close to the place taken are thrown by the pulse. */
    public static final double PULSE_RADIUS = 10;
    /** Speed given by the pulse, outwards, and upwards. */
    public static final double PULSE_PUSH = 2.2;
    public static final double PULSE_LIFT = 0.7;
    /** The net's Water Breathing: put again every second, lasting a little more than that. */
    static final int BREATH_EVERY = 20;
    static final int BREATH_TICKS = 60;
    /** Defaults when the file does not say. */
    static final double DEFAULT_VORTEX_RADIUS = 25;
    /**
     * How much of the wanted speed a current imposes each tick (the rest is the player's own). With the water's drag
     * (x0.8 a tick) and a wanted 1.5, a swimmer settles near 1.06 blocks a tick: 80 blocks in under 4 s.
     */
    static final double CURRENT_GRIP = 0.6;
    /** The grip on entering a tube, rising to {@link #CURRENT_GRIP} over the first {@link #CURRENT_ENTRY} blocks. */
    static final double CURRENT_ENTRY_GRIP = 0.2;
    static final double CURRENT_ENTRY = 3;
    /** Bubbles of the trail behind a swimmer carried by a current, each tick. */
    static final int TRAIL = 6;
    /** How much of the wanted speed the Maelstrom imposes each tick. */
    static final double VORTEX_GRIP = 0.35;
    /** Speed of the Maelstrom's pull at the edge and at the axis, as a multiple of {@code abysses.vortexPull}. */
    static final double PULL_EDGE = 4;
    static final double PULL_AXIS = 9;
    /** The Maelstrom's camera shake, in degrees, at the axis (about a third of it at the edge): far below an explosion's. */
    static final float SHAKE_MAX = 0.3F;
    /** The tubes are sent to the clients that often (they draw their bubbles), and stay drawn a little longer. */
    static final int TUBES_EVERY = 100;
    static final int TUBES_TICKS = 140;
    /** A whirl of the cape this recent counts as a dash against the Maelstrom. */
    static final int DASH_TICKS = 20;

    /**
     * A water highway: from {@code from} to {@code to}, at {@code speed} blocks a tick, catching whoever is within
     * {@code radius} of its axis ({@code abysses.currentRadius} when the file does not say: {@code radius <= 0}).
     */
    public record Current(Vec3 from, Vec3 to, double speed, double radius)
    {
        Vec3 direction()
        {
            return to.subtract(from).normalize();
        }

        /** The capture radius round the axis. */
        public double reach()
        {
            return radius > 0 ? radius : Config.ARENA_ABYSSES_CURRENT_RADIUS.get();
        }

        /** How far along the tube the point is, or -1 when it is not in the tube (beside it or past an end). */
        public double along(final Vec3 point)
        {
            final Vec3 axis = to.subtract(from);
            final double length = axis.length();
            final Vec3 unit = axis.scale(1 / length);
            final double along = point.subtract(from).dot(unit);
            if (along < 0 || along > length)
            {
                return -1;
            }
            final Vec3 foot = from.add(unit.scale(along));
            final double reach = reach();
            return point.distanceToSqr(foot) <= reach * reach ? along : -1;
        }

        /** Whether the point is in the tube, between its two ends. */
        public boolean contains(final Vec3 point)
        {
            return along(point) >= 0;
        }
    }

    private int ticks;

    private AbyssesGimmick()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The file's fields

    @Override
    public void validate(final ArenaLayout.Gimmick data)
    {
        data.pos("maelstrom");
        data.pos("coeur");
        if (data.number("rayonMaelstrom", DEFAULT_VORTEX_RADIUS) <= 0)
        {
            throw new IllegalArgumentException("gimmick.rayonMaelstrom doit être positif");
        }
        currents(data);
    }

    /** The eye of the Maelstrom (its axis is vertical through it). */
    public static Vec3 eye(final ArenaLayout layout)
    {
        return Vec3.atBottomCenterOf(layout.gimmick().pos("maelstrom"));
    }

    public static Vec3 heart(final ArenaLayout layout)
    {
        return Vec3.atBottomCenterOf(layout.gimmick().pos("coeur"));
    }

    public static double vortexRadius(final ArenaLayout layout)
    {
        return layout.gimmick().number("rayonMaelstrom", DEFAULT_VORTEX_RADIUS);
    }

    public static List<Current> currents(final ArenaLayout.Gimmick data)
    {
        if (!data.has("courants"))
        {
            return List.of();
        }
        final List<Current> list = new ArrayList<>();
        for (final JsonObject entry : data.objects("courants"))
        {
            final Vec3 from = point(entry, "de");
            final Vec3 to = point(entry, "a");
            if (from.distanceToSqr(to) < 1)
            {
                throw new IllegalArgumentException("gimmick.courants : « de » et « a » confondus");
            }
            final double speed = entry.has("vitesse") ? entry.get("vitesse").getAsDouble() : Config.ARENA_ABYSSES_CURRENT_SPEED.get();
            final double radius = entry.has("rayon") ? entry.get("rayon").getAsDouble() : 0;
            if (speed <= 0 || entry.has("rayon") && radius <= 0)
            {
                throw new IllegalArgumentException("gimmick.courants : vitesse et rayon positifs attendus");
            }
            list.add(new Current(from, to, speed, radius));
        }
        return List.copyOf(list);
    }

    private static Vec3 point(final JsonObject entry, final String field)
    {
        if (!entry.has(field) || !entry.get(field).isJsonArray() || entry.getAsJsonArray(field).size() != 3)
        {
            throw new IllegalArgumentException("gimmick.courants." + field + " : [x, y, z] attendu");
        }
        final JsonArray array = entry.getAsJsonArray(field);
        return new Vec3(array.get(0).getAsInt() + 0.5, array.get(1).getAsInt() + 0.5, array.get(2).getAsInt() + 0.5);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Opening, ticking

    @Override
    public void onOpen(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout)
    {
        ticks = 0;
        if (!BuiltInRegistries.ITEM.containsKey(CAPE))
        {
            InterregneMod.LOGGER.error("Arène {} : {} inconnue (mod donjon absent ?) : la Respiration aquatique seule garde l'arène jouable",
              arena.id(), CAPE);
            final Component message = Component.translatableWithFallback("interregne.arena.abysses.no_cape",
              "[Arène] Les Abysses s'ouvrent sans la cape lestée (mod donjon absent) : respiration seule").withStyle(ChatFormatting.RED);
            for (final ServerPlayer admin : level.getServer().getPlayerList().getPlayers())
            {
                if (admin.hasPermissions(2))
                {
                    admin.sendSystemMessage(message);
                }
            }
        }
    }

    @Override
    public List<ArenaEventClock.Spec> events()
    {
        return List.of(ArenaEventClock.Spec.around(MAELSTROM, Config.ARENA_ABYSSES_VORTEX_PERIOD.get(), Config.ARENA_EVENT_JITTER.get(),
          Config.ARENA_EVENT_WARNING_SECONDS.get(), Config.ARENA_ABYSSES_VORTEX_DURATION.get()));
    }

    @Override
    public void tick(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        ticks++;
        if (ticks % BREATH_EVERY == 0)
        {
            breathe(level, arena);
        }
        carry(arena, layout, ArenaTargets.present(level, arena));
        if (ticks % TUBES_EVERY == 1)
        {
            sendTubes(level, layout);
        }
        if (ArenaEvents.active(MAELSTROM))
        {
            pull(level, arena, layout, fighters, ticks);
        }
        else if (ArenaEvents.running(MAELSTROM) && ticks % 4 == 0)
        {
            // The warning: the whirlpool forms, bubbles rise along its axis
            final Vec3 eye = eye(layout);
            level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, eye.x, eye.y - 6, eye.z, 30, 1.5, 6, 1.5, 0.1);
        }
        if (ticks % 10 == 0)
        {
            heartbeat(level, layout);
            favourHalo(level, fighters);
        }
    }

    /** The net: Water Breathing for every living player of the arena, hidden. Public for the GameTests. */
    public void breathe(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (!ArenaDeath.isDead(player) && player.level() == level)
            {
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, BREATH_TICKS, 0, true, false, false));
            }
        }
    }

    /**
     * The currents: each fighter in a tube is swept along it, gently over its first blocks, then hard; past its end he
     * keeps his speed (the water's drag slows him within a second): he is shot out. Public for the GameTests.
     */
    public void carry(final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        final List<Current> currents = currents(layout.gimmick());
        if (currents.isEmpty())
        {
            return;
        }
        for (final ServerPlayer player : fighters)
        {
            if (!ArenaTargets.isPresent(player, arena))
            {
                continue;
            }
            final Vec3 centre = player.position().add(0, player.getBbHeight() / 2, 0);
            for (final Current current : currents)
            {
                final double along = current.along(centre);
                if (along >= 0)
                {
                    final double grip = along >= CURRENT_ENTRY ? CURRENT_GRIP
                      : Mth.lerp(along / CURRENT_ENTRY, CURRENT_ENTRY_GRIP, CURRENT_GRIP);
                    final Vec3 direction = current.direction();
                    steer(player, direction.scale(current.speed()), grip);
                    // The trail: a dense wake of bubbles just behind the swimmer
                    final Vec3 wake = centre.subtract(direction.scale(0.8));
                    ArenaIncognito.quietly(player, () -> {
                        player.serverLevel().sendParticles(ParticleTypes.BUBBLE, wake.x, wake.y, wake.z, TRAIL, 0.35, 0.35, 0.35, 0.08);
                        if (player.tickCount % 2 == 0)
                        {
                            player.serverLevel().sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, wake.x, wake.y, wake.z, 2, 0.3, 0.3, 0.3, 0.05);
                        }
                    });
                    break;
                }
            }
        }
    }

    /** The speed blends towards {@code wanted}, {@code grip} of the way each tick: a pull that one can still fight. */
    private static void steer(final ServerPlayer player, final Vec3 wanted, final double grip)
    {
        final Vec3 now = player.getDeltaMovement();
        player.setDeltaMovement(now.scale(1 - grip).add(wanted.scale(grip)));
        player.hurtMarked = true;
    }

    /** The tubes, for the clients to draw their bubbles from afar ({@code AbyssesFx}): pairs of ends, the widest reach. */
    private static void sendTubes(final ServerLevel level, final ArenaLayout layout)
    {
        final List<Current> currents = currents(layout.gimmick());
        if (currents.isEmpty())
        {
            return;
        }
        final List<Vec3> ends = new ArrayList<>();
        double reach = 0;
        for (final Current current : currents)
        {
            ends.add(current.from());
            ends.add(current.to());
            reach = Math.max(reach, current.reach());
        }
        PacketDistributor.sendToPlayersInDimension(level, new ArenaFxPayload(FX, "courants", List.copyOf(ends), 0x7FE0FF, TUBES_TICKS, (float) reach));
    }

    /**
     * The Maelstrom: every fighter of the arena pulled in a spiral (round the axis, inwards, down towards the Heart),
     * harder near the axis; the weighted and the dashing resist in part ({@link #resistance}). Rechecks each player
     * against {@link ArenaTargets#isFighter}: the dead and the sheltered stay as they are whatever list it is given.
     * Public for the GameTests.
     *
     * @return how many players were pulled
     */
    public int pull(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> players, final int tick)
    {
        final Vec3 eye = eye(layout);
        final Vec3 heart = heart(layout);
        final double radius = vortexRadius(layout);
        final double strength = Config.ARENA_ABYSSES_VORTEX_PULL.get();
        int pulled = 0;
        for (final ServerPlayer player : players)
        {
            if (!ArenaTargets.isFighter(player, arena))
            {
                continue;
            }
            final Vec3 at = player.position();
            final double dx = eye.x - at.x;
            final double dz = eye.z - at.z;
            final double distance = Math.sqrt(dx * dx + dz * dz);
            // No cut-off: the radius only grades the pull, from the edge (0) to the axis (1)
            final double closeness = 1 - Math.min(1, distance / radius);
            final double factor = resistance(player);
            final double speed = strength * Mth.lerp(closeness, PULL_EDGE, PULL_AXIS) * factor;
            final Vec3 inwards = distance < 0.5 ? Vec3.ZERO : new Vec3(dx / distance, 0, dz / distance);
            // Round the axis (the spiral), inwards, then down towards the Heart once near the axis
            final Vec3 round = new Vec3(-inwards.z, 0, inwards.x);
            final double down = at.y > heart.y + 1 ? -(0.3 + 0.7 * closeness) : 0;
            final Vec3 wanted = round.scale(0.9).add(inwards.scale(0.6 + 0.4 * closeness)).add(0, down, 0).normalize().scale(speed);
            steer(player, wanted, VORTEX_GRIP * factor);
            if (tick % 20 == 0)
            {
                PacketDistributor.sendToPlayer(player, new ArenaShakePayload(SHAKE_MAX * (float) (0.35 + 0.65 * closeness), 25));
            }
            pulled++;
        }
        if (tick % 5 == 0)
        {
            level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, heart.x, heart.y + 2, heart.z, 12, 0.6, 1, 0.6, 0.05);
        }
        if (tick % 40 == 0)
        {
            level.playSound(null, eye.x, (eye.y + heart.y) / 2, eye.z, RUMBLE_SOUND, SoundSource.AMBIENT, 8, 0.6F);
            // Again every 2 s: a client arriving during the Maelstrom draws it too (the funnel lasts 3 s without news)
            PacketDistributor.sendToPlayersInDimension(level, new ArenaFxPayload(FX, "maelstrom", List.of(eye, heart), 0x3FA9F5, 60, (float) radius));
        }
        return pulled;
    }

    /**
     * The share of the Maelstrom's pull a player suffers: 1 when free, {@code abysses.vortexWeightedFactor} when
     * weighted (the gravity modifier of the {@code donjon} cape), {@code abysses.vortexDashFactor} within
     * {@link #DASH_TICKS} of a whirl of the cape; the smallest of them when both. Never read from the speed: on the
     * server it is the one this gimmick has just imposed. Public for the GameTests.
     */
    public static double resistance(final ServerPlayer player)
    {
        double factor = 1;
        final AttributeInstance gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity != null && gravity.hasModifier(WEIGHTED))
        {
            factor = Math.min(factor, Config.ARENA_ABYSSES_VORTEX_WEIGHTED_FACTOR.get());
        }
        final Map<UUID, Long> whirls = whirls();
        final Long last = whirls == null ? null : whirls.get(player.getUUID());
        if (last != null && player.level().getGameTime() - last <= DASH_TICKS)
        {
            factor = Math.min(factor, Config.ARENA_ABYSSES_VORTEX_DASH_FACTOR.get());
        }
        return factor;
    }

    private static boolean whirlsLooked;
    private static Map<UUID, Long> whirls;

    /**
     * The only server-side trace of the cape's whirl (the dash) in {@code donjon} 4.28.0: its private map of the last
     * whirl's game time per player ({@code CapeEvenements.DERNIER_TOURBILLON}, filled when the client's
     * {@code donjon:tourbillon} packet is handled). Read by reflection; {@code null} (no dash factor, said once in the
     * log) when the mod is absent or has changed.
     */
    @SuppressWarnings("unchecked")
    private static Map<UUID, Long> whirls()
    {
        if (!whirlsLooked)
        {
            whirlsLooked = true;
            try
            {
                final Field field = Class.forName("fr.atelier.grappin.CapeEvenements").getDeclaredField("DERNIER_TOURBILLON");
                field.setAccessible(true);
                whirls = (Map<UUID, Long>) field.get(null);
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                InterregneMod.LOGGER.info("Abysses : tourbillon de la cape introuvable ({}), le dash ne résiste pas au Maelström", e.toString());
            }
        }
        return whirls;
    }

    /** GameTests: a whirl of the cape now, noted as the {@code donjon} mod notes it; false when that note is out of reach. */
    public static boolean whirlForTest(final ServerPlayer player)
    {
        final Map<UUID, Long> map = whirls();
        if (map == null)
        {
            return false;
        }
        map.put(player.getUUID(), player.level().getGameTime());
        return true;
    }

    @Override
    public void onEventPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String event,
      final ArenaEventClock.Phase phase)
    {
        if (!MAELSTROM.equals(event))
        {
            return;
        }
        final Vec3 eye = eye(layout);
        switch (phase)
        {
            case WARNING -> level.playSound(null, eye.x, eye.y, eye.z, MAELSTROM_SOUND, SoundSource.AMBIENT, 6, 0.5F);
            case ACTIVE ->
            {
                level.playSound(null, eye.x, eye.y, eye.z, MAELSTROM_SOUND, SoundSource.AMBIENT, 8, 0.8F);
                PacketDistributor.sendToPlayersInDimension(level, new ArenaFxPayload(FX, "maelstrom", List.of(eye, heart(layout)), 0x3FA9F5,
                  Config.ARENA_ABYSSES_VORTEX_DURATION.get() * 20, (float) vortexRadius(layout)));
                level.playSound(null, eye.x, eye.y, eye.z, RUMBLE_SOUND, SoundSource.AMBIENT, 8, 0.5F);
            }
            case END -> PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX, "maelstrom_fin", eye, 0x3FA9F5, 0, 0));
            default ->
            {
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Heart

    /** While the hill stands at the Heart, it beats, faster and brighter as the bar fills. */
    private void heartbeat(final ServerLevel level, final ArenaLayout layout)
    {
        final ArenaLayout.Objective objective = layout.objective(HEART);
        if (objective == null || objective.positions().isEmpty() || ArenaObjectives.hillCount(HEART) == 0)
        {
            return;
        }
        final int place = ArenaObjectives.hillPlace(HEART, 0);
        if (place < 0 || place >= objective.positions().size() || ArenaObjectives.hillWait(HEART, 0) > 0)
        {
            return;
        }
        final float progress = ArenaObjectives.hillProgress(level, HEART, 0);
        // Called every 10 ticks: a beat every 2 s, then every second past a third, then twice a second past two thirds
        final int period = progress < 1 / 3F ? 40 : progress < 2 / 3F ? 20 : 10;
        if (ticks % period != 0)
        {
            return;
        }
        final Vec3 at = Vec3.atBottomCenterOf(objective.positions().get(place)).add(0, 1, 0);
        level.sendParticles(ParticleTypes.GLOW, at.x, at.y, at.z, 6 + Math.round(20 * progress), 0.8, 0.8, 0.8, 0.05);
        level.playSound(null, at.x, at.y, at.z, PULSE_SOUND, SoundSource.BLOCKS, 0.6F + progress, 1.4F + 0.4F * progress);
    }

    /**
     * The pulse at a capture of the Heart: every fighter within {@link #PULSE_RADIUS} of {@code where} who is no ally of
     * the winners is thrown outwards and up; a flash for the whole arena. Public for the GameTests.
     *
     * @return the players thrown
     */
    public List<ServerPlayer> pulse(final ServerLevel level, final ArenaDefinition arena, final Vec3 where, final List<ServerPlayer> winners)
    {
        final List<ServerPlayer> thrown = new ArrayList<>();
        for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
        {
            if (!ArenaTargets.isFighter(player, arena) || winners.contains(player) || allied(player, winners))
            {
                continue;
            }
            final Vec3 away = player.position().subtract(where);
            final double distance = away.length();
            if (distance > PULSE_RADIUS)
            {
                continue;
            }
            final Vec3 flat = new Vec3(away.x, 0, away.z);
            final Vec3 out = flat.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : flat.normalize();
            final double force = PULSE_PUSH * (0.6 + 0.4 * (1 - distance / PULSE_RADIUS));
            player.setDeltaMovement(out.x * force, PULSE_LIFT, out.z * force);
            player.hurtMarked = true;
            thrown.add(player);
        }
        level.sendParticles(ParticleTypes.SONIC_BOOM, where.x, where.y + 1, where.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.GLOW, where.x, where.y + 1, where.z, 120, PULSE_RADIUS / 3, 2, PULSE_RADIUS / 3, 0.3);
        level.sendParticles(ParticleTypes.BUBBLE, where.x, where.y + 1, where.z, 200, PULSE_RADIUS / 2, 2, PULSE_RADIUS / 2, 0.4);
        level.playSound(null, where.x, where.y, where.z, PULSE_SOUND, SoundSource.MASTER, 8, 0.6F);
        PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX, "pulsation", where, 0x7FE0FF, 18, (float) PULSE_RADIUS));
        return thrown;
    }

    private static boolean allied(final ServerPlayer player, final List<ServerPlayer> winners)
    {
        for (final ServerPlayer winner : winners)
        {
            if (ArenaCamps.sameColony(player, winner))
            {
                return true;
            }
        }
        return false;
    }

    /** From {@link AbyssesParts}: a capture in an arena whose gimmick is this one. */
    static void onCapture(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final ArenaLayout.Objective objective,
      final Vec3 where, final List<ServerPlayer> winners)
    {
        if (Gimmicks.of(layout) == INSTANCE && HEART.equals(objective.id()))
        {
            INSTANCE.pulse(level, arena, where, winners);
            favour(winners, Config.ARENA_ABYSSES_HEART_BONUS_SECONDS.get() * 20);
        }
    }

    /**
     * The Heart's Favour for the winners (the side in the zone): Conduit Power and Dolphin's Grace, the dark fog opened
     * ({@code AbyssesFx}, which reads the HUD line), a halo, a word and the HUD line. The pulse against the enemies stays.
     */
    public static void favour(final List<ServerPlayer> winners, final int ticks)
    {
        for (final ServerPlayer winner : winners)
        {
            winner.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, ticks, 0, false, true, true));
            winner.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, ticks, 0, false, true, true));
            ArenaZoneBonuses.grant(winner, ArenaZoneBonuses.HEART, ticks);
            winner.playNotifySound(ArenaSounds.HEART_CAPTURE, SoundSource.PLAYERS, 1F, 1F);
            winner.displayClientMessage(Component.translatableWithFallback("interregne.arena.abysses.heart_bonus",
              "Faveur du Cœur : nage rapide et vision claire (%s s)", (ticks + 19) / 20).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
    }

    /** Glow and bubbles round whoever has the Heart's Favour, seen by all: who to fear under water. */
    private static void favourHalo(final ServerLevel level, final List<ServerPlayer> fighters)
    {
        for (final ServerPlayer player : fighters)
        {
            if (player.level() == level && ArenaZoneBonuses.has(player, ArenaZoneBonuses.HEART))
            {
                level.sendParticles(ParticleTypes.GLOW, player.getX(), player.getY() + 1, player.getZ(), 6, 0.5, 0.7, 0.5, 0.02);
                level.sendParticles(ParticleTypes.BUBBLE, player.getX(), player.getY() + 1, player.getZ(), 8, 0.6, 0.8, 0.6, 0.05);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dev

    @Override
    public boolean devTrigger(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final String what)
    {
        switch (what)
        {
            case "pulsation" ->
            {
                pulse(level, arena, heart(layout), List.of());
                return true;
            }
            case "courants" ->
            {
                sendTubes(level, layout);
                for (final Current current : currents(layout.gimmick()))
                {
                    final Vec3 step = current.to().subtract(current.from());
                    for (int k = 0; k <= 40; k++)
                    {
                        final Vec3 p = current.from().add(step.scale(k / 40.0));
                        level.sendParticles(ParticleTypes.GLOW, p.x, p.y, p.z, 3, 0.4, 0.4, 0.4, 0.01);
                    }
                }
                return true;
            }
            case "respiration" ->
            {
                breathe(level, arena);
                return true;
            }
            default ->
            {
                return false;
            }
        }
    }
}
