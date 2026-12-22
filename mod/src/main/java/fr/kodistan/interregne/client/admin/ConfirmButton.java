package fr.kodistan.interregne.client.admin;

import net.minecraft.Util;
import org.jetbrains.annotations.Nullable;

/**
 * The two-click guard of every irreversible admin button: the first click arms it (red, « Confirmer · … »), the second
 * one acts. It disarms by itself after {@link #ARM_MS}, or at any click elsewhere. One button armed at a time. It only
 * saves from a slip of the mouse: the server checks the operator anyway.
 */
final class ConfirmButton
{
    static final long ARM_MS = 4000;

    @Nullable
    private String armed;
    private long armedAt;

    boolean armed(final String key)
    {
        return key.equals(armed) && Util.getMillis() - armedAt < ARM_MS;
    }

    void arm(final String key)
    {
        armed = key;
        armedAt = Util.getMillis();
    }

    void disarm()
    {
        armed = null;
    }

    /** Captures only: this button armed as after a first click, for as long as the capture takes. */
    void armForCapture(final String key)
    {
        armed = key;
        armedAt = Util.getMillis() + 600_000;
    }
}
