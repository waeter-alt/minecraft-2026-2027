package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.CroissantGimmick;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The look of the Croissant's Blizzard and of its Feu de la tour. The fog closes in while the Blizzard is announced and
 * comes down to {@link #ACTIVE_FOG} blocks while it blows, whitened, with snow lashing sideways around the player and a
 * greyer sky; the great fire taken flashes every screen warm orange. Everything follows the event the server sends in
 * the gimmick state: nothing to put back when the Blizzard ends or the player leaves.
 */
final class GlaceFx
{
    /** How far one sees as the Blizzard starts to come (strength 0), and while it blows (strength 1). */
    private static final float START_FOG = 120F;
    private static final float ACTIVE_FOG = 14F;
    private static final float STEP = 0.035F;
    private static final float SKY_GREY = 0.6F;
    /** Snowflakes added around the player each tick at full strength. */
    private static final int SNOW_PER_TICK = 28;

    /** 0 at rest, up to 1 while the Blizzard blows, about 0.4 while it is announced. */
    private static float strength;
    private static float target;
    /** Whether this class set the level's rain level and must bring it back to clear. */
    private static boolean touched;
    private static int flash;
    private static int flashTicks;
    /** The wind's direction, turning slowly, so that the snow comes from somewhere. */
    private static float wind;

    private GlaceFx()
    {
    }

    static void onFx(final ArenaFxPayload payload)
    {
        if (CroissantGimmick.FX_FIRE.equals(payload.kind()))
        {
            flashTicks = Math.max(1, payload.ticks());
            flash = flashTicks;
        }
    }

    static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null)
        {
            strength = 0;
            target = 0;
            touched = false;
            flash = 0;
            return;
        }
        if (flash > 0)
        {
            flash--;
        }
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        target = 0;
        if (state != null && CroissantGimmick.BLIZZARD.equals(state.event()))
        {
            target = state.phase() == ArenaGimmickPayload.ACTIVE ? 1F : state.phase() == ArenaGimmickPayload.WARNING ? 0.4F : 0;
        }
        strength = target > strength ? Math.min(target, strength + STEP) : Math.max(target, strength - STEP);
        if (strength > 0)
        {
            level.setRainLevel(strength * SKY_GREY);
            touched = true;
            snow(level, minecraft.player);
        }
        else if (touched)
        {
            level.setRainLevel(0);
            touched = false;
        }
    }

    /** Snow lashed along the wind around the player, more of it as the Blizzard strengthens. */
    private static void snow(final ClientLevel level, final LocalPlayer player)
    {
        if (player == null || minecraftPaused())
        {
            return;
        }
        final RandomSource random = level.random;
        wind += 0.004F;
        final float dx = Mth.cos(wind);
        final float dz = Mth.sin(wind);
        final int count = Math.round(SNOW_PER_TICK * strength * strength);
        for (int i = 0; i < count; i++)
        {
            final double x = player.getX() + (random.nextDouble() - 0.5) * 24 - dx * 6;
            final double y = player.getY() + random.nextDouble() * 10 - 2;
            final double z = player.getZ() + (random.nextDouble() - 0.5) * 24 - dz * 6;
            final double speed = 0.5 + random.nextDouble() * 0.4;
            level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, dx * speed, -0.15 - random.nextDouble() * 0.1, dz * speed);
        }
    }

    private static boolean minecraftPaused()
    {
        return Minecraft.getInstance().isPaused();
    }

    static void onFog(final ViewportEvent.RenderFog event)
    {
        if (strength <= 0)
        {
            return;
        }
        final float far = Mth.lerp(Math.min(1F, strength), START_FOG, ACTIVE_FOG);
        if (event.getFarPlaneDistance() > far)
        {
            event.setNearPlaneDistance(0);
            event.setFarPlaneDistance(far);
            event.setCanceled(true);
        }
    }

    static void onFogColor(final ViewportEvent.ComputeFogColor event)
    {
        if (strength <= 0 && flash <= 0)
        {
            return;
        }
        float red = event.getRed();
        float green = event.getGreen();
        float blue = event.getBlue();
        if (strength > 0)
        {
            final float k = 0.8F * strength;
            red += (0.86F - red) * k;
            green += (0.9F - green) * k;
            blue += (0.96F - blue) * k;
        }
        if (flash > 0)
        {
            final float k = 0.75F * flash / Math.max(1, flashTicks);
            red += (1F - red) * k;
            green += (0.55F - green) * k;
            blue += (0.18F - blue) * k;
        }
        event.setRed(red);
        event.setGreen(green);
        event.setBlue(blue);
    }
}
