package fr.kodistan.interregne.client.arena;

/** The Frenzy's id, and the arena HUD's countdowns held still for the captures. The events show on the match screen. */
public final class EventBannerHud
{
    public static final String FRENZY = "frenesie";
    /** Captures only (while UiShot runs): the countdown stays as sent, so two frames of one capture show the same figure. */
    private static boolean frozen;

    private EventBannerHud()
    {
    }

    public static void freeze(final boolean value)
    {
        frozen = value;
    }

    /** Every countdown of the arena HUD stands still while a capture runs ({@link GimmickHudLayer#ticksLeft}). */
    public static boolean frozen()
    {
        return frozen && fr.kodistan.interregne.client.dev.DevOverrides.hover != null;
    }
}
