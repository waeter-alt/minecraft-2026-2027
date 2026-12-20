package fr.kodistan.interregne.client.dev;

import org.lwjgl.glfw.GLFW;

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

    /**
     * Set by {@link MusicProbe} for its run: the sound engine then plays the music category for nobody, at -80 dB, so that its
     * volumes and its loops can be measured. A hidden client stays inaudible.
     */
    private static volatile boolean sondeMusique;

    private ArrierePlan()
    {
    }

    static void sonderLaMusique()
    {
        sondeMusique = true;
    }

    /**
     * Whether this client makes no sound at all: the engine then drops every track before playing it.
     */
    public static boolean muet()
    {
        return ACTIF && !sondeMusique;
    }

    /**
     * Resizes the window for a capture without ever showing it. glfwRestoreWindow is a ShowWindow(SW_RESTORE) on
     * Windows: it made a hidden client visible, and could take the focus. It is only needed to leave a maximized or
     * minimized window, which a hidden window never is.
     */
    public static void redimensionner(final long handle, final int width, final int height)
    {
        final boolean visible = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_VISIBLE) == GLFW.GLFW_TRUE;
        if (visible && (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE
            || GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE))
        {
            GLFW.glfwRestoreWindow(handle);
        }
        GLFW.glfwSetWindowSize(handle, width, height);
    }
}
