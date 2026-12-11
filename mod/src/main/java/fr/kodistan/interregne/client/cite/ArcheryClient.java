package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.jeux.ArcheryActionPayload;
import fr.kodistan.interregne.cite.jeux.ArcheryLockPayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The shooter's side of a game at the archery range: while the server holds them on the pas de tir, their steps, jumps and
 * sneaking are cancelled and the view stays in first person; aiming, shooting and the pause menu still work. Holding Shift
 * for {@link #QUIT_TICKS} ticks gives the game up (a bar shows how long is left). Everything is reset when the server sets
 * the player free, when they log out (the server fell or kicked them mid-game) and when they change level, so no one is
 * ever left stuck in the next world.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ArcheryClient
{
    /** Ticks Shift must be held to give the game up (1.5 s). */
    public static final int QUIT_TICKS = 30;

    private static boolean locked;
    @Nullable
    private static CameraType before;
    private static int shiftHeld;
    private static boolean quitSent;
    /** Dev only (UiShot): freezes the game as locked with Shift held this long, never sending QUIT. */
    @Nullable
    private static Integer devHold;

    private ArcheryClient()
    {
    }

    public static boolean locked()
    {
        return locked;
    }

    /** Dev hook for UiShot: a locked shooter holding Shift for {@code ticks} (kept under QUIT_TICKS); null stops it. */
    public static void devHold(@Nullable final Integer ticks)
    {
        devHold = ticks == null ? null : Math.min(ticks, QUIT_TICKS - 1);
        if (devHold == null)
        {
            reset();
        }
        else
        {
            locked = true;
            shiftHeld = devHold;
            quitSent = true;
        }
    }

    public static void receive(final ArcheryLockPayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (payload.locked())
        {
            if (!locked)
            {
                before = mc.options.getCameraType();
            }
            locked = true;
            shiftHeld = 0;
            quitSent = false;
            if (mc.player != null)
            {
                mc.player.setDeltaMovement(0, 0, 0);
                mc.player.setYRot(payload.yaw());
                mc.player.setYHeadRot(payload.yaw());
            }
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        else
        {
            reset();
        }
    }

    /** Back to normal: the view the player had before the game, nothing held. */
    private static void reset()
    {
        if (locked && before != null)
        {
            Minecraft.getInstance().options.setCameraType(before);
        }
        locked = false;
        devHold = null;
        before = null;
        shiftHeld = 0;
        quitSent = false;
    }

    @SubscribeEvent
    public static void onInput(final MovementInputUpdateEvent event)
    {
        if (!locked)
        {
            return;
        }
        final Input input = event.getInput();
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (!locked)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
        {
            reset();
            return;
        }
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON)
        {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (devHold != null)
        {
            shiftHeld = devHold;
            return;
        }
        if (mc.screen == null && mc.options.keyShift.isDown())
        {
            shiftHeld++;
            if (shiftHeld >= QUIT_TICKS && !quitSent)
            {
                quitSent = true;
                PacketDistributor.sendToServer(new ArcheryActionPayload(-1, ArcheryActionPayload.QUIT));
            }
        }
        else
        {
            shiftHeld = 0;
        }
    }

    /** While Shift is held: a bar above the hotbar, full when the game is given up. */
    @SubscribeEvent
    public static void onRenderGui(final RenderGuiEvent.Post event)
    {
        if (!locked || shiftHeld <= 0)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final GuiGraphics graphics = event.getGuiGraphics();
        final Component label = Component.literal("Abandonner la partie…");
        final int width = Math.max(90, mc.font.width(label) + 8);
        final int x = (graphics.guiWidth() - width) / 2;
        // The plate's bottom (y + 22) stays above the vanilla action bar (guiHeight - 68), where the game writes Time / Score.
        final int y = graphics.guiHeight() - 100;
        Ui.plate(graphics, x - 4, y - 4, x + width + 4, y + 22, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
        graphics.drawString(mc.font, label, x + (width - mc.font.width(label)) / 2, y, Palette.INK, false);
        Ui.progressBar(graphics, x, y + 11, width, 5, Math.min(1f, shiftHeld / (float) QUIT_TICKS), Palette.RED, Palette.EDGE);
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        reset();
    }

    /** A respawn or a change of dimension: a new player, never held. */
    @SubscribeEvent
    public static void onClone(final ClientPlayerNetworkEvent.Clone event)
    {
        reset();
    }
}
