package fr.kodistan.interregne.arena.gimmick;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaFxPayload;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The gimmick of les Abysses (type {@code abysses}, mod/docs/arenes-gameplay.md, 4.7): fighting in three dimensions
 * under water.
 * <ul>
 *   <li><b>Standing rule.</b> Everyone gets the weighted cape and a Riptide trident from the arena file's
 *   {@code equipement}; as a net, every living player of the arena gets Water Breathing again each second (hidden, no
 *   particles), so the arena stays playable when the cape is missing, and an opening without
 *   {@code donjon:cape_lestee} known says so in the log and to the admins in game. The {@code courants} of the file are
 *   water highways: a fighter inside one is carried along it.</li>
 *   <li><b>Event: the Maelstrom</b> ({@code maelstrom}, every {@code abysses.vortexPeriod} s): for
 *   {@code abysses.vortexDuration} s a whirlpool above the pit pulls every fighter within {@code rayonMaelstrom} blocks
 *   of its axis in a spiral down towards the Heart, harder near the axis. Never the dead nor the players in a safe zone:
 *   only {@link ArenaTargets#fighters}.</li>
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

    /** The cape of the {@code donjon} mod: without it the arena still plays (the net), the admins are told. */
    public static final ResourceLocation CAPE = ResourceLocation.fromNamespaceAndPath("donjon", "cape_lestee");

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
    static final double DEFAULT_CURRENT_SPEED = 0.7;
    /** A fighter this close to a current's axis is in it. */
    static final double CURRENT_RADIUS = 1.6;
    /** How much of the wanted speed a current or the Maelstrom imposes each tick (the rest is the player's own). */
    static final double GRIP = 0.25;
    /** Speed of the Maelstrom's pull at the edge and at the axis, as a multiple of {@code abysses.vortexStrength}. */
    static final double PULL_EDGE = 3;
    static final double PULL_AXIS = 7;

    /** A water highway: from {@code from} to {@code to}, at {@code speed} blocks a tick. */
    public record Current(Vec3 from, Vec3 to, double speed)
    {
        Vec3 direction()
        {
            return to.subtract(from).normalize();
        }

        /** Whether the point is in the tube, between its two ends. */
        public boolean contains(final Vec3 point)
        {
            final Vec3 axis = to.subtract(from);
            final double length = axis.length();
            final Vec3 unit = axis.scale(1 / length);
            final double along = point.subtract(from).dot(unit);
            if (along < 0 || along > length)
            {
                return false;
            }
            final Vec3 foot = from.add(unit.scale(along));
            return point.distanceToSqr(foot) <= CURRENT_RADIUS * CURRENT_RADIUS;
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
            final double speed = entry.has("vitesse") ? entry.get("vitesse").getAsDouble() : DEFAULT_CURRENT_SPEED;
            list.add(new Current(from, to, speed));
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
        carry(arena, layout, fighters);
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

    /** The currents: each fighter in a tube is carried along it, a little more each tick. Public for the GameTests. */
    public void carry(final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> fighters)
    {
        final List<Current> currents = currents(layout.gimmick());
        if (currents.isEmpty())
        {
            return;
        }
        for (final ServerPlayer player : fighters)
        {
            if (!ArenaTargets.isFighter(player, arena))
            {
                continue;
            }
            final Vec3 centre = player.position().add(0, player.getBbHeight() / 2, 0);
            for (final Current current : currents)
            {
                if (current.contains(centre))
                {
                    steer(player, current.direction().scale(current.speed()));
                    if (player.tickCount % 3 == 0)
                    {
                        player.serverLevel().sendParticles(ParticleTypes.BUBBLE, centre.x, centre.y, centre.z, 4, 0.3, 0.3, 0.3, 0.05);
                    }
                    break;
                }
            }
        }
    }

    /** The speed blends towards {@code wanted}: a pull that one can still fight with a dash. */
    private static void steer(final ServerPlayer player, final Vec3 wanted)
    {
        final Vec3 now = player.getDeltaMovement();
        player.setDeltaMovement(now.scale(1 - GRIP).add(wanted.scale(GRIP)));
        player.hurtMarked = true;
    }

    /**
     * The Maelstrom: the fighters near its axis pulled in a spiral (round it, inwards, down towards the Heart), harder
     * near the axis. Rechecks each player against {@link ArenaTargets#isFighter}: the dead and the sheltered stay as
     * they are whatever list it is given. Public for the GameTests.
     *
     * @return how many players were pulled
     */
    public int pull(final ServerLevel level, final ArenaDefinition arena, final ArenaLayout layout, final List<ServerPlayer> players, final int tick)
    {
        final Vec3 eye = eye(layout);
        final Vec3 heart = heart(layout);
        final double radius = vortexRadius(layout);
        final double strength = Config.ARENA_ABYSSES_VORTEX_STRENGTH.get();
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
            if (distance > radius || at.y < heart.y - 2 || at.y > eye.y + 8)
            {
                continue;
            }
            final double closeness = 1 - distance / radius;
            final double speed = strength * Mth.lerp(closeness, PULL_EDGE, PULL_AXIS);
            final Vec3 inwards = distance < 0.5 ? Vec3.ZERO : new Vec3(dx / distance, 0, dz / distance);
            // Round the axis (the spiral), inwards, then down towards the Heart once near the axis
            final Vec3 round = new Vec3(-inwards.z, 0, inwards.x);
            final double down = at.y > heart.y + 1 ? -(0.3 + 0.7 * closeness) : 0;
            final Vec3 wanted = round.scale(0.9).add(inwards.scale(0.6 + 0.4 * closeness)).add(0, down, 0).normalize().scale(speed);
            steer(player, wanted);
            pulled++;
        }
        if (tick % 5 == 0)
        {
            spiral(level, eye, heart, radius, tick);
        }
        if (tick % 40 == 0)
        {
            level.playSound(null, eye.x, (eye.y + heart.y) / 2, eye.z, MAELSTROM_SOUND, SoundSource.AMBIENT, 4, 0.7F);
        }
        return pulled;
    }

    /** The visible whirlpool: bubbles turning round the axis, narrower towards the bottom. */
    private static void spiral(final ServerLevel level, final Vec3 eye, final Vec3 heart, final double radius, final int tick)
    {
        final double height = eye.y - heart.y;
        for (int arm = 0; arm < 3; arm++)
        {
            for (int k = 0; k < 10; k++)
            {
                final double t = k / 10.0;
                final double angle = tick * 0.15 + arm * (Math.PI * 2 / 3) + t * 6;
                final double r = radius * 0.7 * (1 - t) + 1.5;
                level.sendParticles(ParticleTypes.BUBBLE, eye.x + Math.cos(angle) * r, eye.y - t * height, eye.z + Math.sin(angle) * r, 2, 0.2, 0.2,
                  0.2, 0.02);
            }
        }
        level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, heart.x, heart.y + 2, heart.z, 12, 0.6, 1, 0.6, 0.05);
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
                PacketDistributor.sendToPlayersInDimension(level, ArenaFxPayload.at(FX, "maelstrom", eye, 0x3FA9F5,
                  Config.ARENA_ABYSSES_VORTEX_DURATION.get() * 20, (float) vortexRadius(layout)));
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
