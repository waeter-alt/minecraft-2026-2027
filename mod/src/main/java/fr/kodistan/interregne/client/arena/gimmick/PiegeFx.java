package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.PiegeGimmick;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import java.util.Random;

/**
 * The effects of Piège on the client: during the Surge the fog flashes a cold electric blue at random, like a lab whose
 * power surges; while one holds the scientist's key, a golden tint and a few sparks of wax around oneself.
 */
final class PiegeFx
{
    private static final Random RANDOM = new Random();
    /** Ticks left of the current flash of the Surge, and of the key. */
    private static int flash;
    private static int keyTicks;

    private PiegeFx()
    {
    }

    private static boolean surging()
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        return state != null && "piege".equals(state.arena()) && PiegeGimmick.SURGE.equals(state.event())
          && state.phase() == ArenaGimmickPayload.ACTIVE;
    }

    static void onFx(final ArenaFxPayload payload)
    {
        if (PiegeGimmick.FX_KEY.equals(payload.kind()))
        {
            keyTicks = payload.ticks();
        }
    }

    static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused() || minecraft.level == null)
        {
            return;
        }
        if (flash > 0)
        {
            flash--;
        }
        else if (surging() && RANDOM.nextInt(12) == 0)
        {
            flash = 2 + RANDOM.nextInt(3);
        }
        if (keyTicks > 0)
        {
            keyTicks--;
            final Player self = minecraft.player;
            if (self != null && keyTicks % 4 == 0)
            {
                minecraft.level.addParticle(ParticleTypes.WAX_ON, self.getX() + RANDOM.nextGaussian() * 0.4, self.getY() + 0.4 + RANDOM.nextDouble() * 1.4,
                  self.getZ() + RANDOM.nextGaussian() * 0.4, 0, 0.02, 0);
            }
        }
    }

    static void onFogColor(final ViewportEvent.ComputeFogColor event)
    {
        if (flash > 0 && surging())
        {
            final int c = PiegeGimmick.SURGE_COLOR;
            event.setRed(((c >> 16) & 0xFF) / 255F);
            event.setGreen(((c >> 8) & 0xFF) / 255F);
            event.setBlue((c & 0xFF) / 255F);
        }
        else if (keyTicks > 0)
        {
            final float k = 0.25F;
            event.setRed(event.getRed() * (1 - k) + k * 1.0F);
            event.setGreen(event.getGreen() * (1 - k) + k * 0.79F);
            event.setBlue(event.getBlue() * (1 - k) + k * 0.24F);
        }
    }
}
