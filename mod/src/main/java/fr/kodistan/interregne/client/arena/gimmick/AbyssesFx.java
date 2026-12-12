package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.ArenaZoneBonuses;
import fr.kodistan.interregne.arena.gimmick.AbyssesGimmick;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The look of the Abysses' gimmick. While the Maelstrom is announced, then active, the water turns a deeper blue and
 * closes in (the more the nearer its axis), so that one sees it coming and feels it pulling; at each capture of the
 * Heart, a cyan flash for everyone, stronger the closer one is to the pulse.
 * <p>
 * Drawn here, from what the server sends now and then, never particle by particle over the network
 * (mod/docs/arenes-retours-1/7-8-abysses.md): the Maelstrom's funnel ({@link #ARMS} arms of big dust, cyan and
 * foam white in turn, from over the dome's water down to the Heart, a column of foam on its axis, debris and bubbles
 * in the arms) and the currents' tubes (bubbles streaming the way the water runs, {@link #TUBE_POINTS} a tick for all of
 * them, thicker near the player). The funnel turns the way the server pulls ({@code AbyssesGimmick.pull}: clockwise
 * seen from above, the angle going down). Its dust is made straight by the particle engine: no range limit (the
 * whirlpool must be seen from the bells and from over the dome), its own speed, life and size, and an opaque sheet,
 * which NeoForge draws before the translucent layer, so it shows through the dome's glass and the water. The tubes go
 * through {@code addAlwaysVisibleParticle} with the range ignored. Everything follows the gimmick state and the payloads
 * the server sends, and lapses on its own: nothing to put back when the arena closes.
 */
final class AbyssesFx
{
    private static final float WARNING_DEPTH = 0.45F;
    private static final float ACTIVE_DEPTH = 1F;
    private static final float STEP = 0.03F;
    /** Share of the fog distance taken away at full depth, right on the Maelstrom's axis. */
    private static final float FOG_CLOSE = 0.55F;
    /** The Heart's Favour: the fog distance multiplied by this, never under the minimum (blocks). */
    private static final float FAVOUR_FOG = 2F;
    private static final float FAVOUR_FOG_MIN = 64F;

