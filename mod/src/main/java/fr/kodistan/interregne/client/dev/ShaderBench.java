package fr.kodistan.interregne.client.dev;

import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Dev-only shader benchmark: how much each set of shader options costs the GPU, measured in the real game, and what it
 * looks like, so a shaderpack's settings can be tuned on numbers instead of guesses.
 * <p>
 * Drop {@code shaderbench/request.properties} in the client's game directory:
 * <pre>
 * world=Cite_test_80             (opened from the title screen when no world is loaded)
 * pack=Solas Shader V3.9.zip     (the shaderpack in shaderpacks/ whose options file is swapped)
 * configs=shaderbench/configs    (a folder of option files, one *.txt per configuration, in the format Iris writes
 *                                 next to the pack; a file named off.txt means shaders disabled, the vanilla baseline)
 * poses=shaderbench/poses.txt    (one pose per line: "name x y z yaw pitch [time [x2 y2 z2]]", the camera's own
 *                                 position; with x2 y2 z2, a crossing: while the crowd is watched, the camera walks in a
 *                                 straight line to there, through the crowd and across the model/impostor swap)
 * size=1920x1080                 (optional: window size, default 1920x1080)
 * distance=12                    (optional: render distance in chunks, default 12)
 * frames=150                     (optional: frames measured per pose and configuration)
 * baseline=00_defaut             (optional: this configuration is measured again before each of the others, named
 *                                 00_defaut@0, 00_defaut@1..., so drift can be taken out of the comparison)
 * quit=true                      (optional: close the game once done)
 * repeat=3                       (optional: the whole list of configurations measured this many times over, named
 *                                 off#1, off#2..., so the noise between two identical measures can be read)
 * final=shaderbench/solas.txt     (optional: one more configuration, measured once at the end; with a shaderpack, the
 *                                 crowd's look under it is judged on its pictures)
 * foule_budget=160               (optional: the crowd's settings for this run, see client/cite/foule/FouleNiveaux)
 * foule_proche=24
 * foule_ticks=200                (optional: ticks the crowd's steps are watched at each pose, however fast the frames go)
 * rafale=8                       (optional: at a pose whose name holds "rafale", this many pictures taken while the crowd
 * rafale_pas=2                    is watched, one every rafale_pas ticks, same camera: &lt;config&gt;__&lt;pose&gt;__r01.png…)
 * </pre>
 * Each line of the results also gives {@code cpu_ms}, the CPU time of a frame from {@link RenderFrameEvent.Pre} to
 * {@link RenderFrameEvent.Post} of that same frame (the wait for the GPU and the frame-rate cap are outside it),
 * {@code mspt}, the integrated server's mean tick time while frames are measured, and the passers-by within 128 blocks of
 * the camera: the old crowd's strollers as entities, the crowd walked by the client, and how many of the latter were drawn
 * as a model and as impostors on the last frame (mod/docs/cite-imperiale-foule.md, measure before and after); then
 * {@code foule_pas_max}, the longest step in plan a passer-by within 64 blocks took in a tick while the crowd was
 * watched (the model/impostor swap at 48 blocks inside that range), {@code foule_sauts}, how many steps were longer than
 * 0.25 block in 3D (a jump: none is expected), and {@code foule_ticks}, how many ticks were watched.
 * For each configuration, the options file is written and Iris reloads the pack; at each pose the chunks are left to
 * settle, then the GPU time of every frame is read with OpenGL timer queries, which do not depend on the frame-rate cap
 * of the background mode. Results go to {@code shaderbench/out/results.csv} with one picture per pose and
 * configuration, and {@code shaderbench/done.txt} reports errors. The pack's own options file is put back at the end.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ShaderBench
{
    private static final int LOAD_TIMEOUT_TICKS = 20 * 180;
    private static final int RELOAD_TICKS = 60;
    private static final int MIN_SETTLE_TICKS = 40;
    private static final int MAX_SETTLE_TICKS = 300;
    private static final int STABLE_TICKS = 20;
    private static final int WARMUP_FRAMES = 20;
    private static final int RING = 16;

    private enum Phase
    {
        IDLE, LOADING, CONFIG, RELOADING, MOVE, SETTLE, MEASURE, DONE
    }

    /** {@code tx ty tz}: where the camera walks to while the crowd is watched; NaN for a still camera. */
    private record Pose(String name, double x, double y, double z, float yaw, float pitch, long time, double tx, double ty, double tz)
    {
        boolean traverse()
        {
            return !Double.isNaN(tx);
        }
    }

    private record Config(String name, String options)
    {
    }

    private static Phase phase = Phase.IDLE;
    private static boolean savedTutorial;
    private static int ticks;
    private static String world;
    private static String pack;
    private static boolean worldAsked;
    private static boolean quit;
    private static int width;
    private static int height;
    private static int distance;
    private static int frames;
    private static int crowdTicksWanted;
    private static int burst;
    private static int burstStep;
    private static final List<Pose> poses = new ArrayList<>();
    private static final List<Config> configs = new ArrayList<>();
    private static int configIndex;
    private static int poseIndex;
    private static int stable;
    private static int lastSections;
    private static final List<String> report = new ArrayList<>();
    private static final List<String> csv = new ArrayList<>();
    private static Path savedOptions;
    private static boolean hadOptions;
    private static boolean savedShadersOn;
    private static long started;

    // Frame timing, render thread only
    private static boolean measuring;
    private static int[] startQueries;
    private static int[] endQueries;
    private static final boolean[] pending = new boolean[RING];
    private static int frameIndex;
    private static final List<Double> gpuMs = new ArrayList<>();
    private static final List<Double> cpuMs = new ArrayList<>();
    private static long frameStartNanos;
    private static final List<Double> tickMs = new ArrayList<>();
    private static long tickStartNanos;
    private static final List<Double> msptSamples = new ArrayList<>();
    private static final double CROWD_RANGE = 128;
    /**
     * The crowd's steps are watched within this range of the camera: the model is drawn within 48 blocks, so the swap to
     * the impostor happens inside it.
     */
    private static final double STEP_RANGE = 64;
    /** A step longer than this in a tick (3D) counts as a jump: the walk and both offsets never go past 0.15. */
    private static final double JUMP = 0.25;
    private static double crowdStepMax;
    private static int crowdJumps;
    private static int crowdTicks;
    private static int burstShots;

    private ShaderBench()
    {
    }

    /**
     * While frames are timed, the frame-rate cap of the background mode is lifted (a few seconds per measure): capped at
     * 30 frames a second, the GPU lowers its clocks and every timing drifts with them.
     */
    public static boolean isMeasuring()
    {
        return measuring;
    }

    private static Path dir()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("shaderbench");
    }

    @SubscribeEvent
    public static void onFrameStart(final RenderFrameEvent.Pre event)
    {
        if (!measuring)
        {
            return;
        }
        if (startQueries == null)
        {
            startQueries = new int[RING];
            endQueries = new int[RING];
            GL15C.glGenQueries(startQueries);
            GL15C.glGenQueries(endQueries);
        }
        final int slot = frameIndex % RING;
        if (pending[slot])
        {
            // The frame that used this slot sixteen frames ago is long finished on the GPU
            final long begin = GL33C.glGetQueryObjecti64(startQueries[slot], GL15C.GL_QUERY_RESULT);
            final long end = GL33C.glGetQueryObjecti64(endQueries[slot], GL15C.GL_QUERY_RESULT);
            pending[slot] = false;
            if (frameIndex - RING >= WARMUP_FRAMES)
            {
                gpuMs.add((end - begin) / 1_000_000.0);
            }
        }
        frameStartNanos = System.nanoTime();
        GL33C.glQueryCounter(startQueries[slot], GL33C.GL_TIMESTAMP);
    }

    @SubscribeEvent
    public static void onFrameEnd(final RenderFrameEvent.Post event)
    {
        if (!measuring)
        {
            return;
        }
        final int slot = frameIndex % RING;
        GL33C.glQueryCounter(endQueries[slot], GL33C.GL_TIMESTAMP);
        if (frameStartNanos != 0 && frameIndex >= WARMUP_FRAMES)
        {
            cpuMs.add((System.nanoTime() - frameStartNanos) / 1_000_000.0);
        }
        frameStartNanos = 0;
        pending[slot] = true;
        frameIndex++;
    }

    /** The client's own ticks (particles, animations) happen outside the frames timed above: {@code tick_client_ms}. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void onTickStart(final ClientTickEvent.Pre event)
    {
        tickStartNanos = measuring ? System.nanoTime() : 0;
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onTickEnd(final ClientTickEvent.Post event)
    {
        if (measuring && tickStartNanos != 0)
        {
            tickMs.add((System.nanoTime() - tickStartNanos) / 1_000_000.0);
        }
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
                case CONFIG -> applyConfig(mc);
                case RELOADING ->
                {
                    if (ticks >= RELOAD_TICKS)
                    {
                        poseIndex = 0;
                        phase = Phase.MOVE;
                    }
                }
                case MOVE -> move(mc);
                case SETTLE -> settle(mc);
                case MEASURE -> measure(mc);
                case DONE -> finish(mc);
            }
        }
        catch (final Exception e)
        {
            report.add("ERROR in " + phase + ": " + e);
            InterregneMod.LOGGER.error("ShaderBench failed", e);
            measuring = false;
            phase = Phase.DONE;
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
        csv.clear();
        poses.clear();
        configs.clear();
        started = System.currentTimeMillis();
        world = props.getProperty("world", "").trim();
        pack = props.getProperty("pack", "").trim();
        quit = Boolean.parseBoolean(props.getProperty("quit", "false").trim());
        final String[] size = props.getProperty("size", "1920x1080").trim().split("x");
        width = Integer.parseInt(size[0]);
        height = Integer.parseInt(size[1]);
        distance = Integer.parseInt(props.getProperty("distance", "12").trim());
        frames = Integer.parseInt(props.getProperty("frames", "150").trim());
        crowdTicksWanted = Integer.parseInt(props.getProperty("foule_ticks", "200").trim());
        burst = Integer.parseInt(props.getProperty("rafale", "8").trim());
        burstStep = Math.max(1, Integer.parseInt(props.getProperty("rafale_pas", "2").trim()));
        fr.kodistan.interregne.client.cite.foule.FouleRenderer.niveaux = new fr.kodistan.interregne.client.cite.foule.FouleNiveaux(
          Integer.parseInt(props.getProperty("foule_budget", String.valueOf(fr.kodistan.interregne.client.cite.foule.FouleNiveaux.DEFAUT.budget)).trim()),
          Double.parseDouble(props.getProperty("foule_proche", String.valueOf(fr.kodistan.interregne.client.cite.foule.FouleNiveaux.DEFAUT.proche)).trim()),
          fr.kodistan.interregne.client.cite.foule.FouleNiveaux.DEFAUT.moyen, fr.kodistan.interregne.client.cite.foule.FouleNiveaux.DEFAUT.loin);

        final Path poseFile = mc.gameDirectory.toPath().resolve(props.getProperty("poses", "shaderbench/poses.txt").trim());
        for (final String line : Files.readAllLines(poseFile, StandardCharsets.UTF_8))
        {
            final String l = line.trim();
            if (l.isEmpty() || l.startsWith("#"))
            {
                continue;
            }
            final String[] p = l.split("\\s+");
            poses.add(new Pose(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
              Float.parseFloat(p[4]), Float.parseFloat(p[5]), p.length > 6 ? Long.parseLong(p[6]) : 6000,
              p.length > 9 ? Double.parseDouble(p[7]) : Double.NaN, p.length > 9 ? Double.parseDouble(p[8]) : Double.NaN,
              p.length > 9 ? Double.parseDouble(p[9]) : Double.NaN));
        }
        final Path configDir = mc.gameDirectory.toPath().resolve(props.getProperty("configs", "shaderbench/configs").trim());
        try (Stream<Path> files = Files.list(configDir))
        {
            for (final Path file : files.filter(f -> f.toString().endsWith(".txt")).sorted().toList())
            {
                final String name = file.getFileName().toString().replace(".txt", "");
                configs.add(new Config(name, Files.readString(file, StandardCharsets.UTF_8)));
            }
        }
        // GPU clocks and heat drift over a long run: the reference configuration measured again before each other one lets
        // every configuration be compared with a reference taken a minute earlier, not half an hour earlier
        final String baseline = props.getProperty("baseline", "").trim();
        final Config reference = configs.stream().filter(c -> c.name().equals(baseline)).findFirst().orElse(null);
        if (reference != null)
        {
            final List<Config> interleaved = new ArrayList<>();
            int round = 0;
            for (final Config config : configs)
            {
                if (config != reference)
                {
                    interleaved.add(new Config(reference.name() + "@" + round++, reference.options()));
                    interleaved.add(config);
                }
            }
            interleaved.add(new Config(reference.name() + "@" + round, reference.options()));
            configs.clear();
            configs.addAll(interleaved);
        }
        final int repeat = Integer.parseInt(props.getProperty("repeat", "1").trim());
        if (repeat > 1)
        {
            final List<Config> rounds = new ArrayList<>();
            for (int r = 1; r <= repeat; r++)
            {
                for (final Config config : configs)
                {
                    rounds.add(new Config(config.name() + "#" + r, config.options()));
                }
            }
            configs.clear();
            configs.addAll(rounds);
        }
        final String last = props.getProperty("final", "").trim();
        if (!last.isEmpty())
        {
            final Path file = mc.gameDirectory.toPath().resolve(last);
            configs.add(new Config(file.getFileName().toString().replace(".txt", ""), Files.readString(file, StandardCharsets.UTF_8)));
        }
        if (pack.isEmpty() || poses.isEmpty() || configs.isEmpty())
        {
            report.add("ERROR pack, poses and configs are all required");
            phase = Phase.DONE;
            return;
        }
        savedOptions = IrisBridge.shaderpacks().resolve(pack + ".txt");
        hadOptions = Files.exists(savedOptions);
        if (hadOptions)
        {
            Files.copy(savedOptions, dir().resolve("options-saved.txt"), StandardCopyOption.REPLACE_EXISTING);
        }
        savedShadersOn = IrisBridge.shadersEnabled();
        csv.add("config,pose,gpu_ms_avg,gpu_ms_median,gpu_ms_p95,cpu_ms_avg,frames,mspt,passants_entites,passants_foule,foule_modele,foule_imposteurs,foule_pas_max,foule_sauts,foule_ticks,tick_client_ms");
        InterregneMod.LOGGER.info("ShaderBench: {} configurations x {} poses, world '{}'", configs.size(), poses.size(), world);
        worldAsked = false;
        configIndex = 0;
        // The tutorial's HUD card and 3D arrow would be in the pictures and in the measured frames
        savedTutorial = ClientTutorial.suspended();
        ClientTutorial.setSuspended(true);
        ticks = 0;
        phase = Phase.LOADING;
    }

    private static void load(final Minecraft mc)
    {
        if (ticks > LOAD_TIMEOUT_TICKS)
        {
            report.add("ERROR timed out opening the world");
            phase = Phase.DONE;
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
        final IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || server.getPlayerList().getPlayer(mc.player.getUUID()) == null)
        {
            return;
        }
        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), width, height);
        mc.resizeDisplay();
        mc.options.hideGui = true;
        // la caméra à l'épaule (Shoulder Surfing) montrait la tête translucide du spectateur au milieu de chaque vue
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.pauseOnLostFocus = false;
        mc.options.cloudStatus().set(CloudStatus.OFF);
        mc.options.renderDistance().set(distance);
        mc.options.enableVsync().set(false);
        mc.getWindow().updateVsync(false);
        mc.options.framerateLimit().set(260);
        final UUID id = mc.player.getUUID();
        server.submit(() -> {
            server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            server.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            server.overworld().setWeatherParameters(100000, 0, false, false);
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.setGameMode(GameType.SPECTATOR);
            }
        }).join();
        phase = Phase.CONFIG;
    }

    private static void applyConfig(final Minecraft mc) throws Exception
    {
        if (configIndex >= configs.size())
        {
            phase = Phase.DONE;
            return;
        }
        final Config config = configs.get(configIndex);
        final boolean off = config.name().equals("off") || config.name().startsWith("off#");
        if (!off)
        {
            Files.writeString(savedOptions, config.options(), StandardCharsets.UTF_8);
        }
        IrisBridge.setShaders(!off, pack);
        IrisBridge.reload();
        final String loaded = IrisBridge.currentPack();
        if (!off && (loaded == null || !loaded.equals(pack)))
        {
            report.add("ERROR " + config.name() + ": Iris did not load the pack (current: " + loaded + "), see the log for the compile error");
        }
        report.add("config " + config.name() + " loaded, pack " + loaded);
        ticks = 0;
        phase = Phase.RELOADING;
    }

    private static void move(final Minecraft mc)
    {
        if (poseIndex >= poses.size())
        {
            configIndex++;
            phase = Phase.CONFIG;
            return;
        }
        final IntegratedServer server = mc.getSingleplayerServer();
        final Pose pose = poses.get(poseIndex);
        final UUID id = mc.player.getUUID();
        server.execute(() -> {
            server.overworld().setDayTime(pose.time());
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.teleportTo(server.overworld(), pose.x(), pose.y() - player.getEyeHeight(), pose.z(), pose.yaw(), pose.pitch());
            }
        });
        ticks = 0;
        stable = 0;
        lastSections = -1;
        phase = Phase.SETTLE;
    }

    private static void settle(final Minecraft mc)
    {
        if (mc.screen != null)
        {
            mc.setScreen(null);
        }
        final int sections = mc.levelRenderer.countRenderedSections();
        final boolean calm = sections > 0 && Math.abs(sections - lastSections) <= Math.max(2, sections / 300);
        stable = calm ? stable + 1 : 0;
        lastSections = sections;
        if (ticks < MIN_SETTLE_TICKS || (stable < STABLE_TICKS && ticks < MAX_SETTLE_TICKS))
        {
            return;
        }
        if (ticks >= MAX_SETTLE_TICKS)
        {
            report.add("TIMEOUT settling " + configs.get(configIndex).name() + " / " + poses.get(poseIndex).name()  + " (" + sections + " sections)");
        }
        gpuMs.clear();
        cpuMs.clear();
        tickMs.clear();
        tickStartNanos = 0;
        msptSamples.clear();
        crowdStepMax = 0;
        crowdJumps = 0;
        crowdTicks = 0;
        burstShots = 0;
        frameStartNanos = 0;
        frameIndex = 0;
        Arrays.fill(pending, false);
        measuring = true;
        ticks = 0;
        phase = Phase.MEASURE;
    }

    private static void measure(final Minecraft mc) throws IOException
    {
        final IntegratedServer server = mc.getSingleplayerServer();
        if (server != null)
        {
            msptSamples.add(server.getAverageTickTimeNanos() / 1_000_000.0);
        }
        final Config config = configs.get(configIndex);
        final Pose pose = poses.get(poseIndex);
        if (crowdTicks < crowdTicksWanted)
        {
            final net.minecraft.world.phys.Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
            final double[] steps = fr.kodistan.interregne.client.cite.foule.FouleClient.pasDuTick(eye.x, eye.z, STEP_RANGE, JUMP);
            crowdStepMax = Math.max(crowdStepMax, steps[0]);
            crowdJumps += (int) steps[1];
            crowdTicks++;
            if (pose.traverse() && server != null)
            {
                // One even step per tick, from the pose to its end: the player walks through the crowd
                final double f = Math.min(1, crowdTicks / (double) Math.max(1, crowdTicksWanted));
                final double x = pose.x() + (pose.tx() - pose.x()) * f;
                final double y = pose.y() + (pose.ty() - pose.y()) * f;
                final double z = pose.z() + (pose.tz() - pose.z()) * f;
                final UUID id = mc.player.getUUID();
                server.execute(() -> {
                    final ServerPlayer player = server.getPlayerList().getPlayer(id);
                    if (player != null)
                    {
                        player.teleportTo(server.overworld(), x, y - player.getEyeHeight(), z, pose.yaw(), pose.pitch());
                    }
                });
            }
            if (pose.name().contains("rafale") && burstShots < burst && crowdTicks % burstStep == 0)
            {
                burstShots++;
                try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
                {
                    image.writeToFile(dir().resolve("out").resolve(String.format(Locale.ROOT, "%s__%s__r%02d.png", config.name(), pose.name(), burstShots)));
                }
            }
        }
        if ((gpuMs.size() < frames || crowdTicks < crowdTicksWanted) && ticks < 20 * 60)
        {
            return;
        }
        measuring = false;
        final double[] gpu = gpuMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        final double cpu = cpuMs.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        if (gpu.length == 0)
        {
            report.add("ERROR no GPU timing for " + config.name() + " / " + pose.name());
        }
        else
        {
            final double avg = Arrays.stream(gpu).average().orElse(0);
            final double mspt = msptSamples.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            final net.minecraft.world.phys.Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            int strollers = 0;
            for (final net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering())
            {
                if (e instanceof fr.kodistan.interregne.cite.shop.ShopkeeperEntity keeper && fr.kodistan.interregne.cite.shop.Vendors.STROLLERS.contains(keeper.vendor())
                      && e.distanceToSqr(cam) <= CROWD_RANGE * CROWD_RANGE)
                {
                    strollers++;
                }
            }
            final int crowd = fr.kodistan.interregne.client.cite.foule.FouleClient.autour(cam.x, cam.z, CROWD_RANGE);
            csv.add(String.format(Locale.ROOT, "%s,%s,%.3f,%.3f,%.3f,%.3f,%d,%.3f,%d,%d,%d,%d,%.4f,%d,%d,%.3f", config.name(), pose.name(), avg, gpu[gpu.length / 2],
              gpu[Math.min(gpu.length - 1, (int) (gpu.length * 0.95))], cpu, gpu.length, mspt, strollers, crowd,
              fr.kodistan.interregne.client.cite.foule.FouleRenderer.dessinesModele(), fr.kodistan.interregne.client.cite.foule.FouleRenderer.dessinesImposteurs(),
              crowdStepMax, crowdJumps, crowdTicks, tickMs.stream().mapToDouble(Double::doubleValue).average().orElse(0)));
        }
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
        {
            image.writeToFile(dir().resolve("out").resolve(config.name() + "__" + pose.name() + ".png"));
        }
        Files.write(dir().resolve("out").resolve("results.csv"), csv, StandardCharsets.UTF_8);
        poseIndex++;
        phase = Phase.MOVE;
    }

    private static void finish(final Minecraft mc)
    {
        measuring = false;
        try
        {
            if (savedOptions != null)
            {
                if (hadOptions)
                {
                    Files.copy(dir().resolve("options-saved.txt"), savedOptions, StandardCopyOption.REPLACE_EXISTING);
                }
                else
                {
                    Files.deleteIfExists(savedOptions);
                }
                IrisBridge.setShaders(savedShadersOn, pack);
                IrisBridge.reload();
            }
        }
        catch (final Exception e)
        {
            report.add("ERROR putting the pack's options back: " + e);
        }
        report.add("ran in " + (System.currentTimeMillis() - started) / 1000 + " s, " + (csv.size() - 1) + " measures");
        try
        {
            Files.createDirectories(dir().resolve("out"));
            Files.write(dir().resolve("out").resolve("results.csv"), csv, StandardCharsets.UTF_8);
            Files.write(dir().resolve("done.txt"), report, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("ShaderBench could not write its report", e);
        }
        InterregneMod.LOGGER.info("ShaderBench done");
        ClientTutorial.setSuspended(savedTutorial);
        phase = Phase.IDLE;
        if (quit)
        {
            mc.stop();
        }
    }

    /**
     * Iris is only in the game at run time (it comes with the launcher pack and the dev environment, not with the build
     * classpath), so it is reached by reflection.
     */
    private static final class IrisBridge
    {
        private static Class<?> iris() throws ClassNotFoundException
        {
            return Class.forName("net.irisshaders.iris.Iris");
        }

        static Path shaderpacks() throws IOException
        {
            try
            {
                return (Path) iris().getMethod("getShaderpacksDirectory").invoke(null);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IOException("Iris is not in the game", e);
            }
        }

        static boolean shadersEnabled() throws IOException
        {
            try
            {
                final Object config = iris().getMethod("getIrisConfig").invoke(null);
                return (boolean) config.getClass().getMethod("areShadersEnabled").invoke(config);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IOException("Iris is not in the game", e);
            }
        }

        static void setShaders(final boolean on, final String pack) throws IOException
        {
            try
            {
                final Object config = iris().getMethod("getIrisConfig").invoke(null);
                config.getClass().getMethod("setShaderPackName", String.class).invoke(config, pack);
                config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, on);
                config.getClass().getMethod("save").invoke(config);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IOException("Iris is not in the game", e);
            }
        }

        static void reload() throws IOException
        {
            try
            {
                iris().getMethod("reload").invoke(null);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IOException("Iris reload failed", e);
            }
        }

        static String currentPack()
        {
            try
            {
                return (String) iris().getMethod("getCurrentPackName").invoke(null);
            }
            catch (final ReflectiveOperationException e)
            {
                return null;
            }
        }
    }
}
