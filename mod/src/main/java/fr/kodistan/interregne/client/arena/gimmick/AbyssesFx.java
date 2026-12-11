package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.AbyssesGimmick;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.BlockParticleOption;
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

import java.util.ArrayList;
import java.util.List;

/**
 * The look of the Abysses' gimmick. While the Maelstrom is announced, then active, the water turns a deeper blue and
 * closes in (the more the nearer its axis), so that one sees it coming and feels it pulling; at each capture of the
 * Heart, a cyan flash for everyone, stronger the closer one is to the pulse.
 * <p>
 * Drawn here, from what the server sends now and then, never particle by particle over the network
 * (mod/docs/arenes-retours-1/7-8-abysses.md): the Maelstrom's funnel (3 arms of bubbles and whirling debris, from under
 * the dome down to the Heart, {@link #FUNNEL_POINTS} a tick) and the currents' tubes (bubbles streaming the way the
 * water runs, {@link #TUBE_POINTS} a tick for all of them, thicker near the player). Both go through
 * {@code addAlwaysVisibleParticle} with the range ignored: a plain particle is dropped past 32 blocks of the camera, and
 * the whirlpool must be seen from the bells. Everything follows the gimmick state and the payloads the server sends,
 * and lapses on its own: nothing to put back when the arena closes.
 */
final class AbyssesFx
{
    private static final float WARNING_DEPTH = 0.45F;
    private static final float ACTIVE_DEPTH = 1F;
    private static final float STEP = 0.03F;
    /** Share of the fog distance taken away at full depth, right on the Maelstrom's axis. */
    private static final float FOG_CLOSE = 0.55F;

    /** Funnel: arms, points per arm and tick (36 in all), radius at the top and at the bottom, height over the eye. */
    private static final int ARMS = 3;
    private static final int FUNNEL_POINTS = 12;
    private static final double FUNNEL_TOP_RADIUS = 40;
    private static final double FUNNEL_BOTTOM_RADIUS = 2;
    private static final double FUNNEL_ABOVE_EYE = 12;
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
     * One tick of the funnel: {@link #ARMS} arms turning round the axis, each a line of {@link #FUNNEL_POINTS} points from
     * {@link #FUNNEL_ABOVE_EYE} blocks over the eye (wide) down to the Heart (narrow); every fourth point is a piece of
     * debris (prismarine, kelp, sand), the rest bubbles, all thrown round and in.
     */
    private static void funnel(final ClientLevel level)
    {
        final RandomSource random = level.random;
        final double top = eye.y + FUNNEL_ABOVE_EYE;
        final double bottom = funnelHeart.y + 1;
        final double topRadius = Math.min(FUNNEL_TOP_RADIUS, Math.max(8, eyeRadius * 0.8));
        final double turn = level.getGameTime() * 0.12;
        for (int arm = 0; arm < ARMS; arm++)
        {
            for (int k = 0; k < FUNNEL_POINTS; k++)
            {
                // Spread along the arm at random, so that the arms read as sheets and not as dotted lines
                final double t = (k + random.nextDouble()) / FUNNEL_POINTS;
                final double r = FUNNEL_BOTTOM_RADIUS + (topRadius - FUNNEL_BOTTOM_RADIUS) * (1 - t) * (1 - t);
                final double angle = turn + arm * (Math.PI * 2 / ARMS) + t * 5;
                final double x = eye.x + Math.cos(angle) * r;
                final double z = eye.z + Math.sin(angle) * r;
                final double y = Mth.lerp(t, top, bottom);
                // Round (counter-clockwise like the server's pull) and a little in
                final double vx = -Math.sin(angle) * 0.6 - Math.cos(angle) * 0.15;
                final double vz = Math.cos(angle) * 0.6 - Math.sin(angle) * 0.15;
                final ParticleOptions what = k % 4 == 3 ? DEBRIS[(arm + k) % DEBRIS.length] : ParticleTypes.BUBBLE;
                // The bubble scales its start speed by 0.2: thrown five times faster to move as much as the debris
                final double s = what == ParticleTypes.BUBBLE ? 5 : 1;
                level.addAlwaysVisibleParticle(what, true, x, y, z, vx * s, -0.05 * s, vz * s);
            }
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

    static void onRenderFog(final ViewportEvent.RenderFog event)
    {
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