    /**
     * Funnel: arms, points per arm and tick (104 in all, about 3 000 alive), radius at the top and at the bottom, height
     * over the eye; turn of the arms per tick (radians) and twist of an arm from top to bottom.
     */
    private static final int ARMS = 4;
    private static final int FUNNEL_POINTS = 26;
    private static final double FUNNEL_TOP_RADIUS = 40;
    private static final double FUNNEL_BOTTOM_RADIUS = 2;
    private static final double FUNNEL_ABOVE_EYE = 12;
    private static final double SPIN = 0.12;
    private static final double TWIST = 5;
    /**
     * Life of a funnel particle in ticks (short: the arms stay arms and do not blur into a cone); its size grows with the
     * camera's distance, one more per {@link #SIZE_PER_BLOCKS} blocks between the two bounds: small up close (a cloud,
     * not a wall of squares), still a few pixels wide from over the dome.
     */
    private static final int FUNNEL_LIFE = 24;
    private static final double SIZE_PER_BLOCKS = 18;
    private static final float SIZE_MIN = 0.7F;
    private static final float SIZE_MAX = 3.5F;
    /** Foam on the axis, from the Heart up to the eye: points per tick. */
    private static final int AXIS_POINTS = 10;
    /** Bright under water and through the dome's glass: a deep navy read as black squares in the first capture. */
    private static final DustParticleOptions CYAN = new DustParticleOptions(new Vector3f(0.22F, 0.68F, 1F), DustParticleOptions.MAX_SCALE);
    private static final DustParticleOptions FOAM = new DustParticleOptions(new Vector3f(0.72F, 0.96F, 1F), DustParticleOptions.MAX_SCALE);
    /** Tubes: bubbles per tick for all of them, half of them within this many blocks of the player along the tube. */
    private static final int TUBE_POINTS = 48;
    private static final double TUBE_NEAR = 12;
    private static final ParticleOptions[] DEBRIS = {
      new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE.defaultBlockState()),
      new BlockParticleOption(ParticleTypes.BLOCK, Blocks.KELP_PLANT.defaultBlockState()),
      new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState())};

    private static float depth;
    private static int flash;
    private static int flashTicks;
    private static float flashStrength;
    private static Vec3 eye;
    private static float eyeRadius;
    /** The funnel: the Heart under the eye, until when it is drawn (game time), in which dimension. */
    private static Vec3 funnelHeart;
    private static long funnelUntil;
    private static ResourceKey<Level> funnelLevel;
    /** The tubes: pairs of ends, their reach, until when, in which dimension. */
    private static List<Vec3> tubes = List.of();
    private static float tubeReach;
    private static long tubesUntil;
    private static ResourceKey<Level> tubesLevel;

    private AbyssesFx()
    {
    }

    static void onFx(final ArenaFxPayload payload)
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        switch (payload.kind())
        {
            case "pulsation" ->
            {
                flashTicks = Math.max(1, payload.ticks());
                flash = flashTicks;
                final Vec3 at = payload.points().isEmpty() ? null : payload.points().get(0);
                final double distance = player == null || at == null ? 0 : player.position().distanceTo(at);
                // Full flash within the pulse, a third of it from the far end of the arena
                flashStrength = (float) (distance <= payload.strength() ? 1 : Math.max(0.35, 1 - (distance - payload.strength()) / 60));
            }
            case "maelstrom" ->
            {
                eye = payload.points().isEmpty() ? null : payload.points().get(0);
                eyeRadius = payload.strength();
                final ClientLevel level = Minecraft.getInstance().level;
                if (eye != null && level != null)
                {
                    funnelHeart = payload.points().size() > 1 ? payload.points().get(1) : eye.subtract(0, 18, 0);
                    // The longest of what is known: the whole event at its start, 3 s at each reminder
                    funnelUntil = Math.max(level.dimension().equals(funnelLevel) ? funnelUntil : 0, level.getGameTime() + payload.ticks());
                    funnelLevel = level.dimension();
                }
            }
            case "maelstrom_fin" ->
            {
                eye = null;
                funnelUntil = 0;
            }
            case "courants" ->
            {
                final ClientLevel level = Minecraft.getInstance().level;
                if (level != null && payload.points().size() >= 2)
                {
                    tubes = List.copyOf(payload.points());
                    tubeReach = payload.strength();
                    tubesUntil = level.getGameTime() + payload.ticks();
                    tubesLevel = level.dimension();
                }
            }
            default ->
            {
            }
        }
    }

    private static boolean here()
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        return state != null && AbyssesGimmick.FX.equals(state.arena());
    }

    static void onTick(final ClientTickEvent.Post event)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            depth = 0;
            flash = 0;
            eye = null;
            funnelUntil = 0;
            tubesUntil = 0;
            return;
        }
        if (!Minecraft.getInstance().isPaused())
        {
            // Not tied to here(): a spectator of the arena (RouteShot, the dead) sees the whirlpool and the tubes too
            if (level.getGameTime() < funnelUntil && level.dimension().equals(funnelLevel) && eye != null)
            {
                funnel(level);
            }
            if (level.getGameTime() < tubesUntil && level.dimension().equals(tubesLevel))
            {
                tubes(level);
            }
        }
        if (!here())
        {
            depth = 0;
            flash = 0;
            return;
        }
        if (flash > 0)
        {
            flash--;
        }
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        float target = 0;
        if (AbyssesGimmick.MAELSTROM.equals(state.event()))
        {
            target = state.phase() == ArenaGimmickPayload.ACTIVE ? ACTIVE_DEPTH : state.phase() == ArenaGimmickPayload.WARNING ? WARNING_DEPTH : 0;
        }
        depth = target > depth ? Math.min(target, depth + STEP) : Math.max(target, depth - STEP);
    }

    /**
     * One tick of the funnel: {@link #ARMS} arms turning round the axis the way the server pulls, each a sheet of
     * {@link #FUNNEL_POINTS} points from {@link #FUNNEL_ABOVE_EYE} blocks over the eye (wide) down to the Heart (narrow),
     * cyan and foam white arm by arm so that the turn reads; every fifth point a bubble, every seventh a piece of
     * debris (prismarine, kelp, sand), all thrown round and in; and foam rising on the axis.
     */
    private static void funnel(final ClientLevel level)
    {
        final ParticleEngine engine = Minecraft.getInstance().particleEngine;
        final RandomSource random = level.random;
        final double top = eye.y + FUNNEL_ABOVE_EYE;
        final double bottom = funnelHeart.y + 1;
        final double topRadius = Math.min(FUNNEL_TOP_RADIUS, Math.max(8, eyeRadius * 0.8));
        final double turn = level.getGameTime() * SPIN;
        for (int arm = 0; arm < ARMS; arm++)
        {
            for (int k = 0; k < FUNNEL_POINTS; k++)
            {
                // Spread along the arm at random, so that the arms read as sheets and not as dotted lines
                final double t = (k + random.nextDouble()) / FUNNEL_POINTS;
                final double r = FUNNEL_BOTTOM_RADIUS + (topRadius - FUNNEL_BOTTOM_RADIUS) * (1 - t) * (1 - t);
                // The server pulls along (-inwards.z, inwards.x): the angle goes down, so do the arms and their twist
                final double angle = arm * (Math.PI * 2 / ARMS) - turn - t * TWIST + (random.nextDouble() - 0.5) * 0.12;
                final double cos = Math.cos(angle);
                final double sin = Math.sin(angle);
                final double x = eye.x + cos * r;
                final double z = eye.z + sin * r;
                final double y = Mth.lerp(t, top, bottom) + (random.nextDouble() * 2 - 1) * 1.2;
                // Round (half the arms' own speed, no more than 1.2 blocks a tick) and a little in, a little down
                final double round = Math.min(1.2, SPIN * r * 0.5);
                final double vx = sin * round - cos * 0.12;
                final double vz = -cos * round - sin * 0.12;
                final ParticleOptions what = k % 7 == 6 ? DEBRIS[(arm + k) % DEBRIS.length]
                  : k % 5 == 4 ? ParticleTypes.BUBBLE : arm % 2 == 0 ? CYAN : FOAM;
                spawn(engine, what, x, y, z, vx, -0.04, vz, FUNNEL_LIFE + random.nextInt(10), what instanceof DustParticleOptions ? 1F : 0.6F);
            }
        }
        for (int k = 0; k < AXIS_POINTS; k++)
        {
            final double t = random.nextDouble();
            final double angle = random.nextDouble() * Math.PI * 2;
            final double r = 1 + random.nextDouble() * 2;
            spawn(engine, FOAM, eye.x + Math.cos(angle) * r, Mth.lerp(t, bottom, top), eye.z + Math.sin(angle) * r,
              Math.sin(angle) * 0.3, 0.15, -Math.cos(angle) * 0.3, FUNNEL_LIFE, 1F);
        }
    }

    /**
     * A particle made straight by the engine (no range limit), with its speed and life imposed, and its size: {@code size}
     * times the camera's distance factor.
     */
    private static void spawn(final ParticleEngine engine, final ParticleOptions what, final double x, final double y, final double z,
      final double vx, final double vy, final double vz, final int life, final float size)
    {
        final Particle particle = engine.createParticle(what, x, y, z, vx, vy, vz);
        if (particle != null)
        {
            // The particle's constructor scrambles the speed it is given: put it back
            particle.setParticleSpeed(vx, vy, vz);
            particle.setLifetime(life);
            final Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            final double distance = Math.sqrt(camera.distanceToSqr(x, y, z));
            particle.scale(size * Mth.clamp((float) (distance / SIZE_PER_BLOCKS), SIZE_MIN, SIZE_MAX));
        }
    }

    /**
     * One tick of the tubes: {@link #TUBE_POINTS} bubbles for all of them, half along the whole tube, half within
     * {@link #TUBE_NEAR} blocks of the player's place along it; each thrown the way the water runs.
     */
    private static void tubes(final ClientLevel level)
    {
        final List<Vec3[]> list = new ArrayList<>();
        for (int i = 0; i + 1 < tubes.size(); i += 2)
        {
            list.add(new Vec3[] {tubes.get(i), tubes.get(i + 1)});
        }
        if (list.isEmpty())
        {
            return;
        }
        final RandomSource random = level.random;
        final LocalPlayer player = Minecraft.getInstance().player;
        final double spread = Math.max(0.6, tubeReach * 0.5);
        for (int n = 0; n < TUBE_POINTS; n++)
        {
            final Vec3[] tube = list.get(n % list.size());
            final Vec3 axis = tube[1].subtract(tube[0]);
            final double length = axis.length();
            final Vec3 unit = axis.scale(1 / length);
            double along = random.nextDouble() * length;
            if (n % 2 == 1 && player != null)
            {
                final double mine = player.position().subtract(tube[0]).dot(unit);
                along = Mth.clamp(mine + (random.nextDouble() * 2 - 1) * TUBE_NEAR, 0, length);
            }
            final Vec3 at = tube[0].add(unit.scale(along));
            final double x = at.x + (random.nextDouble() * 2 - 1) * spread;
            final double y = at.y + (random.nextDouble() * 2 - 1) * spread;
            final double z = at.z + (random.nextDouble() * 2 - 1) * spread;
            final ParticleOptions what = n % 8 == 0 ? ParticleTypes.BUBBLE_COLUMN_UP : ParticleTypes.BUBBLE;
            final double s = what == ParticleTypes.BUBBLE ? 4 : 0.8;
            level.addAlwaysVisibleParticle(what, true, x, y, z, unit.x * s, unit.y * s, unit.z * s);
        }
    }

    /** How near the Maelstrom's axis the camera is, 0 (outside it) to 1 (on it); 0.5 when its place is not known. */
    private static float nearness()
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (eye == null || player == null || eyeRadius <= 0)
        {
            return 0.5F;
        }
        final double dx = player.getX() - eye.x;
        final double dz = player.getZ() - eye.z;
        return (float) Math.max(0, 1 - Math.sqrt(dx * dx + dz * dz) / eyeRadius);
    }

    static void onFogColor(final ViewportEvent.ComputeFogColor event)
    {
        if (depth <= 0 && flash <= 0)
        {
            return;
        }
        final float k = depth * (0.5F + 0.5F * nearness());
        float red = event.getRed() * (1 - 0.7F * k);
        float green = event.getGreen() * (1 - 0.45F * k);
        float blue = event.getBlue() * (1 - 0.1F * k) + 0.12F * k;
        if (flash > 0)
        {
            final float f = 0.9F * flashStrength * flash / Math.max(1, flashTicks);
            red += (0.5F - red) * f;
            green += (0.95F - green) * f;
            blue += (1F - blue) * f;
        }
        event.setRed(Math.min(1, red));
        event.setGreen(Math.min(1, green));
        event.setBlue(Math.min(1, blue));
    }

    /** Whether the local player has the Heart's Favour now: its HUD line runs (ArenaZoneBonuses). */
    private static boolean favoured()
    {
        final ArenaStatePayload state = ClientArena.inArena() ? ClientArena.state() : null;
        if (state == null)
        {
            return false;
        }
        for (final ArenaStatePayload.Bonus bonus : state.bonuses())
        {
            if (ArenaZoneBonuses.HEART.equals(bonus.type()) && ClientArena.ticksLeft(bonus.ticks()) > 0)
            {
                return true;
            }
        }
        return false;
    }

    static void onRenderFog(final ViewportEvent.RenderFog event)
    {
        if (favoured())
        {
            // The Heart's Favour: the Maelstrom's darkening is gone and the water's fog pushed far back
            event.setFarPlaneDistance(Math.max(event.getFarPlaneDistance() * FAVOUR_FOG, FAVOUR_FOG_MIN));
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), event.getFarPlaneDistance() * 0.5F));
            event.setCanceled(true);
            return;
        }
        if (depth <= 0)
        {
            return;
        }
        final float keep = 1 - FOG_CLOSE * depth * (0.4F + 0.6F * nearness());
        event.setFarPlaneDistance(event.getFarPlaneDistance() * keep);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), event.getFarPlaneDistance() * 0.5F));
        event.setCanceled(true);
    }
}
