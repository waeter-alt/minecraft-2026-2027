package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.match.SuiviMatch;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * The session's Influence as the match screen shows it: each gain the server sends (channel {@code influence}) chimes,
 * lights the plate up and is written on the kill or the capture that earned it; the figure rolls up to the new total.
 */
public final class InfluenceGauge
{
    /** The channel of the gains, {@code ArenaScoring.INFLUENCE_CHANNEL} on the server. */
    public static final String CHANNEL = "influence";

    private static final ResourceLocation GAIN_SOUND = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene.influence.gain");
    static final long ROLL_MS = 600;
    /** The plate stays lit this long after a gain. */
    private static final long LIT_MS = 1200;

    private static long rollFrom;
    private static long rollTo;
    private static long rollStart;
    private static long litAt = Long.MIN_VALUE / 2;
    private static long seenEntry = -1;
    /** UiShot: lit for the whole capture. */
    private static boolean held;

    private InfluenceGauge()
    {
    }

    static void onFx(final ArenaFxPayload payload)
    {
        final int amount = Math.round(payload.strength());
        if (amount <= 0)
        {
            return;
        }
        litAt = System.currentTimeMillis();
        SuiviMatch.gain(payload.kind(), amount);
        // Higher for a bigger gain
        final float pitch = 0.9F + 0.35F * Math.min(1F, amount / 36F);
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(GAIN_SOUND, SoundSource.MASTER, 0.6F, pitch,
          SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /** The figure to draw now for this total: it rolls up to a higher one, goes straight to a lower one (a new session). */
    public static long montre(final long influence)
    {
        final long now = System.currentTimeMillis();
        if (seenEntry != ClientArena.enteredAtMillis() || influence < rollTo)
        {
            seenEntry = ClientArena.enteredAtMillis();
            rollFrom = influence;
            rollTo = influence;
        }
        else if (influence > rollTo)
        {
            rollFrom = rolled(now);
            rollTo = influence;
            rollStart = now;
        }
        return rolled(now);
    }

    private static long rolled(final long now)
    {
        final float t = Math.clamp((now - rollStart) / (float) ROLL_MS, 0F, 1F);
        return rollFrom + Math.round((rollTo - rollFrom) * (1F - (1F - t) * (1F - t)));
    }

    /** Whether some was just paid. */
    public static boolean eclat()
    {
        return held || System.currentTimeMillis() - litAt < LIT_MS;
    }

    /** UiShot: the plate lit for the whole capture, or back to rest. */
    public static void demo(final boolean lit)
    {
        held = lit;
        litAt = Long.MIN_VALUE / 2;
    }

    /** Whether someone there stands in this circle, as the server counts it: from 1 under its centre to its height. */
    public static boolean inHill(final Vec3 centre, final double radius, final double height, final Vec3 at)
    {
        final double dx = at.x - centre.x;
        final double dz = at.z - centre.z;
        return dx * dx + dz * dz <= radius * radius && at.y >= centre.y - 1 && at.y <= centre.y + height;
    }
}
