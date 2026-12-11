package fr.kodistan.interregne.client.arena.gimmick;

import fr.kodistan.interregne.arena.gimmick.JungleGimmick;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The look of the Jungle's storm: the sky darkens while it is announced and goes black while it strikes (the client
 * level's rain and thunder levels, which darken the sky without rain under a biome that has none), the fog dims with
 * it, and each bolt flashes white for a few ticks. Everything follows the event the server sends in the gimmick state:
 * nothing to put back when the storm ends or the player leaves. Picking the relic up rings a chime and names the
 * Blessing of the Fromager over the hotbar.
 */
final class JungleFx
{
    /** Darkness reached while the storm is announced, and while it strikes. */
    private static final float WARNING_DARK = 0.55F;
    private static final float ACTIVE_DARK = 1F;
    private static final float STEP = 0.04F;
    private static final float FOG_DIM = 0.6F;

    private static float dark;
    /** Whether this class set the level's weather and must bring it back to clear. */
    private static boolean touched;
    private static int flash;
    private static int flashTicks;

    private JungleFx()
    {
    }

    static void onFx(final ArenaFxPayload payload)
    {
        if (JungleGimmick.FX_BOLT.equals(payload.kind()))
        {
            flashTicks = Math.max(1, payload.ticks());
            flash = flashTicks;
        }
        else if (JungleGimmick.FX_BLESSING.equals(payload.kind()))
        {
            blessing();
        }
    }

    /** The relic picked up: a chime and the blessing's name over the hotbar, for the carrier alone. */
    private static void blessing()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null)
        {
            return;
        }
        minecraft.level.playLocalSound(player.getX(), player.getY(), player.getZ(), JungleGimmick.BLESSING_SOUND, SoundSource.PLAYERS, 1F, 1F, false);
        minecraft.gui.setOverlayMessage(Component.translatableWithFallback("interregne.arena.jungle.blessing", "Bénédiction du Fromager")
          .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
    }

    static void onTick(final ClientTickEvent.Post event)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
        {
            dark = 0;
            touched = false;
            flash = 0;
            return;
        }
        if (flash > 0)
        {
            flash--;
        }
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        float target = 0;
        if (state != null && JungleGimmick.STORM.equals(state.event()))
        {
            target = state.phase() == ArenaGimmickPayload.ACTIVE ? ACTIVE_DARK : state.phase() == ArenaGimmickPayload.WARNING ? WARNING_DARK : 0;
        }
        dark = target > dark ? Math.min(target, dark + STEP) : Math.max(target, dark - STEP);
        if (dark > 0)
        {
            level.setRainLevel(dark);
            level.setThunderLevel(dark);
            touched = true;
        }
        else if (touched)
        {
            level.setRainLevel(0);
            level.setThunderLevel(0);
            touched = false;
        }
    }

    static void onFogColor(final ViewportEvent.ComputeFogColor event)
    {
        if (dark <= 0 && flash <= 0)
        {
            return;
        }
        final float dim = 1 - FOG_DIM * dark;
        float red = event.getRed() * dim;
        float green = event.getGreen() * dim;
        float blue = event.getBlue() * dim;
        if (flash > 0)
        {
            final float k = 0.85F * flash / Math.max(1, flashTicks);
            red += (0.92F - red) * k;
            green += (0.96F - green) * k;
            blue += (1F - blue) * k;
        }
        event.setRed(red);
        event.setGreen(green);
        event.setBlue(blue);
    }
}
