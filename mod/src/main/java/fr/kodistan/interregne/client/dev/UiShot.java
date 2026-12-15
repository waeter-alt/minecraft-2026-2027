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
import fr.kodistan.interregne.tutorial.Parcours;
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
 * The tutorial is suspended for the whole run, except during the {@code tuto*} targets: those force a tutorial state,
 * reach their sub-step by clicking the lit targets before it, and report under the capture what the overlay shows
 * ({@code spot}, {@code ! nospot}, {@code spot-offscreen}, {@code ! bubble-cut}), then click (or hover) the lit target and
 * check the guide moved on ({@code spotclick … ok} or {@code ! spotclick … raté}). An explanation is passed by its
 * « Suivant » ({@code suivant … ok} or {@code ! suivant … raté}). Before each capture of a guided screen, a click far
 * from the target must be refused: the screen's state unchanged and the overlay's line in {@code latest.log}
 * ({@code clic hors zone refusé}, else {@code ! clic hors zone non vu} or {@code ! clic hors zone accepté}). The
 * tutorial's clicks go through {@link SimulatedMouse}, so the overlay sees them as a real mouse's. See
 * {@link UiScenarios#tuto}.
 * <p>
 * {@code screen=tuto-rejeu[:<n>]} (with {@code dossier=<sous-dossier>}, default {@code tuto-rejeu}) plays the course for real
 * from a new player's arrival, up to step {@code n}: see {@link Rejeu}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class UiShot
{
    private static final String DEFAULT_SIZES = "1553x1011@4,1553x1011@2,854x480@2";
    private static final int SETTLE_TICKS = 8;
    private static final int LOAD_TIMEOUT_TICKS = 20 * 120;

    private enum Phase
    {
        IDLE, LOADING, APPLY, WAIT, REJEU, DONE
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
                case REJEU -> Rejeu.tick(mc);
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
        Rejeu.limit = 0;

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
        if (screen.equals("tuto-rejeu") || screen.startsWith("tuto-rejeu:"))
        {
            Rejeu.prepare(screen, props.getProperty("dossier", "tuto-rejeu").trim());
        }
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
        if (Rejeu.limit > 0)
        {
            // A new player in a new world: no colony yet, only the tutorial's state from the server
            if (Rejeu.ready(ticks))
            {
                Rejeu.begin(mc);
                ticks = 0;
                phase = Phase.REJEU;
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
        bubble(screen, shown, rect);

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
     * The bubble the overlay drew last: wholly on screen, off its target. Measured on the real placement: a fixed
     * width reported bubbles as cut that the overlay had narrowed to fit.
     */
    private static void bubble(final Screen screen, final Guides.Shown shown, @Nullable final Anchors.Rect rect)
    {
        final BubblePlacement.Placement at = Overlay.lastPlacement(screen);
        if (at == null)
        {
            problem("pas de bulle dessinée");
            return;
        }
        final String box = at.x() + " " + at.y() + " " + at.width() + " " + at.height();
        if (at.x() < 0 || at.y() < 0 || at.x() + at.width() > screen.width || at.y() + at.height() > screen.height)
        {
            problem("bubble-cut " + box + " (écran " + screen.width + "x" + screen.height + ")");
        }
        else if (Overlay.lastOverSpot(screen))
        {
            problem("bubble-over-spot " + box + " couvre " + shown.anchor());
        }
        else if (rect != null && rect.hidden() == 0 && at.x() < rect.x() + rect.width() && rect.x() < at.x() + at.width()
                   && at.y() < rect.y() + rect.height() && rect.y() < at.y() + at.height())
        {
            // Only a large zone lets the bubble sit on it, off its core (BubblePlacement): to judge on the capture
            note("bubble " + box + " (sur la grande zone " + shown.anchor() + ", hors de son cœur)");
        }
        else
        {
            note("bubble " + box);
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
        UiScenarios.endTarget();
        DevOverrides.clear();
        mc.setScreen(null);
        if (BuildMode.active())
        {
            BuildMode.end();
        }
        UiScenarios.TutoState.release();
        ClientTutorial.setSuspended(savedSuspended);
        UiScenarios.restorePlayer();
        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), savedWidth, savedHeight);
        mc.options.guiScale().set(savedScale);
        mc.resizeDisplay();
        LayoutProbe.stop();
        report.add(0, "Layout problems: " + problems + " (lines starting with !)");
        try
        {
            Files.write(dir().resolve("done.txt"), report, StandardCharsets.UTF_8);
            if (Rejeu.limit > 0)
            {
                Files.write(Rejeu.out().resolve("done.txt"), report, StandardCharsets.UTF_8);
                Rejeu.limit = 0;
            }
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

    // --- tuto-rejeu: the whole course played as a player (conception 5.17) ---

    /**
     * {@code screen=tuto-rejeu[:<n>]}: the course played from a new player's first arrival, on a fresh copy of
     * {@code Tuto_premiere_connexion} ({@code tools/tuto_world.sh}), up to step {@code n} (all 21 by default). Nothing is forced:
     * the tutorial's real state comes from the server, every click on a screen goes through {@link SimulatedMouse} (so the
     * overlay judges it as a real mouse's), the wand and the hut blocks are used as a right click does
     * ({@code gameMode.useItem}, {@code useItemOn}). The only shortcut is {@code /tp}: onto the plan's spot before a
     * placing, two to four blocks from a hut block before clicking it.
     * <p>
     * Each new bubble is captured at GUI scales 2, 3 and 4 (1553x1011), into {@code uishot/<dossier>/}
     * ({@code <nnn>-<step n°>_<step>-<guide>-<index>_s<scale>.png}), with under it in {@code done.txt}: the sub-step,
     * {@code spot} or {@code ! nospot}, {@code bubble} or {@code ! bubble-cut} / {@code ! bubble-over-spot}, then a click far
     * from the target ({@code clic hors zone refusé}, else {@code ! clic hors zone …}). The world is captured too before each
     * placing (the HUD card) and after each {@code /tp} to a hut block (the arrow on it, {@code -monde-}). A screen that opens
     * with no click in the 2 s before it writes {@code ! écran ouvert seul}. The run ends with {@code rejeu : n/<limit> étapes
     * faites}, or the step where it got stuck. {@code tools/planche.py} then makes one sheet per step.
     */
    static final class Rejeu
    {
        private static final int[] SCALES = {2, 3, 4};
        private static final int WIDTH = 1553;
        private static final int HEIGHT = 1011;
        /** Ticks between two moves of the player. */
        private static final int MOVE_TICKS = 12;
        /** Moves on the same sub-step before the run is declared stuck. */
        private static final int MAX_MOVES = 15;
        /** Longest a step may take (sites included) before the run is declared stuck: 5 min. */
        private static final int STEP_TICKS = 20 * 300;
        /**
         * A screen with no guide is closed (Échap) after this long: 25 s, more than a game of the Dépôt or the Mine (10 s,
         * guideless while it runs); its result is guided again (« Encaisser », DEPOT_BONUS / MINE_CASH) and clicked like any target.
         */
        private static final int UNGUIDED_TICKS = 20 * 25;
        /** The same, once the step it was opened for is done (the visit read): the player closes it at once. */
        private static final int DONE_SCREEN_TICKS = 40;
        /** After a screen closes, before acting in the world: the site appears in the colony's view (Guides.PLACE_WAIT_MS). */
        private static final int AFTER_SCREEN_TICKS = 70;
        /** A screen opening this long after the last click (or use, or Valider) opened by itself. */
        private static final int ALONE_TICKS = 40;
        /** The plan's spots around the spawn, one per building, west and north/south first (the Marché impérial is east). */
        private static final int[][] PLAN = {{-34, 0}, {0, -34}, {0, 34}, {-34, -34}, {-34, 34}, {-68, 0}, {-68, -34}, {-68, 34}, {0, -68}, {0, 68},
          {-34, -68}, {-34, 68}, {34, -34}, {34, 34}, {-68, -68}, {-68, 68}, {34, -68}, {34, 68}, {68, -34}, {68, 34}};

        /**
         * Spots tried once {@link #PLAN} is used up (refused footprints eat it: one run stopped at the tavern): every 17
         * blocks around the spawn, west first, the nearest first.
         */
        private static final List<int[]> FALLBACK = fallbackPlan();

        private static List<int[]> fallbackPlan()
        {
            final List<int[]> cells = new ArrayList<>();
            for (int dx = -102; dx <= 102; dx += 17)
            {
                for (int dz = -102; dz <= 102; dz += 17)
                {
                    if (Math.abs(dx) >= 26 || Math.abs(dz) >= 26)
                    {
                        cells.add(new int[] {dx, dz});
                    }
                }
            }
            cells.sort(java.util.Comparator.<int[]>comparingInt(c -> c[0] > 0 ? 1 : 0).thenComparingInt(c -> c[0] * c[0] + c[1] * c[1]));
            return cells;
        }

        /** Last step to play; 0 when no rejeu runs. */
        static int limit;
        private static String folder = "tuto-rejeu";
        private static int ticks;
        private static int readySince;
        private static int nextAt;
        @Nullable
        private static BlockPos spawn;
        private static int lastNumber;
        private static int stepStart;
        private static int lastAction;
        @Nullable
        private static Screen lastScreen;
        /** The step under way when the open screen appeared. */
        private static int screenStep;
        private static int unguidedSince;
        @Nullable
        private static String lastKey;
        private static int moves;
        private static int seq;
        private static int worldShots;
        private static boolean worldShot;
        private static boolean placeReady;
        @Nullable
        private static BlockPos arrived;
        private static int uses;
        @Nullable
        private static String waitingFor;
        /** The plan's spot of the placing under way. */
        @Nullable
        private static BlockPos cellUsed;
        /** Spots whose Valider the server refused (a footprint touching a neighbour's, at their maximum level). */
        private static final java.util.Set<BlockPos> refusedCells = new java.util.HashSet<>();
        /** Ground clicks since the count of placed buildings of the step last changed, and that count. */
        /** The last {@link #standNear} found no spot seeing the hut block. */
        private static boolean blindStand;
        private static int groundClicks;
        private static int groundPlaced = -1;

        // The capture under way
        /** Longest wait for 2 frames drawn after a change of scale: 3 s. */
        private static final int FRAME_WAIT_TICKS = 60;
        /** All-black captures taken again before one is kept (and reported). */
        private static final int BLACK_TRIES = 8;
        private static int scaleSetAt;
        private static int framesAtScale;
        private static int blackTries;
        private static boolean shooting;
        private static int shootIndex;
        private static boolean scaleSet;
        @Nullable
        private static Guides.Shown shot;
        private static String shotName = "";

        private Rejeu()
        {
        }

        static Path out()
        {
            return dir().resolve(folder);
        }

        static void prepare(final String screen, final String dossier) throws IOException
        {
            limit = screen.contains(":") ? Integer.parseInt(screen.substring(screen.indexOf(':') + 1).trim()) : Parcours.steps(Parcours.Chapitre.COLONIE).size();
            folder = dossier.isEmpty() ? "tuto-rejeu" : dossier;
            readySince = 0;
            final Path out = out();
            for (final Path toClean : new Path[] {out, out.resolve("planches")})
            {
                if (Files.isDirectory(toClean))
                {
                    try (Stream<Path> files = Files.list(toClean))
                    {
                        for (final Path file : files.filter(Files::isRegularFile).toList())
                        {
                            Files.delete(file);
                        }
                    }
                }
            }
            Files.createDirectories(out);
        }

        /** The world open and the tutorial's state received, then 3 s for the starting kit and the HUD. */
        static boolean ready(final int loadTicks)
        {
            if (ClientTutorial.state() == null)
            {
                return false;
            }
            if (readySince == 0)
            {
                readySince = Math.max(1, loadTicks);
            }
            return loadTicks - readySince >= 60;
        }

        static void begin(final Minecraft mc)
        {
            ArrierePlan.redimensionner(mc.getWindow().getWindow(), WIDTH, HEIGHT);
            mc.options.guiScale().set(SCALES[0]);
            mc.resizeDisplay();
            ClientTutorial.setSuspended(false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            spawn = mc.player.blockPosition();
            ticks = 0;
            nextAt = 20;
            lastNumber = -1;
            stepStart = 0;
            lastAction = 0;
            lastScreen = mc.screen;
            unguidedSince = -1;
            lastKey = null;
            moves = 0;
            seq = 0;
            worldShots = 0;
            worldShot = false;
            placeReady = false;
            arrived = null;
            uses = 0;
            waitingFor = null;
            cellUsed = null;
            refusedCells.clear();
            groundClicks = 0;
            groundPlaced = -1;
            shooting = false;
            report.add("Rejeu du parcours, étapes 1 à " + limit + ", joueur arrivé en " + spawn.toShortString() + ", captures dans uishot/" + folder);
        }

        static void tick(final Minecraft mc) throws IOException
        {
            ticks++;
            if (mc.player == null || mc.level == null)
            {
                end("! rejeu : le monde s'est fermé");
                return;
            }
            watchScreen(mc);
            if (shooting)
            {
                shoot(mc);
                return;
            }
            if (ticks < nextAt)
            {
                return;
            }
            final Parcours.Etape etape = ClientTutorial.current();
            final int number = etape == null ? ClientTutorial.total() + 1 : ClientTutorial.number(etape);
            if (number != lastNumber)
            {
                if (lastNumber > 0)
                {
                    report.add("étape " + lastNumber + " faite en " + (ticks - stepStart) / 20 + " s");
                }
                lastNumber = number;
                stepStart = ticks;
                worldShot = false;
                placeReady = false;
                arrived = null;
                uses = 0;
                waitingFor = null;
                cellUsed = null;
                groundClicks = 0;
                groundPlaced = -1;
                if (number <= limit && etape != null)
                {
                    report.add("--- étape " + number + "/" + ClientTutorial.total() + " " + etape.id() + " ---");
                }
            }
            if (number > limit)
            {
                end("rejeu : " + limit + "/" + limit + " étapes faites");
                return;
            }
            if (ticks - stepStart > STEP_TICKS)
            {
                stuck(etape, "plus de " + STEP_TICKS / 20 + " s sur l'étape");
                return;
            }
            if (mc.screen != null)
            {
                onScreen(mc, mc.screen, etape);
            }
            else
            {
                inWorld(mc, etape);
            }
        }

        // --- On a screen ---

        private static void onScreen(final Minecraft mc, final Screen screen, final Parcours.Etape etape)
        {
            if (screen instanceof com.ldtteam.blockui.BOScreen bo)
            {
                // MineColonies' founding covenant, the answer to Valider of the town hall: the accepted exception
                final com.ldtteam.blockui.Pane create = pane(bo.getWindow(), "create");
                if (create != null)
                {
                    create.handleClick(create.getX() + create.getWidth() / 2.0, create.getY() + create.getHeight() / 2.0);
                    note("fondation : « create » cliqué sur la fenêtre de MineColonies");
                    acted(40);
                    return;
                }
            }
            if (screen instanceof net.minecraft.client.gui.screens.DeathScreen)
            {
                problem("le joueur est mort (étape " + lastNumber + ") : réapparition");
                mc.player.respawn();
                mc.setScreen(null);
                acted(60);
                return;
            }
            final Guides.Shown shown = Guides.shown(screen);
            if (shown == null)
            {
                final int patience = screenStep != lastNumber ? DONE_SCREEN_TICKS : UNGUIDED_TICKS;
                if (unguidedSince < 0)
                {
                    unguidedSince = ticks;
                }
                else if (ticks - unguidedSince > patience)
                {
                    note("écran sans guide " + screen.getClass().getSimpleName() + " fermé (Échap) après " + patience / 20 + " s"
                         + (screenStep != lastNumber ? ", son étape faite" : ""));
                    screen.onClose();
                    unguidedSince = -1;
                    acted(20);
                }
                return;
            }
            unguidedSince = -1;
            final String key = shown.guideId() + "|" + shown.segment() + "#" + shown.local();
            if (!key.equals(lastKey))
            {
                lastKey = key;
                moves = 0;
                startShoot(shown, ClientTutorial.number(etape), etape.id(), shown.segment(), shown.local());
                return;
            }
            if (++moves > MAX_MOVES)
            {
                stuck(etape, "sous-étape « " + describe(shown) + " » jamais passée après " + MAX_MOVES + " essais");
                return;
            }
            if (shown.explain())
            {
                if (clickNext(mc))
                {
                    acted(MOVE_TICKS);
                }
                return;
            }
            final Anchors.Rect rect = shown.anchor() == null ? null : Anchors.get(shown.anchor());
            if (rect != null && rect.hidden() != 0)
            {
                screen.mouseScrolled(rect.centerX(), rect.y(), 0, rect.hidden() > 0 ? -1 : 1);
                nextAt = ticks + 3;
                return;
            }
            if (rect != null)
            {
                final int[] at = clickPoint(shown.anchor(), rect);
                SimulatedMouse.click(screen, at[0], at[1]);
                acted(MOVE_TICKS);
                return;
            }
            if (screen instanceof BuildModeScreen && !BuildMode.placed())
            {
                // The ground asked again with no new building placed: Valider was refused (« l'emprise touche … »).
                // Like a player, leave and go to the plan's next spot
                final int placedNow = ClientTutorial.placed(etape.building());
                if (placedNow != groundPlaced)
                {
                    groundPlaced = placedNow;
                    groundClicks = 0;
                }
                if (++groundClicks > 2 && cellUsed != null)
                {
                    refusedCells.add(cellUsed);
                    note("pose refusée en " + cellUsed.toShortString() + " : mode construction fermé (Échap), place suivante du plan");
                    screen.onClose();
                    cellUsed = null;
                    placeReady = false;
                    worldShot = true;
                    uses = 0;
                    groundClicks = 0;
                    acted(AFTER_SCREEN_TICKS);
                    return;
                }
                // « Clique sur le sol »: under the camera, which the /tp put over the plan's spot; a 2nd habitation a bit aside
                final int aside = Math.min(4, ClientTutorial.placed(etape.building())) * 40;
                SimulatedMouse.click(screen, screen.width / 2.0 - aside, screen.height / 2.0);
                acted(MOVE_TICKS * 2);
                return;
            }
            // An action with no target on this screen (the server's answer, a game under way): wait
            nextAt = ticks + MOVE_TICKS;
        }

        // --- In the world ---

        private static void inWorld(final Minecraft mc, final Parcours.Etape etape)
        {
            lastKey = null;
            if (Guides.courseGuide() == null)
            {
                waiting("chantier en cours ou réponse du serveur");
                return;
            }
            waitingFor = null;
            final boolean placing = etape.kind() == Parcours.Kind.BUILDING && etape.building() != null && (etape.counts() || etape.level() <= 1)
                                    && !ClientTutorial.objectiveDone(etape.id());
            if (placing)
            {
                if (!placeReady)
                {
                    placeReady = true;
                    final BlockPos cell = planCell(mc, etape);
                    cellUsed = cell;
                    if (cell != null && !cell.equals(mc.player.blockPosition()))
                    {
                        mc.player.connection.sendCommand("tp @s " + cell.getX() + " " + cell.getY() + " " + cell.getZ());
                        note("/tp sur la place du plan " + cell.toShortString() + " pour " + etape.building());
                        nextAt = ticks + 30;
                        return;
                    }
                }
                if (!worldShot)
                {
                    worldShot = true;
                    startShoot(null, ClientTutorial.number(etape), etape.id(), "monde", ++worldShots);
                    return;
                }
                keepStyle();
                if (++uses > 6)
                {
                    stuck(etape, "la baguette n'ouvre pas le catalogue");
                    return;
                }
                if (!select(mc, true))
                {
                    stuck(etape, "pas de baguette de construction dans la barre d'outils");
                    return;
                }
                mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
                note("baguette utilisée (clic droit)");
                acted(30);
                return;
            }
            final BlockPos target = Guides.worldTarget();
            if (target == null)
            {
                waiting("pas encore de cible dans le monde");
                return;
            }
            if (!target.equals(arrived))
            {
                final BlockPos feet = standNear(mc, target);
                if (feet == null)
                {
                    stuck(etape, "aucune place libre près du bloc de hutte " + target.toShortString());
                    return;
                }
                arrived = target;
                worldShot = false;
                if (blindStand)
                {
                    problem("aucune place avec vue directe sur le bloc de hutte " + target.toShortString() + " : clic sans le voir");
                }
                final double dx = target.getX() + 0.5 - (feet.getX() + 0.5);
                final double dy = target.getY() + 0.5 - (feet.getY() + mc.player.getEyeHeight());
                final double dz = target.getZ() + 0.5 - (feet.getZ() + 0.5);
                final float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
                final float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.1f %d %.1f %.1f %.1f", feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5,
                  yaw, pitch));
                note("/tp à " + Math.round(Math.sqrt(feet.distSqr(target))) + " blocs du bloc de hutte " + target.toShortString() + ", regard vers lui");
                nextAt = ticks + 30;
                return;
            }
            if (!worldShot)
            {
                worldShot = true;
                startShoot(null, ClientTutorial.number(etape), etape.id(), "monde", ++worldShots);
                return;
            }
            if (++uses > 6)
            {
                stuck(etape, "le clic droit sur le bloc de hutte " + target.toShortString() + " n'ouvre rien");
                return;
            }
            select(mc, false);
            final Vec3 eye = mc.player.getEyePosition();
            final net.minecraft.core.Direction face = net.minecraft.core.Direction.getNearest(eye.x - (target.getX() + 0.5), eye.y - (target.getY() + 0.5),
              eye.z - (target.getZ() + 0.5));
            final Vec3 hit = Vec3.atCenterOf(target).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
            mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(hit, face, target, false));
            note("clic droit sur le bloc de hutte " + target.toShortString() + " (main vide)");
            acted(30);
        }

        /**
         * The style every placing is played in. Left to chance, a run stopped at the farm: in 7 styles (Ancient Athens,
         * Shire, Colonial…) the farm's plan holds a scarecrow and the server refuses it.
         */
        private static final String STYLE = "Fortress";

        private static void keepStyle()
        {
            final var selected = com.ldtteam.structurize.storage.StructurePacks.getSelectedPack();
            if (selected != null && STYLE.equals(selected.getName()))
            {
                return;
            }
            for (final var pack : com.ldtteam.structurize.storage.StructurePacks.getPackMetas())
            {
                if (STYLE.equals(pack.getName()))
                {
                    note("style " + (selected == null ? "aucun" : selected.getName()) + " remplacé par " + STYLE);
                    com.ldtteam.structurize.storage.StructurePacks.switchSelectedPack(pack);
                    return;
                }
            }
            problem("style " + STYLE + " introuvable");
        }

        /**
         * The plan's spot for this placing: the spawn for the town hall, then the first spot of {@link #PLAN}, then of
         * {@link #FALLBACK}, far from every hut and inside the colony.
         */
        @Nullable
        private static BlockPos planCell(final Minecraft mc, final Parcours.Etape etape)
        {
            if ("townhall".equals(etape.building()) || spawn == null)
            {
                return spawn;
            }
            final IColonyView view = ClientTutorial.colony();
            final List<BlockPos> huts = new ArrayList<>();
            if (view != null)
            {
                for (final var building : view.getBuildings())
                {
                    huts.add(building.getPosition());
                }
            }
            final List<int[]> cells = new ArrayList<>(List.of(PLAN));
            cells.addAll(FALLBACK);
            for (final int[] cell : cells)
            {
                final int x = spawn.getX() + cell[0];
                final int z = spawn.getZ() + cell[1];
                boolean free = refusedCells.stream().noneMatch(r -> r.getX() == x && r.getZ() == z);
                for (final BlockPos hut : huts)
                {
                    free &= Math.abs(hut.getX() - x) >= 26 || Math.abs(hut.getZ() - z) >= 26;
                }
                if (free && (view == null || view.isCoordInColony(mc.level, new BlockPos(x, spawn.getY(), z))))
                {
                    // A chunk the client has not loaded answers the world's bottom: never below the spawn (flat world)
                    final int y = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    return new BlockPos(x, Math.max(y, spawn.getY()), z);
                }
            }
            problem("plan : plus de place libre dans la colonie, pose sur place");
            return mc.player.blockPosition();
        }

        /**
         * Where to stand to click a hut block: a free floor 1 to 4 blocks away (3 below to 2 above it: a guard tower's hut
         * block stands on a narrow platform, a step or a ladder away), whose eye is within the server's reach of the hut
         * block, the nearest to 2.5 blocks; under a roof first (inside the building). One whose eye sees the hut block
         * first beats any other; without one, the best spot in reach is kept and {@link #blindStand} is set (the server
         * accepts a click on a block out of sight: the run goes on, with a {@code !} line).
         */
        @Nullable
        private static BlockPos standNear(final Minecraft mc, final BlockPos hut)
        {
            BlockPos best = null;
            double bestScore = Double.MAX_VALUE;
            boolean bestSees = false;
            final double reach = mc.player.blockInteractionRange();
            for (int dx = -4; dx <= 4; dx++)
            {
                for (int dz = -4; dz <= 4; dz++)
                {
                    final double horizontal = Math.sqrt(dx * dx + dz * dz);
                    if (horizontal < 1 || horizontal > 4)
                    {
                        continue;
                    }
                    for (int dy = -3; dy <= 2; dy++)
                    {
                        final BlockPos feet = hut.offset(dx, dy, dz);
                        if (!free(mc, feet) || !free(mc, feet.above())
                              || !mc.level.getBlockState(feet.below()).isFaceSturdy(mc.level, feet.below(), net.minecraft.core.Direction.UP))
                        {
                            continue;
                        }
                        final Vec3 eye = new Vec3(feet.getX() + 0.5, feet.getY() + 1.62, feet.getZ() + 0.5);
                        if (eye.distanceTo(Vec3.atCenterOf(hut)) > reach)
                        {
                            continue;
                        }
                        final var clip = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, Vec3.atCenterOf(hut),
                          net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
                        final boolean sees = clip.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && clip.getBlockPos().equals(hut);
                        final double score = Math.abs(horizontal - 2.5) + Math.abs(dy) * 0.5 + (mc.level.canSeeSky(feet.above()) ? 2 : 0);
                        if (sees && !bestSees || sees == bestSees && score < bestScore)
                        {
                            bestScore = score;
                            bestSees = sees;
                            best = feet.immutable();
                        }
                    }
                }
            }
            blindStand = best != null && !bestSees;
            return best;
        }

        private static boolean free(final Minecraft mc, final BlockPos pos)
        {
            return mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty();
        }

        /**
         * Takes the build wand (true) or an empty hand (false) in the hotbar. False when there is none.
         */
        private static boolean select(final Minecraft mc, final boolean wand)
        {
            final var inventory = mc.player.getInventory();
            for (int slot = 0; slot < 9; slot++)
            {
                final var stack = inventory.getItem(slot);
                if (wand ? stack.getItem() instanceof com.ldtteam.structurize.items.ItemBuildTool : stack.isEmpty())
                {
                    inventory.selected = slot;
                    return true;
                }
            }
            return false;
        }

        @Nullable
        private static com.ldtteam.blockui.Pane pane(final com.ldtteam.blockui.Pane pane, final String id)
        {
            if (!pane.isVisible())
            {
                return null;
            }
            if (id.equals(pane.getID()) && pane.isEnabled())
            {
                return pane;
            }
            if (pane instanceof com.ldtteam.blockui.views.View view)
            {
                for (final com.ldtteam.blockui.Pane child : view.getChildren())
                {
                    final com.ldtteam.blockui.Pane found = pane(child, id);
                    if (found != null)
                    {
                        return found;
                    }
                }
            }
            return null;
        }

        // --- Captures ---

        private static void startShoot(@Nullable final Guides.Shown shown, final int number, final String stepId, final String guide, final int index)
        {
            shooting = true;
            shootIndex = 0;
            scaleSet = false;
            shot = shown;
            seq++;
            shotName = String.format(java.util.Locale.ROOT, "%03d-%02d_%s-%s-%d", seq, number, stepId, guide.replaceAll("[^A-Za-z0-9_]", "_"), index);
        }

        private static void shoot(final Minecraft mc) throws IOException
        {
            if (ticks < nextAt)
            {
                return;
            }
            if (shootIndex < SCALES.length)
            {
                if (!scaleSet)
                {
                    mc.options.guiScale().set(SCALES[shootIndex]);
                    mc.resizeDisplay();
                    scaleSet = true;
                    scaleSetAt = ticks;
                    framesAtScale = frames;
                    blackTries = 0;
                    nextAt = ticks + 6;
                    return;
                }
                // resizeDisplay clears the main render target: a capture taken before a frame is drawn again is all black.
                // The mode construction, which draws the world from its aerial camera, can take longer than 6 ticks per frame
                if (frames - framesAtScale < 2 && ticks - scaleSetAt < FRAME_WAIT_TICKS)
                {
                    nextAt = ticks + 1;
                    return;
                }
                if (!capture(mc, SCALES[shootIndex]))
                {
                    framesAtScale = frames;
                    scaleSetAt = ticks;
                    nextAt = ticks + 5;
                    return;
                }
                scaleSet = false;
                shootIndex++;
                nextAt = ticks + 1;
                return;
            }
            if (shootIndex == SCALES.length)
            {
                shootIndex++;
                if (shot != null && startRefusal(mc))
                {
                    nextAt = ticks + 4;
                    return;
                }
            }
            else
            {
                endRefusal(mc);
            }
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
            shooting = false;
            nextAt = ticks + 2;
        }

        /**
         * Writes the capture at this scale and what it shows. False, with nothing written, when the image is all black and
         * may be taken again ({@link #BLACK_TRIES}): the caller waits for new frames. The last try is written with
         * {@code ! capture noire}.
         */
        private static boolean capture(final Minecraft mc, final int scale) throws IOException
        {
            final String name = shotName + "_s" + scale + ".png";
            final boolean black;
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
            {
                black = black(image);
                if (black && ++blackTries < BLACK_TRIES)
                {
                    return false;
                }
                image.writeToFile(out().resolve(name));
            }
            final Screen screen = mc.screen;
            final int real = (int) mc.getWindow().getGuiScale();
            report.add(name + "  [" + (screen == null ? "none" : screen.getClass().getSimpleName()) + "]" + (real == scale ? "" : "  (échelle " + real + " au lieu de " + scale + ")"));
            if (black)
            {
                problem("capture noire après " + BLACK_TRIES + " essais");
            }
            else if (blackTries > 0)
            {
                note("capture reprise après " + blackTries + " image(s) noire(s)");
            }
            captureDetails(mc, screen, scale);
            return true;
        }

        /** Every 8th pixel of every 8th row darker than 8/255 on all three channels. */
        private static boolean black(final NativeImage image)
        {
            for (int y = 0; y < image.getHeight(); y += 8)
            {
                for (int x = 0; x < image.getWidth(); x += 8)
                {
                    final int abgr = image.getPixelRGBA(x, y);
                    if ((abgr & 0xFF) >= 8 || (abgr >> 8 & 0xFF) >= 8 || (abgr >> 16 & 0xFF) >= 8)
                    {
                        return false;
                    }
                }
            }
            return true;
        }

        private static void captureDetails(final Minecraft mc, @Nullable final Screen screen, final int scale)
        {
            if (shot == null)
            {
                final Guides.Card card = Guides.card();
                note(card == null ? "carte : aucune" : "carte « " + card.title() + " » : " + card.action() + (card.status() == null ? "" : " (" + card.status() + ")"));
                if (scale == SCALES[0] && arrived != null && Guides.worldTarget() != null)
                {
                    arrow(mc, true);
                }
                return;
            }
            final Guides.Shown now = screen == null ? null : Guides.shown(screen);
            if (now == null || !now.guideId().equals(shot.guideId()) || now.index() != shot.index())
            {
                problem("la bulle a changé pendant la capture : " + describe(now));
                return;
            }
            note("tuto " + now.guideId() + " #" + now.index() + (now.explain() ? " (explication)" : " (action)") + " « " + shorten(now.text()) + " »");
            if (now.anchor() != null)
            {
                final Anchors.Rect rect = Anchors.get(now.anchor());
                if (rect == null)
                {
                    problem("nospot " + now.anchor());
                }
                else if (rect.hidden() != 0)
                {
                    note("spot-offscreen " + now.anchor() + " (« Fais défiler »)");
                }
                else
                {
                    note("spot " + now.anchor() + " " + rect.x() + " " + rect.y() + " " + rect.width() + " " + rect.height());
                }
            }
            final ClickGate.Frame frame = Overlay.lastFrame(screen);
            final BubblePlacement.Box bubble = frame.bubble();
            if (bubble == null)
            {
                problem("pas de bulle dessinée");
                return;
            }
            final String box = bubble.x() + " " + bubble.y() + " " + bubble.width() + " " + bubble.height();
            if (bubble.x() < 0 || bubble.y() < 0 || bubble.x() + bubble.width() > screen.width || bubble.y() + bubble.height() > screen.height)
            {
                problem("bubble-cut " + box + " (écran " + screen.width + "x" + screen.height + ")");
            }
            else if (Overlay.lastOverSpot(screen))
            {
                problem("bubble-over-spot " + box + " couvre " + now.anchor());
            }
            else
            {
                note("bubble " + box + (now.explain() ? " ; « Suivant »" : ""));
            }
            if (now.explain() && frame.next() == null)
            {
                problem("explication sans « Suivant » dessiné");
            }
        }

        // --- Bookkeeping ---

        /**
         * {@code ! écran ouvert seul}: a screen that appears with no click, use or Valider in the {@link #ALONE_TICKS} before
         * it. The founding covenant and the farm's crop choice answer Valider: accepted exceptions (fiche, default 8).
         */
        private static void watchScreen(final Minecraft mc)
        {
            final Screen screen = mc.screen;
            if (screen == lastScreen)
            {
                return;
            }
            lastScreen = screen;
            unguidedSince = -1;
            if (screen == null)
            {
                nextAt = Math.max(nextAt, ticks + AFTER_SCREEN_TICKS);
                return;
            }
            screenStep = lastNumber;
            placeReady = false;
            final String name = screen.getClass().getSimpleName();
            if (ticks - lastAction > ALONE_TICKS)
            {
                if (screen instanceof com.ldtteam.blockui.BOScreen || screen instanceof fr.kodistan.interregne.client.blocks.CropChoiceScreen)
                {
                    note("écran " + name + " ouvert " + (ticks - lastAction) / 20 + " s après la dernière action (exception acceptée : réponse à Valider)");
                }
                else
                {
                    problem("écran ouvert seul : " + name + " (" + (ticks - lastAction) / 20 + " s après la dernière action)");
                }
            }
        }

        private static void acted(final int wait)
        {
            lastAction = ticks;
            nextAt = ticks + wait;
        }

        private static void waiting(final String why)
        {
            if (!why.equals(waitingFor))
            {
                waitingFor = why;
                note("attente : " + why);
            }
            nextAt = ticks + 10;
        }

        private static void stuck(@Nullable final Parcours.Etape etape, final String why)
        {
            final int done = Math.max(0, Math.min(limit, lastNumber - 1));
            problem("rejeu bloqué à l'étape " + lastNumber + (etape == null ? "" : " " + etape.id()) + " : " + why);
            end("rejeu : " + done + "/" + limit + " étapes faites");
        }

        private static void end(final String line)
        {
            if (lastNumber > 0 && lastNumber <= limit)
            {
                report.add("étape " + lastNumber + " en cours depuis " + (ticks - stepStart) / 20 + " s");
            }
            report.add(line);
            InterregneMod.LOGGER.info("UiShot {}", line);
            phase = Phase.DONE;
        }
    }
}
