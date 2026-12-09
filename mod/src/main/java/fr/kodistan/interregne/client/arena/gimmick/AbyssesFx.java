package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.AbyssesGimmick;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The look of the Abysses' gimmick. While the Maelstrom is announced, then active, the water turns a deeper blue and
 * closes in (the more the nearer its axis), so that one sees it coming and feels it pulling; at each capture of the
 * Heart, a cyan flash for everyone, stronger the closer one is to the pulse. Everything follows the gimmick state and
 * the payloads the server sends: nothing to put back when the arena closes.
 */
final class AbyssesFx
{
    private static final float WARNING_DEPTH = 0.45F;
    private static final float ACTIVE_DEPTH = 1F;
    private static final float STEP = 0.03F;
    /** Share of the fog distance taken away at full depth, right on the Maelstrom's axis. */
    private static final float FOG_CLOSE = 0.55F;

    private static float depth;
    private static int flash;
    private static int flashTicks;
    private static float flashStrength;
    private static Vec3 eye;
    private static float eyeRadius;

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
            }
            case "maelstrom_fin" -> eye = null;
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
        if (Minecraft.getInstance().level == null || !here())
        {
            depth = 0;
            flash = 0;
            eye = null;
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
