package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.arena.giant.GiantNumbers;
import fr.kodistan.interregne.network.ArenaStunPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The stuns this client was told of ({@link ArenaStunPayload}, docs/oneshot/arenes-geant-conception.md 4.4 and 4.6):
 * for the victim's own screen and inputs, and a lying player drawn flat. The forced pose is not synced by the game, so
 * it is set here on every client that sees the victim. A payload with {@code ticks = 0} ends it at once.
 * <p>
 * The server already applies the slowness and the jump attribute; the inputs held here only spare the victim a jump or
 * a step that the server would take back. Lying, nothing moves, not even the view.
 */
public final class StunClient
{
    /**
     * Sensitivity that makes {@code MouseHandler.turnPlayer} turn by nothing: its factor is {@code (s × 0.6 + 0.2)³}.
     * 0 would still leave the slowest turn.
     */
    private static final double FROZEN_SENSITIVITY = -(double) 0.2F / (double) 0.6F;

    /**
     * @param until client game time at which it ends
     * @param total its length when received, for the fade
     */
    public record Stun(long until, int total, GiantNumbers.Tier tier, boolean lying)
    {
    }

    private static final Map<Integer, Stun> STUNS = new ConcurrentHashMap<>();

    private StunClient()
    {
    }

    /** From {@link GiantClientParts#register}, on a client only. */
    public static void register(final IEventBus modBus)
    {
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, StunClient::holdInputs);
        NeoForge.EVENT_BUS.addListener(CalculatePlayerTurnEvent.class, StunClient::holdView);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        StunScreen.register(modBus);
    }

    public static void onStun(final ArenaStunPayload payload)
    {
        final Entity entity = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(payload.entityId());
        if (payload.ticks() <= 0)
        {
            final Stun old = STUNS.remove(payload.entityId());
            if (old != null && old.lying() && entity instanceof Player player)
            {
                lie(player, false);
            }
            return;
        }
        final GiantNumbers.Tier[] tiers = GiantNumbers.Tier.values();
        final GiantNumbers.Tier tier = tiers[Math.max(0, Math.min(tiers.length - 1, payload.tier()))];
        STUNS.put(payload.entityId(), new Stun(GiantClientParts.now() + payload.ticks(), payload.ticks(), tier, payload.lying()));
        if (entity instanceof Player player)
        {
            lie(player, payload.lying());
        }
    }

    /**
     * The forced pose alone waits for the next {@code Player.updatePlayerPose}: the pose and the box (so the eye height the
     * camera follows) are set at once, as {@code ArenaStun.lieDown} does on the server. Standing under a low ceiling, the
     * next tick crouches or keeps it swimming.
     */
    private static void lie(final Player player, final boolean lying)
    {
        player.setForcedPose(lying ? Pose.SWIMMING : null);
        player.setPose(lying ? Pose.SWIMMING : Pose.STANDING);
        player.refreshDimensions();
    }

    /** The entity's stun, null when none or over. */
    @Nullable
    public static Stun get(final int entityId)
    {
        final Stun stun = STUNS.get(entityId);
        return stun == null || GiantClientParts.now() >= stun.until() ? null : stun;
    }

    /** The local player's own stun, null when none. */
    @Nullable
    public static Stun local()
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : get(mc.player.getId());
    }

    /** Ticks of stun left, 0 when none. */
    public static int ticksLeft(final int entityId)
    {
        final Stun stun = get(entityId);
        return stun == null ? 0 : (int) Math.max(0, stun.until() - GiantClientParts.now());
    }

    private static void holdInputs(final MovementInputUpdateEvent event)
    {
        final Stun stun = local();
        if (stun == null)
        {
            return;
        }
        final Input input = event.getInput();
        input.jumping = false;
        if (stun.lying())
        {
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.shiftKeyDown = false;
        }
    }

    private static void holdView(final CalculatePlayerTurnEvent event)
    {
        final Stun stun = local();
        if (stun != null && stun.lying())
        {
            event.setMouseSensitivity(FROZEN_SENSITIVITY);
            event.setCinematicCameraEnabled(false);
        }
    }

    /**
     * Stuns over by time are dropped and a lying player stands up, even if the end payload never came; a player who came
     * into view after the payload is laid down here.
     */
    private static void tick()
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || STUNS.isEmpty())
        {
            return;
        }
        final long now = GiantClientParts.now();
        for (final Iterator<Map.Entry<Integer, Stun>> it = STUNS.entrySet().iterator(); it.hasNext(); )
        {
            final Map.Entry<Integer, Stun> entry = it.next();
            final Stun stun = entry.getValue();
            final Entity entity = mc.level.getEntity(entry.getKey());
            if (now >= stun.until())
            {
                it.remove();
                if (stun.lying() && entity instanceof Player player)
                {
                    lie(player, false);
                }
            }
            else if (stun.lying() && entity instanceof Player player && player.getForcedPose() != Pose.SWIMMING)
            {
                lie(player, true);
            }
        }
    }

    /** Leaving the world ({@link GiantClientParts#reset}): nothing kept, the local player stands up. */
    static void reset()
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player != null)
        {
            final Stun stun = STUNS.get(mc.player.getId());
            if (stun != null && stun.lying())
            {
                lie(mc.player, false);
            }
        }
        STUNS.clear();
    }
}
