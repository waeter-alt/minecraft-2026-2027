package fr.kodistan.interregne.client.arena.giant;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.network.ArenaGiantInputPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * The giant's inputs (docs/oneshot/arenes-geant-conception.md, 4.4). The client only sends intentions, the server
 * decides everything.
 * <ul>
 *     <li>Attack: the vanilla one is always cancelled in silence. The game repeats it every tick while a block is aimed
 *     at ({@code continueAttack}), so the sweep is sent on the key's press only: one click, one sweep.</li>
 *     <li>Use: cancelled, except on an airdrop crate (opened as usual) or crouching on a block (a door, a lever, with
 *     the empty hand). Otherwise its rising edge sends CHARGE, and its falling edge RELEASE, only after a CHARGE was
 *     sent (also when a screen opens or the Rage ends mid-charge).</li>
 *     <li>The wheel and the keys 1 to 9 are held: the empty slot the server chose stays selected.</li>
 * </ul>
 */
public final class GiantInput
{
    /** The use key was down last tick. */
    private static boolean useWasDown;
    /** A CHARGE went out and its RELEASE has not. */
    private static boolean chargeSent;

    private GiantInput()
    {
    }

    /** Called once from the mod constructor on a client. */
    public static void register(final IEventBus modBus)
    {
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, GiantInput::onInteraction);
        NeoForge.EVENT_BUS.addListener(InputEvent.MouseButton.Pre.class, GiantInput::onMouseButton);
        NeoForge.EVENT_BUS.addListener(InputEvent.Key.class, GiantInput::onKey);
        NeoForge.EVENT_BUS.addListener(InputEvent.MouseScrollingEvent.class, GiantInput::onScroll);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> reset());
    }

    /** The player is under the Rage: its scale modifier, a synced attribute, is the only sign a client gets. */
    public static boolean isGiant(@Nullable final Player player)
    {
        if (player == null)
        {
            return false;
        }
        final AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        return scale != null && scale.getModifier(ArenaBonuses.RAGE_SIZE) != null;
    }

    @Nullable
    private static LocalPlayer localGiant()
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        return player != null && isGiant(player) && !player.isSpectator() ? player : null;
    }

    /** The world is in front of the player: no screen, no overlay, the mouse grabbed. */
    private static boolean playing(final Minecraft mc)
    {
        return mc.screen == null && mc.getOverlay() == null && mc.mouseHandler.isMouseGrabbed();
    }

    /** The two cases where the use key keeps its vanilla meaning and charges nothing (4.4, 0.7). */
    private static boolean plainUse(final Minecraft mc, final LocalPlayer player)
    {
        final HitResult hit = mc.hitResult;
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof ArenaCrateEntity)
        {
            return true;
        }
        return player.isShiftKeyDown() && hit != null && hit.getType() == HitResult.Type.BLOCK;
    }

    private static void onInteraction(final InputEvent.InteractionKeyMappingTriggered event)
    {
        final LocalPlayer player = localGiant();
        if (player == null)
        {
            return;
        }
        if (event.isAttack() || event.isUseItem() && !plainUse(Minecraft.getInstance(), player))
        {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    private static void onMouseButton(final InputEvent.MouseButton.Pre event)
    {
        if (event.getAction() == GLFW.GLFW_PRESS)
        {
            attackPressed(InputConstants.Type.MOUSE.getOrCreate(event.getButton()));
        }
    }

    private static void onKey(final InputEvent.Key event)
    {
        if (event.getAction() == GLFW.GLFW_PRESS)
        {
            attackPressed(InputConstants.getKey(event.getKey(), event.getScanCode()));
        }
    }

    private static void attackPressed(final InputConstants.Key key)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (localGiant() != null && playing(mc) && mc.options.keyAttack.isActiveAndMatches(key))
        {
            send(ArenaGiantInputPayload.SWEEP);
        }
    }

    private static void onScroll(final InputEvent.MouseScrollingEvent event)
    {
        if (Minecraft.getInstance().screen == null && localGiant() != null)
        {
            event.setCanceled(true);
        }
    }

    /**
     * Start of the client tick, before the game reads its key mappings: the hotbar keys are emptied here, and the use
     * key's edges become CHARGE and RELEASE.
     */
    private static void tick()
    {
        final Minecraft mc = Minecraft.getInstance();
        final LocalPlayer player = localGiant();
        if (player == null)
        {
            if (chargeSent && mc.player != null && mc.getConnection() != null)
            {
                send(ArenaGiantInputPayload.RELEASE);
            }
            reset();
            return;
        }
        if (mc.screen == null)
        {
            for (final KeyMapping slot : mc.options.keyHotbarSlots)
            {
                while (slot.consumeClick())
                {
                    // Held: the empty slot the server chose stays selected
                }
            }
        }
        final boolean down = mc.options.keyUse.isDown() && playing(mc);
        if (down && !useWasDown && !plainUse(mc, player))
        {
            send(ArenaGiantInputPayload.CHARGE);
            chargeSent = true;
        }
        else if (!down && chargeSent)
        {
            send(ArenaGiantInputPayload.RELEASE);
            chargeSent = false;
        }
        useWasDown = down;
    }

    private static void send(final int action)
    {
        PacketDistributor.sendToServer(new ArenaGiantInputPayload(action));
    }

    private static void reset()
    {
        useWasDown = false;
        chargeSent = false;
    }
}
