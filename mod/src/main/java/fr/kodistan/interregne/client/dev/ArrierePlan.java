package fr.kodistan.interregne.client.dev;

/**
 * Background mode of the test client (system property {@code interregne.arrierePlan}, set by Gradle from the
 * environment variable {@code INTERREGNE_ARRIERE_PLAN}). The automated captures (UiShot, RouteShot, PlayDriver) run
 * while Duncan uses the PC, sometimes playing another game full screen: the client must never come to the front nor
 * take the mouse. The window is created hidden and unfocused, the mouse is never grabbed, the game never pauses for
 * lost focus, and the frame rate is capped. Captures read the main render target, so they need no visible window.
 */
public final class ArrierePlan
{
    public static final boolean ACTIF = Boolean.getBoolean("interregne.arrierePlan");
    public static final int FPS_MAX = 30;
    /** Cap while {@link ShaderBench} times frames: high enough to keep the GPU at its working clocks, bounded all the same. */
    public static final int FPS_MESURE = 240;

    private ArrierePlan()
    {
    }
}
