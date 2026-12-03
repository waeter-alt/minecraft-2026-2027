package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaActivityPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells the server the player is active from what the player does, not from what the server sees move: with Shoulder
 * Surfing the camera turns on its own, and the player's body does not. Sends at most once a second, only in an arena.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ArenaActivitySender
{
    private static final long INTERVAL_MS = 1000;
    /** A turn of at least this many degrees is looking around, not the jitter of a still mouse. */
    private static final float TURNED_DEGREES = 1.0f;
    private static long lastSent;
    private static float lastYaw = Float.NaN;
    private static float lastPitch = Float.NaN;

    private ArenaActivitySender()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        final LocalPlayer player = mc.player;
        // Out of the arenas nobody counts the activity: no packet at all
        if (player == null || mc.level == null || !ClientArena.inArena())
        {
            lastYaw = Float.NaN;
            lastPitch = Float.NaN;
            return;
        }
        final Camera camera = mc.gameRenderer.getMainCamera();
        final float yaw = camera.getYRot();
        final float pitch = camera.getXRot();
        boolean acted = player.input.forwardImpulse != 0 || player.input.leftImpulse != 0 || player.input.jumping
          || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown();
        if (!Float.isNaN(lastYaw) && (Math.abs(Mth.wrapDegrees(yaw - lastYaw)) > TURNED_DEGREES || Math.abs(pitch - lastPitch) > TURNED_DEGREES))
        {
            acted = true;
        }
        lastYaw = yaw;
        lastPitch = pitch;
        final long now = System.currentTimeMillis();
        if (acted && now - lastSent >= INTERVAL_MS)
        {
            lastSent = now;
            PacketDistributor.sendToServer(new ArenaActivityPayload());
        }
    }
}
