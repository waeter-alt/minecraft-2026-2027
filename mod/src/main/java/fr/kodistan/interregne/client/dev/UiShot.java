package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.BubblePlacement;
import fr.kodistan.interregne.client.tutorial.ClickGate;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.Overlay;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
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
 * The tutorial is suspended for the whole run, except during the {@code tuto*} targets: those force a tutorial state,
 * reach their sub-step by clicking the lit targets before it, and report under the capture what the overlay shows
 * ({@code spot}, {@code ! nospot}, {@code spot-offscreen}, {@code ! bubble-cut}), then click (or hover) the lit target and
 * check the guide moved on ({@code spotclick … ok} or {@code ! spotclick … raté}). An explanation is passed by its
 * « Suivant » ({@code suivant … ok} or {@code ! suivant … raté}). Before each capture of a guided screen, a click far
 * from the target must be refused: the screen's state unchanged and the overlay's line in {@code latest.log}
 * ({@code clic hors zone refusé}, else {@code ! clic hors zone non vu} or {@code ! clic hors zone accepté}). The
 * tutorial's clicks go through {@link SimulatedMouse}, so the overlay sees them as a real mouse's. See
 * {@link UiScenarios#tuto}.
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
    private static final List<Job> jobs = new ArrayList<>();
    private static int jobIndex;
    private static final List<String> report = new ArrayList<>();
    private static int savedWidth;
    private static int savedHeight;
    private static int savedScale;
    private static IColonyView colony;
    private static int problems;
    private static boolean quit;
    private static boolean savedSuspended;
    /** The mouse position asked for ({@code hover=}): a tutorial target moves the mouse onto what it reads, then back. */
    @Nullable
    private static int[] baseHover;

    // --- A tuto* capture in progress ---
    /** Most clicks (or waits) spent reaching a tutorial target's sub-step. */
    private static final int MAX_ADVANCES = 12;
    /** Most wheel notches spent bringing a scrolled-away target into its zone. */
    private static final int MAX_SCROLLS = 40;
    private static int scrolls;
    private static int stage;
    private static int nextAt;
    private static int setupIndex;
    private static int advances;
    @Nullable
    private static Screen actedOn;
    private static boolean extraWaited;
    @Nullable
    private static int[] savedHover;
    @Nullable
    private static Guides.Shown clicked;
    @Nullable
    private static String clickedAnchor;
    /** The click checked by {@link #verifyClick} was the bubble's « Suivant ». */
    private static boolean clickedNext;
    /** The refused click under way: the state before it, and where the log stood. */
    @Nullable
    private static String refusalBefore;
    private static String refusalWhere;
    private static long refusalLogAt;
    /** Its verdict, written under the capture that follows. */
    @Nullable
    private static String[] refusalResult;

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
            InterregneMod.LOGGER.error("UiShot failed", e);
            // One broken screen does not stop the others
            if (phase == Phase.APPLY || phase == Phase.WAIT)
            {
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
        // No tutorial bubble, card or arrow over the captures, except on the tuto* targets, which force their own state
        savedSuspended = ClientTutorial.suspended();
        ClientTutorial.setSuspended(true);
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
        if (colony == null || colony.getTownHall() == null)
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
            final List<String> run = commands.stream().map(c -> c.trim().replace("{colony}", String.valueOf(colony.getID()))).toList();
            commands = List.of();
            server.execute(() -> run.forEach(c -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c)));
            report.add("Commands: " + run);
            // Let the new buildings reach the colony view
            ticks = LOAD_TIMEOUT_TICKS - 100;
            return;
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
        final UiScenarios.Tuto tuto = job.target().tuto();
        if (BuildMode.active())
        {
            // A tutorial target's « Placer » left the build mode on
            BuildMode.end();
        }
        if (tuto != null && fr.kodistan.interregne.client.camera.AerialCamera.active())
        {
            fr.kodistan.interregne.client.camera.AerialCamera.stop();
        }
        if (tuto != null)
        {
            UiScenarios.TutoState.force(tuto.state().get());
            stage = 0;
            savedHover = hover;
            clicked = null;
            clickedAnchor = null;
            clickedNext = false;
            refusalBefore = null;
            refusalResult = null;
            actedOn = null;
            extraWaited = false;
        }
        else
        {
            ClientTutorial.setSuspended(true);
        }
        job.target().open().run();
        ticks = 0;
        phase = Phase.WAIT;
    }

    private static void capture(final Minecraft mc) throws IOException
    {
        final Job job = jobs.get(jobIndex);
        if (job.target().tuto() != null)
        {
            captureTuto(mc, job, job.target().tuto());
            return;
        }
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
        // The suspension must hold: nothing of the tutorial over an ordinary capture
        if (mc.screen != null ? Guides.shown(mc.screen) != null : Guides.card() != null || Guides.finShowing())
        {
            problem("tuto visible hors d'une cible tuto");
        }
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
        for (final String problem : LayoutProbe.stop())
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

    // --- tuto* targets ---

    /**
     * A tutorial capture: settle, run the target's setup, reach its sub-step by clicking (or hovering) the lit target of
     * each sub-step before it, capture and check what the overlay shows, then click the lit target and check the guide
     * moved on.
     */
    private static void captureTuto(final Minecraft mc, final Job job, final UiScenarios.Tuto tuto) throws IOException
    {
        final int settle = SETTLE_TICKS + job.target().settleTicks();
        if (stage == 0)
        {
            if (ticks < settle)
            {
                return;
            }
            mc.resizeDisplay();
            stage = 1;
            nextAt = ticks + 4;
            setupIndex = 0;
            advances = 0;
            scrolls = 0;
            return;
        }
        if (ticks < nextAt)
        {
            return;
        }
        switch (stage)
        {
            case 1 -> {
                DevOverrides.hover = savedHover;
                if (setupIndex < tuto.setup().size())
                {
                    final UiScenarios.Setup setup = tuto.setup().get(setupIndex++);
                    setup.action().run();
                    nextAt = ticks + setup.ticks();
                    return;
                }
                stage = 2;
            }
            case 2 -> {
                DevOverrides.hover = savedHover;
                if (advance(mc, tuto))
                {
                    return;
                }
                if (startRefusal(mc))
                {
                    stage = 5;
                    nextAt = ticks + 4;
                    return;
                }
                LayoutProbe.start();
                stage = 3;
                nextAt = ticks + 2;
            }
            case 5 -> {
                endRefusal(mc);
                LayoutProbe.start();
                stage = 3;
                nextAt = ticks + 2;
            }
            case 3 -> {
                shoot(mc, job);
                if (refusalResult != null)
                {
                    if (refusalResult[0].equals("!"))
                    {
                        problem(refusalResult[1]);
                    }
                    else
                    {
                        note(refusalResult[1]);
                    }
                    refusalResult = null;
                }
                if (check(mc, tuto))
                {
                    stage = 4;
                    nextAt = ticks + 8;
                    return;
                }
                DevOverrides.hover = savedHover;
                nextJob();
            }
            default -> {
                verifyClick(mc);
                DevOverrides.hover = savedHover;
                nextJob();
            }
        }
    }

    /**
     * One move toward the target's sub-step. True while it is not reached (come back at {@code nextAt}), false once it is
     * (or after {@link #MAX_ADVANCES} tries, reported).
     */
    private static boolean advance(final Minecraft mc, final UiScenarios.Tuto tuto)
    {
        if (tuto.goal() == null || mc.screen == null)
        {
            return false;
        }
        if (actedOn != null && mc.screen != actedOn && !extraWaited)
        {
            // The click opened another screen (Placer: the build mode and its camera): let it settle
            extraWaited = true;
            nextAt = ticks + 30;
            return true;
        }
        actedOn = null;
        extraWaited = false;
        final Guides.Shown shown = Guides.shown(mc.screen);
        final Anchors.Rect rect = shown == null || shown.anchor() == null ? null : Anchors.get(shown.anchor());
        final boolean reached = shown != null && tuto.goal().test(shown);
        if (rect != null && rect.hidden() != 0 && !(reached && tuto.offscreenOk()) && scrolls < MAX_SCROLLS)
        {
            // « Fais défiler » : the player scrolls the zone toward the target
            mc.screen.mouseScrolled(rect.centerX(), rect.y(), 0, rect.hidden() > 0 ? -1 : 1);
            scrolls++;
            nextAt = ticks + 3;
            return true;
        }
        if (reached)
        {
            return false;
        }
        if (advances >= MAX_ADVANCES)
        {
            problem("sous-étape « " + tuto.goalName() + " » non atteinte, montré : " + describe(shown));
            return false;
        }
        advances++;
        nextAt = ticks + 8;
        if (shown == null)
        {
            // The screen is still loading (the catalogue)
            return true;
        }
        actedOn = mc.screen;
        if (shown.explain())
        {
            // An explanation is passed by its « Suivant » alone; the bubble may not be drawn yet
            clickNext(mc);
        }
        else if (rect != null && rect.hidden() == 0)
        {
            act(mc, shown, rect);
        }
        else if (mc.screen instanceof BuildModeScreen screen)
        {
            // « Clique sur le sol » : the middle of the view is ground
            SimulatedMouse.click(screen, screen.width / 2.0, screen.height / 2.0);
        }
        else
        {
            // A reading with nothing to hover is done after Guides.READ_MS
            nextAt = ticks + 40;
        }
        return true;
    }

    /**
     * Clicks the lit target (an action) or rests the mouse on it (a reading), as a player would.
     */
    private static void act(final Minecraft mc, final Guides.Shown shown, final Anchors.Rect rect)
    {
        final int[] at = clickPoint(shown.anchor(), rect);
        if (shown.reading())
        {
            DevOverrides.hover = at;
        }
        else
        {
            SimulatedMouse.click(mc.screen, at[0], at[1]);
        }
    }

    /**
     * Clicks the bubble's « Suivant » as drawn last on this screen. False when there is none (not drawn yet, or an action).
     */
    private static boolean clickNext(final Minecraft mc)
    {
        final BubblePlacement.Box next = Overlay.lastFrame(mc.screen).next();
        if (next == null)
        {
            return false;
        }
        SimulatedMouse.click(mc.screen, next.x() + next.width() / 2.0, next.y() + next.height() / 2.0);
        return true;
    }

    // --- Click outside the lit zone (conception 5.17) ---

    /** What the overlay logs for a refused click ({@code Overlay.onMousePressed}), without its accent. */
    private static final String REFUSAL_LOG = "Tutoriel : clic hors zone refus";

    /**
     * Clicks, on a guided screen, a point the tutorial must refuse: a real widget away from the target when there is one,
     * else a point of the screen. False when the screen is not guided or has no such point (nothing to check).
     */
    private static boolean startRefusal(final Minecraft mc)
    {
        final Screen screen = mc.screen;
        if (screen == null)
        {
            return false;
        }
        final ClickGate.Frame frame = Overlay.lastFrame(screen);
        if (!frame.guided())
        {
            return false;
        }
        double[] at = null;
        String where = null;
        for (final GuiEventListener child : screen.children())
        {
            if (child instanceof AbstractWidget widget && widget.visible && widget.active)
            {
                final double x = widget.getX() + widget.getWidth() / 2.0;
                final double y = widget.getY() + widget.getHeight() / 2.0;
                if (refused(frame, x, y))
                {
                    at = new double[] {x, y};
                    where = "widget " + widget.getClass().getSimpleName() + " « " + shorten(widget.getMessage().getString()) + " »";
                    break;
                }
            }
        }
        if (at == null)
        {
            // Our screens draw their own buttons: the tutorial's anchors mark them (another tab, another card…)
            for (final Map.Entry<String, Anchors.Rect> anchor : new TreeMap<>(Anchors.all()).entrySet())
            {
                final Anchors.Rect r = anchor.getValue();
                if (r.hidden() == 0 && refused(frame, r.centerX(), r.centerY()))
                {
                    at = new double[] {r.centerX(), r.centerY()};
                    where = "ancre " + anchor.getKey();
                    break;
                }
            }
        }
        for (int y = 4; at == null && y < screen.height; y += 8)
        {
            for (int x = 4; x < screen.width; x += 8)
            {
                if (refused(frame, x, y))
                {
                    at = new double[] {x, y};
                    where = "point de l'écran";
                    break;
                }
            }
        }
        if (at == null)
        {
            refusalResult = new String[] {"", "clic hors zone : aucun point à refuser sur cet écran"};
            return false;
        }
        refusalWhere = where + " " + (int) at[0] + "," + (int) at[1];
        refusalBefore = screenState(mc);
        refusalLogAt = logSize();
        SimulatedMouse.click(screen, at[0], at[1]);
        return true;
    }

    /**
     * The refused click's verdict: the screen's state unchanged AND the overlay's line in the log. Either alone is no proof.
     */
    private static void endRefusal(final Minecraft mc)
    {
        if (refusalBefore == null)
        {
            return;
        }
        final String after = screenState(mc);
        final boolean unchanged = refusalBefore.equals(after);
        final boolean logged = logHas(refusalLogAt, REFUSAL_LOG);
        if (unchanged && logged)
        {
            refusalResult = new String[] {"", "clic hors zone refusé (" + refusalWhere + ")"};
        }
        else if (unchanged)
        {
            refusalResult = new String[] {"!", "clic hors zone non vu (" + refusalWhere + " : état inchangé, aucune ligne au journal)"};
        }
        else
        {
            refusalResult = new String[] {"!", "clic hors zone accepté (" + refusalWhere + " : " + refusalBefore + " → " + after + ")"};
        }
        refusalBefore = null;
    }

    private static boolean refused(final ClickGate.Frame frame, final double x, final double y)
    {
        // A click on the bubble's body is refused too, but without the log line: not the case to prove
        return ClickGate.judge(frame, 0, x, y) == ClickGate.Verdict.BLOCK && (frame.bubble() == null || !frame.bubble().contains(x, y));
    }

    /**
     * What a click that reached the screen would change: the screen itself, the guide shown, the focused widget, the
     * signals the guides read.
     */
    private static String screenState(final Minecraft mc)
    {
        final Screen screen = mc.screen;
        if (screen == null)
        {
            return "aucun écran";
        }
        final Guides.Shown shown = Guides.shown(screen);
        final GuiEventListener focused = screen.getFocused();
        return screen.getClass().getSimpleName() + "@" + Integer.toHexString(System.identityHashCode(screen))
          + " ; guide " + (shown == null ? "aucun" : shown.guideId() + "#" + shown.index())
          + " ; focus " + (focused == null ? "aucun" : focused.getClass().getSimpleName() + "@" + Integer.toHexString(System.identityHashCode(focused)))
          + effect(mc);
    }

    private static Path log()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("logs").resolve("latest.log");
    }

    private static long logSize()
    {
        try
        {
            return Files.size(log());
        }
        catch (final IOException e)
        {
            return 0;
        }
    }

    /**
     * Whether the log holds {@code text} past {@code from} (its size before the click).
     */
    private static boolean logHas(final long from, final String text)
    {
        try (RandomAccessFile file = new RandomAccessFile(log().toFile(), "r"))
        {
            final long length = file.length();
            final long start = from <= length ? from : 0;
            final byte[] bytes = new byte[(int) Math.min(length - start, 4L << 20)];
            file.seek(length - bytes.length);
            file.readFully(bytes);
            return new String(bytes, StandardCharsets.UTF_8).contains(text);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("UiShot: latest.log illisible", e);
            return false;
        }
    }

    /**
     * Where the player clicks a target: its middle. The skill tree's target is its whole row of tabs: the second tab.
     */
    private static int[] clickPoint(final String anchor, final Anchors.Rect rect)
    {
        final Screen screen = Minecraft.getInstance().screen;
        if (Anchors.SKILLS_TABS.equals(anchor) && rect.width() >= 32 + 28 && screen != null)
        {
            // Puffish keeps the last tab between openings: click the other one (classes first, then weapons)
            final boolean inClasses = fr.kodistan.interregne.client.tutorial.SkillsTreeProbe.CLASS_CATEGORY
              .equals(fr.kodistan.interregne.client.tutorial.SkillsTreeProbe.category(screen));
            return new int[] {rect.x() + (inClasses ? 32 : 0) + 14, rect.centerY()};
        }
        return new int[] {rect.centerX(), rect.centerY()};
    }

    /**
     * Reports what the tutorial shows on this capture. True when its lit target is to be clicked (or hovered) now, its
     * effect checked by {@link #verifyClick} a few ticks later.
     */
    private static boolean check(final Minecraft mc, final UiScenarios.Tuto tuto)
    {
        final Screen screen = mc.screen;
        switch (tuto.expect())
        {
            case CARD -> {
                final Guides.Card card = Guides.card();
                if (card == null)
                {
                    problem("pas de carte d'étape");
                }
                else
                {
                    note("carte « " + card.title() + " » : " + card.action() + (card.status() == null ? "" : " (" + card.status() + ")"));
                }
                return false;
            }
            case FIN -> {
                if (Guides.finShowing())
                {
                    note("bulle de fin affichée");
                }
                else
                {
                    problem("pas de bulle de fin");
                }
                return false;
            }
            case ARROW_IN, ARROW_OUT -> {
                arrow(mc, tuto.expect() == UiScenarios.Expect.ARROW_IN);
                return false;
            }
            default -> {
            }
        }
        final Guides.Shown shown = screen == null ? null : Guides.shown(screen);
        if (tuto.expect() == UiScenarios.Expect.NONE)
        {
            if (shown == null)
            {
                note("spots: 0 (aucun guide)");
            }
            else
            {
                problem("spots: " + (shown.anchor() == null ? "0, bulle « " + shorten(shown.text()) + " »" : "1 (" + shown.anchor() + ")"));
            }
            return false;
        }
        if (shown == null)
        {
            problem("aucun guide sur " + (screen == null ? "le jeu" : screen.getClass().getSimpleName()) + " (attendu : " + tuto.goalName() + ")");
            return false;
        }
        note("tuto " + shown.guideId() + " #" + shown.index() + (shown.reading() ? " (lecture)" : "") + " « " + shorten(shown.text()) + " »");
        if (tuto.goal() != null && !tuto.goal().test(shown))
        {
            // Already reported by advance(): the capture shows another sub-step
            return false;
        }
        final Anchors.Rect rect = shown.anchor() == null ? null : Anchors.get(shown.anchor());
        if (tuto.expect() == UiScenarios.Expect.BUBBLE && shown.anchor() != null)
        {
            problem("une cible éclairée (" + shown.anchor() + ") où la bulle seule était attendue");
        }
        if (shown.anchor() != null)
        {
            if (rect == null)
            {
                problem("nospot " + shown.anchor());
            }
            else if (rect.hidden() != 0)
            {
                final String line = "spot-offscreen " + shown.anchor() + " (" + (rect.hidden() < 0 ? "au-dessus" : "en dessous") + " de sa zone : « Fais défiler »)";
                if (tuto.offscreenOk())
                {
                    note(line);
                }
                else
                {
                    problem(line);
                }
            }
            else
            {
                note("spot " + shown.anchor() + " " + rect.x() + " " + rect.y() + " " + rect.width() + " " + rect.height());
            }
        }
        bubble(mc, screen, shown, rect);

        if (shown.explain())
        {
            // « Suivant » makes an explanation move on; its lit zone is not clickable
            clicked = shown;
            clickedAnchor = "Suivant";
            clickedNext = true;
            if (clickNext(mc))
            {
                return true;
            }
            problem("explication sans bouton « Suivant » (" + shown.guideId() + " #" + shown.index() + ")");
            clicked = null;
            clickedNext = false;
            return false;
        }
        if (rect == null || rect.hidden() != 0)
        {
            return false;
        }
        if (tuto.noClick() != null)
        {
            note("spotclick " + shown.anchor() + " non cliqué : " + tuto.noClick());
            return false;
        }
        clicked = shown;
        clickedAnchor = shown.anchor();
        act(mc, shown, rect);
        return true;
    }

    /**
     * After the click (or the hover) on the lit target: the guide must have moved on, as the real state says (category
     * shown, card selected, build mode on, hub page, tab…).
     */
    private static void verifyClick(final Minecraft mc)
    {
        if (clicked == null)
        {
            return;
        }
        final Guides.Shown after = mc.screen == null ? null : Guides.shown(mc.screen);
        final boolean moved = after == null || !after.guideId().equals(clicked.guideId()) || after.index() != clicked.index();
        final String verb = clickedNext ? "clic sur « Suivant »" : clicked.reading() ? "survol" : "clic";
        final String what = verb + (clickedNext ? "" : " au centre") + " → " + (after == null ? "guide terminé ou écran fermé" : "#" + after.index() + " " + (after.anchor() == null ? "bulle seule" : after.anchor()))
          + effect(mc);
        final String kind = clickedNext ? "suivant #" + clicked.index() : "spotclick " + clickedAnchor;
        if (moved)
        {
            note(kind + " ok (" + what + ")");
        }
        else
        {
            problem(kind + " raté (" + what + ")");
        }
        clicked = null;
        clickedNext = false;
    }

    /**
     * The real state the guides read, for the report.
     */
    private static String effect(final Minecraft mc)
    {
        final StringBuilder out = new StringBuilder();
        out.append(" ; écran ").append(mc.screen == null ? "aucun" : mc.screen.getClass().getSimpleName());
        for (final String key : new String[] {Signals.CATALOGUE_CATEGORY, Signals.CATALOGUE_SELECT, Signals.HUB_PAGE, Signals.SERVICE_TAB, Signals.SHOP_CATEGORY,
          Signals.SKILLS_CATEGORY})
        {
            final String value = Signals.current(key);
            if (value != null)
            {
                out.append(" ; ").append(key).append('=').append(value);
            }
        }
        if (BuildMode.active())
        {
            out.append(" ; mode construction actif");
        }
        return out.toString();
    }

    /**
     * The bubble as the overlay lays it out ({@code Overlay.place}, same sizes): wholly on screen, off its target.
     */
    private static void bubble(final Minecraft mc, final Screen screen, final Guides.Shown shown, @Nullable final Anchors.Rect rect)
    {
        final Font font = mc.font;
        final int width = screen.width;
        final int height = screen.height;
        int side = -1;
        String text = shown.text();
        if (rect != null && rect.hidden() == 0)
        {
            side = (int) overlay("roomiest", new Class<?>[] {Anchors.Rect.class, int.class, int.class}, rect, width, height);
        }
        else if (rect != null)
        {
            text = "Fais défiler. " + text;
            side = rect.hidden() < 0 ? 2 : 3;
        }
        final int bw = Math.max(60, Math.min(180, width - 2 * 4 - 8));
        final int lines = font.split(Component.literal(text), bw - 2 * 6).size();
        final int bh = 6 + 10 + lines * 10 + 2 + 10 + 6 - 2;
        final int[] at = (int[]) overlay("place", new Class<?>[] {Anchors.Rect.class, int.class, int.class, int.class, int.class, int.class}, rect, side, bw, bh, width,
          height);
        final String box = at[0] + " " + at[1] + " " + bw + " " + bh;
        if (at[0] < 0 || at[1] < 0 || at[0] + bw > width || at[1] + bh > height)
        {
            problem("bubble-cut " + box + " (écran " + width + "x" + height + ")");
        }
        else if (rect != null && rect.hidden() == 0 && at[0] < rect.x() + rect.width() && rect.x() < at[0] + bw && at[1] < rect.y() + rect.height() && rect.y() < at[1] + bh)
        {
            problem("bubble-over-spot " + box + " couvre " + shown.anchor());
        }
        else
        {
            note("bubble " + box);
        }
    }

    private static Object overlay(final String method, final Class<?>[] types, final Object... args)
    {
        try
        {
            final java.lang.reflect.Method m = Overlay.class.getDeclaredMethod(method, types);
            m.setAccessible(true);
            return m.invoke(null, args);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Overlay." + method + ": " + e);
        }
    }

    /**
     * The world arrows: a target for the step, the player facing it (the 3D arrow in view) or turned away (out of view: the
     * HUD's edge arrow).
     */
    private static void arrow(final Minecraft mc, final boolean facing)
    {
        final BlockPos target = Guides.worldTarget();
        if (target == null || mc.player == null)
        {
            problem("pas de cible dans le monde pour l'étape");
            return;
        }
        if (fr.kodistan.interregne.client.camera.AerialCamera.active() || mc.options.getCameraType() != net.minecraft.client.CameraType.FIRST_PERSON)
        {
            problem("caméra détachée du joueur (aérienne : " + fr.kodistan.interregne.client.camera.AerialCamera.active() + ", vue " + mc.options.getCameraType() + ")");
        }
        final Vec3 tip = WorldArrows.arrowPoint(target);
        final Vec3 eye = mc.player.getEyePosition();
        final Vec3 to = tip.subtract(eye).normalize();
        final double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.dot(mc.player.getLookAngle())))));
        final double half = mc.options.fov().get() / 2.0;
        final boolean inView = angle < half;
        final String line = "flèche vers " + target.toShortString() + " à " + Math.round(Math.sqrt(target.distToCenterSqr(eye))) + " blocs, " + Math.round(angle)
          + "° de la visée : " + (inView ? "dans le champ" : "hors champ, flèche de bord");
        if (inView == facing)
        {
            note(line);
        }
        else
        {
            problem(line + " (attendu : " + (facing ? "dans le champ" : "hors champ") + ")");
        }
        if (Guides.card() == null)
        {
            problem("pas de carte d'étape");
        }
    }

    private static String describe(@Nullable final Guides.Shown shown)
    {
        return shown == null ? "aucun guide" : shown.guideId() + " #" + shown.index() + " " + (shown.anchor() == null ? "(bulle seule)" : shown.anchor());
    }

    private static String shorten(final String text)
    {
        return text.length() <= 60 ? text : text.substring(0, 57) + "…";
    }

    private static void finish(final Minecraft mc)
    {
        DevOverrides.clear();
        mc.setScreen(null);
        if (BuildMode.active())
        {
            BuildMode.end();
        }
        UiScenarios.TutoState.release();
        ClientTutorial.setSuspended(savedSuspended);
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
