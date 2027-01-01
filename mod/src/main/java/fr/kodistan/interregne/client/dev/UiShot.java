package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Properties;
import java.util.stream.Stream;

/**
 * Dev-only screen capture, so screens can be checked without anyone at the keyboard.
 * <p>
 * Drop {@code uishot/request.properties} in the client's game directory:
 * <pre>
 * world=SandboxV2            (optional: opened from the title screen when no world is loaded)
 * screen=hub:intendance,block:all (what to capture, see {@link UiScenarios}; "list" only reports the building types,
 *                                  "none" only opens the world, "menu" captures the FancyMenu-styled vanilla menus:
 *                                  title screen without a world, title + pause screen with one)
 * only=intendance-short           (optional: comma-separated target names to keep)
 * sizes=1553x1011@4,854x480@2     (optional: window size and GUI scale per capture)
 * hover=x,y                       (optional: forced mouse position in GUI pixels, default off-screen)
 * quit=true                       (optional: close the game once done; default true for a hidden client, see
 *                                  {@link ArrierePlan}, unless screen=none, which opens a world for what comes next)
 * </pre>
 * Each target is captured at each size into {@code uishot/out/<target>_<w>x<h>_s<scale>.png}, then
 * {@code uishot/done.txt} lists the files and any error. The window and GUI scale are put back afterwards.
 * Fake data comes from {@link DevOverrides}, which nothing sets outside a capture.
 * <p>
 * The tutorial is suspended for the whole run.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class UiShot
{
    private static final String DEFAULT_SIZES = "1553x1011@4,1553x1011@2,854x480@2";
    private static final int SETTLE_TICKS = 8;
    private static final int LOAD_TIMEOUT_TICKS = 20 * 120;

    private enum Phase
    {
        IDLE, LOADING, APPLY, WAIT, DONE
    }

    private record Size(int width, int height, int scale)
    {
    }

    private record Job(UiScenarios.Target target, Size size)
    {
    }

    private static Phase phase = Phase.IDLE;
    private static int ticks;
    private static String world;
    private static String screen;
    private static List<String> only;
    /** Commands run on the integrated server once the colony is there ({colony} = its id), to set up a test world. */
    private static List<String> commands = List.of();
    private static final List<Size> sizes = new ArrayList<>();
    private static boolean worldAsked;
    private static boolean protectedPlayer;
    private static final List<Job> jobs = new ArrayList<>();
    private static int jobIndex;
    private static final List<String> report = new ArrayList<>();
    private static int savedWidth;
    private static int savedHeight;
    private static int savedScale;
    private static IColonyView colony;
    /** The arena's dimension the commands lead to, empty for none. */
    private static String arenaAsked = "";
    private static int problems;
    private static boolean quit;
    private static boolean savedSuspended;
    /** The mouse position asked for ({@code hover=}): a tutorial target moves the mouse onto what it reads, then back. */
    @Nullable
    private static int[] baseHover;

    @SubscribeEvent
    public static void onScreenRender(final ScreenEvent.Render.Pre event)
    {
        LayoutProbe.layer(1);
    }

    @SubscribeEvent
    public static void onHudRender(final RenderGuiEvent.Pre event)
    {
        LayoutProbe.layer(0);
    }

    /** Frames drawn so far: a capture waits for frames drawn after its resize (Rejeu). */
    private static int frames;

    @SubscribeEvent
    public static void onFrameEnd(final RenderFrameEvent.Post event)
    {
        frames++;
    }

    private UiShot()
    {
    }

    private static Path dir()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("uishot");
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        ticks++;
        try
        {
            switch (phase)
            {
                case IDLE ->
                {
                    if (ticks % 20 == 0 && Files.exists(dir().resolve("request.properties")))
                    {
                        start(mc);
                    }
                }
                case LOADING -> load(mc);
                case APPLY -> apply(mc);
                case WAIT -> capture(mc);
                case DONE -> finish(mc);
            }
        }
        catch (final Exception e)
        {
            final String where = phase == Phase.APPLY || phase == Phase.WAIT ? " at " + jobs.get(jobIndex).target().name() : "";
            report.add("ERROR" + where + " " + e);
            // An error is a problem too: a request whose targets could not even be listed must not end on "0 problems"
            problems++;
            InterregneMod.LOGGER.error("UiShot failed", e);
            // One broken screen does not stop the others
            if (phase == Phase.APPLY || phase == Phase.WAIT)
            {
                UiScenarios.endTarget();
                jobIndex++;
                ticks = 0;
                phase = Phase.APPLY;
            }
            else
            {
                phase = Phase.DONE;
            }
        }
    }

    private static void start(final Minecraft mc) throws IOException
    {
        final Path request = dir().resolve("request.properties");
        final Properties props = new Properties();
        try (var reader = Files.newBufferedReader(request, StandardCharsets.UTF_8))
        {
            props.load(reader);
        }
        Files.delete(request);
        Files.deleteIfExists(dir().resolve("done.txt"));
        final Path out = dir().resolve("out");
        if (Files.exists(out))
        {
            try (Stream<Path> files = Files.list(out))
            {
                for (final Path file : files.toList())
                {
                    Files.delete(file);
                }
            }
        }
        Files.createDirectories(out);

        report.clear();
        jobs.clear();
        sizes.clear();
        jobIndex = 0;
        problems = 0;
        colony = null;
        world = props.getProperty("world", "").trim();
        screen = props.getProperty("screen", "hub:intendance").trim();
        only = props.containsKey("only") ? List.of(props.getProperty("only").replace(" ", "").split(",")) : null;
        worldAsked = false;
        protectedPlayer = false;
        quit = Boolean.parseBoolean(props.getProperty("quit", String.valueOf(ArrierePlan.ACTIF && !screen.equals("none"))).trim());
        commands = props.containsKey("commands") ? List.of(props.getProperty("commands").split(";")) : List.of();
        final String[] hover = props.getProperty("hover", "-1000,-1000").split(",");
        DevOverrides.hover = new int[] {Integer.parseInt(hover[0].trim()), Integer.parseInt(hover[1].trim())};
        baseHover = DevOverrides.hover;
        for (final String spec : props.getProperty("sizes", DEFAULT_SIZES).split(","))
        {
            final String[] parts = spec.trim().split("[x@]");
            sizes.add(new Size(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
        }

        final Window window = mc.getWindow();
        savedWidth = window.getWidth();
        savedHeight = window.getHeight();
        savedScale = mc.options.guiScale().get();
        // The same framing whatever the last player turned the view to; a driven client (screen=none) plays as a player
        fr.kodistan.interregne.client.camera.OrientationVue.ignorer(!screen.equals("none"));
        // No tutorial bubble, card or arrow over the captures
        savedSuspended = ClientTutorial.suspended();
        ClientTutorial.setSuspended(true);
        arenaAsked = "";
        ticks = 0;
        phase = Phase.LOADING;
    }

    private static void load(final Minecraft mc)
    {
        if (ticks > LOAD_TIMEOUT_TICKS)
        {
            report.add("ERROR timed out waiting for the world and the colony");
            phase = Phase.DONE;
            return;
        }
        if (screen.equals("menu") && world.isEmpty())
        {
            if (mc.level == null && mc.getOverlay() == null && mc.screen instanceof TitleScreen)
            {
                queue(menuTargets(false));
            }
            return;
        }
        if (mc.level == null || mc.player == null)
        {
            if (!world.isEmpty() && !worldAsked && mc.getOverlay() == null && mc.screen instanceof TitleScreen)
            {
                worldAsked = true;
                mc.createWorldOpenFlows().openWorld(world, () -> mc.setScreen(new TitleScreen()));
            }
            return;
        }
        if (!protectedPlayer || mc.player.isDeadOrDying())
        {
            // Before anything else: a mob could kill the player while the colony loads (SandboxV2 has slimes). A dead
            // player is respawned first, and the new one protected on a later tick.
            protectedPlayer = !mc.player.isDeadOrDying();
            UiScenarios.protectPlayer();
        }
        // The arenas' test world has no town, and their screens need none
        final boolean arena = Stream.of(screen.split(",")).allMatch(spec -> spec.trim().startsWith("arene-"));
        if (!arena && (colony == null || colony.getTownHall() == null))
        {
            colony = IColonyManager.getInstance().getClosestColonyView(mc.level, mc.player.blockPosition());
            if (colony != null && colony.getTownHall() != null)
            {
                // Let the rest of the colony data and the HUD arrive
                ticks = LOAD_TIMEOUT_TICKS - 60;
            }
            return;
        }
        if (!commands.isEmpty() && mc.getSingleplayerServer() != null)
        {
            final var server = mc.getSingleplayerServer();
            final List<String> run = commands.stream().map(c -> c.trim().replace("{colony}", colony == null ? "0" : String.valueOf(colony.getID()))).toList();
            commands = List.of();
            server.execute(() -> run.forEach(c -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c)));
            report.add("Commands: " + run);
            // Let the new buildings reach the colony view, or an arena open
            ticks = arena ? 0 : LOAD_TIMEOUT_TICKS - 100;
            arenaAsked = arena ? "arene_" + run.getLast().substring(run.getLast().lastIndexOf(' ') + 1) : "";
            return;
        }
        if (arena && (arenaAsked.isEmpty() || mc.level.dimension().location().getPath().equals(arenaAsked)) && ticks < LOAD_TIMEOUT_TICKS - 160)
        {
            // In it: time for its chunks to be drawn
            ticks = LOAD_TIMEOUT_TICKS - 160;
        }
        if (ticks < LOAD_TIMEOUT_TICKS - 1)
        {
            return;
        }
        if (screen.equals("none"))
        {
            // Only open the world, for a gameplay scenario
            report.add("World open");
            phase = Phase.DONE;
            return;
        }
        if (screen.equals("list"))
        {
            report.add("Building types: " + UiScenarios.buildingTypes(colony));
            phase = Phase.DONE;
            return;
        }
        queue(screen.equals("menu") ? menuTargets(true) : UiScenarios.targets(screen, colony));
    }

    private static void queue(final List<UiScenarios.Target> targets)
    {
        for (final UiScenarios.Target target : targets)
        {
            if (only != null && !only.contains(target.name()))
            {
                continue;
            }
            for (final Size size : sizes)
            {
                jobs.add(new Job(target, size));
            }
        }
        InterregneMod.LOGGER.info("UiShot: {} captures of {}", jobs.size(), screen);
        ticks = 0;
        phase = Phase.APPLY;
    }

    // FancyMenu loads layout images and runs its animations a moment after the screen opens
    private static List<UiScenarios.Target> menuTargets(final boolean inWorld)
    {
        final Minecraft mc = Minecraft.getInstance();
        final List<UiScenarios.Target> targets = new ArrayList<>();
        targets.add(new UiScenarios.Target("title", 40, () -> mc.setScreen(new TitleScreen())));
        if (inWorld)
        {
            targets.add(new UiScenarios.Target("pause", 40, () -> mc.setScreen(new PauseScreen(true))));
        }
        return targets;
    }

    private static void apply(final Minecraft mc)
    {
        if (jobIndex >= jobs.size())
        {
            phase = Phase.DONE;
            return;
        }
        final Job job = jobs.get(jobIndex);
        final Window window = mc.getWindow();
        if (window.getWidth() != job.size().width() || window.getHeight() != job.size().height())
        {
            ArrierePlan.redimensionner(window.getWindow(), job.size().width(), job.size().height());
        }
        mc.options.guiScale().set(job.size().scale());
        mc.resizeDisplay();
        final int[] hover = baseHover;
        DevOverrides.clear();
        DevOverrides.hover = hover;
        mc.setScreen(null);
        if (BuildMode.active())
        {
            BuildMode.end();
        }
        ClientTutorial.setSuspended(true);
        job.target().open().run();
        ticks = 0;
        phase = Phase.WAIT;
    }

    private static void capture(final Minecraft mc) throws IOException
    {
        final Job job = jobs.get(jobIndex);
        final int settle = SETTLE_TICKS + job.target().settleTicks();
        if (ticks == settle)
        {
            // A late window resize may land after the screen opened: lay it out once more, then let a few frames draw
            mc.resizeDisplay();
            return;
        }
        if (ticks == settle + 1)
        {
            LayoutProbe.start();
            return;
        }
        if (ticks < settle + 3)
        {
            return;
        }
        shoot(mc, job);
        nextJob();
    }

    private static void shoot(final Minecraft mc, final Job job) throws IOException
    {
        final Window window = mc.getWindow();
        final String name = job.target().name() + "_" + window.getWidth() + "x" + window.getHeight() + "_s" + (int) window.getGuiScale() + ".png";
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
        {
            image.writeToFile(dir().resolve("out").resolve(name));
        }
        final boolean exact = window.getWidth() == job.size().width() && window.getHeight() == job.size().height() && (int) window.getGuiScale() == job.size().scale();
        final String screenName = mc.screen == null ? "none" : mc.screen.getClass().getSimpleName();
        report.add(name + "  [" + screenName + "]" + (exact ? "" : "  (asked " + job.size().width() + "x" + job.size().height() + "@" + job.size().scale() + ")"));
        final List<String> found = new ArrayList<>(LayoutProbe.stop());
        if (mc.screen instanceof DeathScreen || mc.player != null && mc.player.isDeadOrDying())
        {
            found.add("the player is dead: this is not the screen asked for");
        }
        else if (job.target().expected() != null)
        {
            if (!job.target().expected().test(mc.screen))
            {
                found.add("unexpected screen " + screenName);
            }
        }
        else if (mc.screen == null)
        {
            // A screen that failed to open leaves the bare HUD: without this, it passed as a clean capture. Targets
            // meant to show no screen say so with expected = Objects::isNull.
            found.add("no screen");
        }
        UiScenarios.endTarget();
        for (final String problem : found)
        {
            problem(problem);
        }
    }

    private static void problem(final String text)
    {
        report.add("    ! " + text);
        problems++;
    }

    private static void note(final String text)
    {
        report.add("    " + text);
    }

    private static void nextJob()
    {
        jobIndex++;
        ticks = 0;
        phase = Phase.APPLY;
    }

    private static void finish(final Minecraft mc)
    {
        UiScenarios.endTarget();
        DevOverrides.clear();
        mc.setScreen(null);
        if (BuildMode.active())
        {
            BuildMode.end();
        }
        ClientTutorial.setSuspended(savedSuspended);
        fr.kodistan.interregne.client.camera.OrientationVue.ignorer(false);
        UiScenarios.restorePlayer();
        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), savedWidth, savedHeight);
        mc.options.guiScale().set(savedScale);
        mc.resizeDisplay();
        LayoutProbe.stop();
        report.add(0, "Layout problems: " + problems + " (lines starting with !)");
        try
        {
            Files.write(dir().resolve("done.txt"), report, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("UiShot could not write its report", e);
        }
        InterregneMod.LOGGER.info("UiShot done: {} lines", report.size());
        colony = null;
        phase = Phase.IDLE;
        if (quit)
        {
            mc.stop();
        }
    }
}
