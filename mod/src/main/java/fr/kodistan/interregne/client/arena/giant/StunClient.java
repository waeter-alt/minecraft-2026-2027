package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.arena.giant.GiantNumbers;
import fr.kodistan.interregne.network.ArenaStunPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The stuns this client was told of ({@link ArenaStunPayload}, docs/oneshot/arenes-geant-conception.md 4.4 and 4.6):
 * for the victim's own screen and inputs, and a lying player drawn flat. The forced pose is not synced by the game, so
 * it is set here on every client that sees the victim. A payload with {@code ticks = 0} ends it at once.
 */
public final class StunClient
{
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

    public static void onStun(final ArenaStunPayload payload)
    {
        final Entity entity = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(payload.entityId());
        if (payload.ticks() <= 0)
        {
            final Stun old = STUNS.remove(payload.entityId());
            if (old != null && old.lying() && entity instanceof Player player)
            {
                player.setForcedPose(null);
            }
            return;
        }
        final GiantNumbers.Tier[] tiers = GiantNumbers.Tier.values();
        final GiantNumbers.Tier tier = tiers[Math.max(0, Math.min(tiers.length - 1, payload.tier()))];
        STUNS.put(payload.entityId(), new Stun(GiantClientParts.now() + payload.ticks(), payload.ticks(), tier, payload.lying()));
        if (entity instanceof Player player)
        {
            player.setForcedPose(payload.lying() ? Pose.SWIMMING : null);
        }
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

    static void reset()
    {
        STUNS.clear();
    }
}
