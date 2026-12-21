package fr.kodistan.interregne.client.dev;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.dev.RouteDev;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Dev-only world capture, so a route can be looked at in the real game without anyone at the keyboard.
 * <p>
 * Drop {@code routeshot/request.properties} in the client's game directory:
 * <pre>
 * world=Routes_A                 (optional: opened from the title screen when no world is loaded)
 * shots=routeshot/shots.txt      (optional, relative to the game directory: one pose per line,
 *                                 "name x y z yaw pitch [time]" — time of day in ticks, 18000 for midnight, kept for the next poses — the camera's own position, Minecraft degrees;
 *                                 empty lines and lines starting with # are skipped; a line
 *                                 "find name block[prop=value,...] x z radius count distance [time]" looks for that block
 *                                 within radius of x z and frames up to count of them, see {@link Find}; a line
 *                                 "cmd command" runs that server command when its turn comes, between two poses)
 * posts=x,z;x,z;...             (optional: a Poste commercial set on the ground of each column first)
 * routes=ax,ay,az,bx,by,bz;...   (optional: routes laid at once through {@link RouteDev#build} next; the poses
 *                                 each one proposes for itself are captured after those of the pose file)
 * clicks=x,z,sneak;...           (optional: after the routes, the player right-clicks the Poste commercial of each
 *                                 column in turn — sneaking when sneak is true — as someone playing would)
 * clickwait=300                  (optional: ticks left to each click to do its work before the next)
 * show=true                      (optional: the routes rise through a real site instead of being laid at once)
 * home=x,y,z,yaw,pitch           (optional: where the player is left at the end, in creative — with quit=true
 *                                 the world is saved that way, ready to be opened and played)
 * dimension=interregne:arene_portes (optional: the dimension the poses are taken in, the overworld otherwise)
 * size=1280x720                  (optional: window size)
 * settle=60                      (optional: ticks to wait at least after each teleport)
 * quit=true                      (optional: close the game once done)
 * commands=cmd;cmd;...           (optional: server commands run once the world is open, before the routes and poses)
 * gui=true                       (optional: keep the interface (HUD) visible in the captures)
 * </pre>
 * The player is put in spectator at noon under a clear sky, the interface hidden; each pose is captured into
 * {@code routeshot/out/<name>.png} once the chunks around it have stopped arriving, then {@code routeshot/done.txt}
 * lists the routes, the files and any error.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class RouteShot
{
    private static final int LOAD_TIMEOUT_TICKS = 20 * 180;
    private static final int STABLE_TICKS = 20;
    private static final int SHOT_TIMEOUT_TICKS = 700;
    private static final int RENDER_DISTANCE = 16;

    private enum Phase
    {
        IDLE, LOADING, SETUP, ROUTES, MOVE, WAIT, DONE
    }

    /** time: time of day in ticks (6000 noon, 18000 midnight), or -1 to leave the clock where the previous pose put it. */
    /** command: a "cmd" line of the pose file, run on the server when its turn comes, nothing captured (a cut through the ground). */
    private record Pose(String name, double x, double y, double z, float yaw, float pitch, long time, @javax.annotation.Nullable String command)
    {
        Pose(final String name, final double x, final double y, final double z, final float yaw, final float pitch, final long time)
        {
            this(name, x, y, z, yaw, pitch, time, null);
        }
    }

    /**
     * A pose line that names a block instead of a camera position, for things whose coordinates nobody knows by heart (the
     * ~117 rampart banners): the blocks matching {@code block} and {@code props} within {@code radius} of {@code x z} are
     * looked up on the server, the nearest first, a few blocks apart, and each gets a camera {@code distance} blocks in front
     * of it (its {@code facing}, else whichever side is clear), stepped closer until the camera stands in the open with a
     * clear line to it. The aim is 1.5 blocks under the block's centre: the middle of a cloth hung from it. Poses are named
     * {@code name_1}, {@code name_2}... and take the place of the line among the others; done.txt lists what was found.
     */
    private record Find(String name, String block, Map<String, String> props, int x, int z, int radius, int count, double distance, long time, int at)
    {
    }

    private static final List<Find> finds = new ArrayList<>();
    private static CompletableFuture<List<List<Pose>>> findPending;

    private static Phase phase = Phase.IDLE;
    private static boolean savedTutorial;
    private static int ticks;
    private static String world;
    private static ResourceKey<Level> dimension = Level.OVERWORLD;
    private static boolean worldAsked;
    private static int width;
    private static int height;
    private static int settle;
    /** Chunks; "distance" in the request, for wide views such as the imperial city (defaults to 16). */
    private static int renderDistance;
    private static boolean quit;
    private static final List<Pose> poses = new ArrayList<>();
    private static final List<BlockPos[]> routes = new ArrayList<>();
    private static final List<Integer> routeLevels = new ArrayList<>();
    private static final List<Boolean> routeWar = new ArrayList<>();
    private static final List<Boolean> routePeace = new ArrayList<>();
    private static final List<int[]> posts = new ArrayList<>();
    private static double[] home;
    private static boolean show;
    private static boolean gui;
    private static final List<String> commands = new ArrayList<>();
    private static final List<int[]> clicks = new ArrayList<>();
    private static int clickWait;
    private static int clickIndex;
    private static int clickTimer;
    private static int index;
    private static CompletableFuture<?> pending;
    private static int stable;
    private static int lastSections;
    /** Section count when the current run of "still" ticks began: the drift is measured from it, not tick to tick. */
    private static int stableBase;
    private static int lastChunks;
    private static final List<String> report = new ArrayList<>();
    private static long started;

    private static boolean optionsSaved;
    private static int savedWidth;
    private static int savedHeight;
    private static boolean savedHideGui;
    private static boolean savedPause;
    private static CloudStatus savedClouds;
    private static int savedDistance;

    private RouteShot()
    {
    }

    private static Path dir()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("routeshot");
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
                case SETUP -> setup(mc);
                case ROUTES -> routes(mc);
                case MOVE -> move(mc);
                case WAIT -> capture(mc);
                case DONE -> finish(mc);
            }
        }
        catch (final Exception e)
        {
            report.add("ERROR in " + phase + (phase == Phase.MOVE || phase == Phase.WAIT ? " at " + poses.get(index).name() : "") + ": " + e);
            InterregneMod.LOGGER.error("RouteShot failed", e);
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
        poses.clear();
        finds.clear();
        findPending = null;
        routes.clear();
        routeLevels.clear();
        routeWar.clear();
        routePeace.clear();
        index = 0;
        pending = null;
        worldAsked = false;
        optionsSaved = false;
        started = System.currentTimeMillis();
        world = props.getProperty("world", "").trim();
        dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(props.getProperty("dimension", "minecraft:overworld").trim()));
        final String[] size = props.getProperty("size", "1280x720").trim().split("x");
        width = Integer.parseInt(size[0].trim());
        height = Integer.parseInt(size[1].trim());
        settle = Integer.parseInt(props.getProperty("settle", "60").trim());
        renderDistance = Integer.parseInt(props.getProperty("distance", String.valueOf(RENDER_DISTANCE)).trim());
        quit = Boolean.parseBoolean(props.getProperty("quit", "true").trim());

        posts.clear();
        for (final String spec : props.getProperty("posts", "").split(";"))
        {
            if (!spec.isBlank())
            {
                final String[] n = spec.trim().split(",");
                posts.add(new int[] {Integer.parseInt(n[0].trim()), Integer.parseInt(n[1].trim())});
            }
        }
        show = Boolean.parseBoolean(props.getProperty("show", "false").trim());
        gui = Boolean.parseBoolean(props.getProperty("gui", "false").trim());
        commands.clear();
        for (final String cmd : props.getProperty("commands", "").split(";"))
        {
            if (!cmd.isBlank())
            {
                commands.add(cmd.trim());
            }
        }
        clicks.clear();
        clickIndex = 0;
        clickTimer = 0;
        clickWait = Integer.parseInt(props.getProperty("clickwait", "300").trim());
        for (final String spec : props.getProperty("clicks", "").split(";"))
        {
            if (!spec.isBlank())
            {
                final String[] n = spec.trim().split(",");
                clicks.add(new int[] {Integer.parseInt(n[0].trim()), Integer.parseInt(n[1].trim()), n.length > 2 && Boolean.parseBoolean(n[2].trim()) ? 1 : 0});
            }
        }
        home = null;
        if (!props.getProperty("home", "").isBlank())
        {
            final String[] n = props.getProperty("home").trim().split(",");
            home = new double[5];
            for (int i = 0; i < 5; i++)
            {
                home[i] = Double.parseDouble(n[i].trim());
            }
        }
        for (final String spec : props.getProperty("routes", "").split(";"))
        {
            if (spec.isBlank())
            {
                continue;
            }
            final String[] n = spec.trim().split(",");
            if (n.length < 6 || n.length > 8)
            {
                report.add("ERROR route ignored, expected ax,ay,az,bx,by,bz[,level][,war]: " + spec.trim());
                continue;
            }
            routeLevels.add(n.length > 6 ? Integer.parseInt(n[6].trim()) : 1);
            routeWar.add(n.length > 7 && (n[7].trim().equals("war") || n[7].trim().equals("peace")));
            routePeace.add(n.length > 7 && n[7].trim().equals("peace"));
            routes.add(new BlockPos[] {
              new BlockPos(Integer.parseInt(n[0].trim()), Integer.parseInt(n[1].trim()), Integer.parseInt(n[2].trim())),
              new BlockPos(Integer.parseInt(n[3].trim()), Integer.parseInt(n[4].trim()), Integer.parseInt(n[5].trim()))});
        }

        Files.deleteIfExists(dir().resolve(RouteDev.AUTO_SHOTS));
        final Path shots = mc.gameDirectory.toPath().resolve(props.getProperty("shots", "routeshot/shots.txt").trim());
        if (Files.exists(shots))
        {
            readPoses(shots);
        }
        else if (routes.isEmpty())
        {
            report.add("ERROR no pose file " + shots);
        }
        InterregneMod.LOGGER.info("RouteShot: {} routes, {} poses, world '{}'", routes.size(), poses.size(), world);
        // The tutorial's HUD card and 3D arrow would end up in the pictures (the test worlds' player has visits left)
        savedTutorial = ClientTutorial.suspended();
        ClientTutorial.setSuspended(true);
        ticks = 0;
        phase = Phase.LOADING;
    }

    private static void load(final Minecraft mc)
    {
        if (ticks > LOAD_TIMEOUT_TICKS)
        {
            report.add("ERROR timed out opening the world, screen: " + (mc.screen == null ? "none" : mc.screen.getClass().getName()));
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
        if (server == null)
        {
            report.add("ERROR not a singleplayer world");
            phase = Phase.DONE;
            return;
        }
        if (server.getPlayerList().getPlayer(mc.player.getUUID()) == null)
        {
            return;
        }

        final Window window = mc.getWindow();
        savedWidth = window.getWidth();
        savedHeight = window.getHeight();
        savedHideGui = mc.options.hideGui;
        savedPause = mc.options.pauseOnLostFocus;
        savedClouds = mc.options.cloudStatus().get();
        savedDistance = mc.options.renderDistance().get();
        optionsSaved = true;
        resize(mc);
        mc.options.hideGui = !gui;
        // A window in the background would pause the game, and the integrated server with it
        mc.options.pauseOnLostFocus = false;
        mc.options.cloudStatus().set(CloudStatus.OFF);
        mc.options.renderDistance().set(renderDistance);

        final UUID id = mc.player.getUUID();
        pending = server.submit(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.setGameMode(GameType.SPECTATOR);
            }
            server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            server.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            server.overworld().setDayTime(6000);
            server.overworld().setWeatherParameters(1_000_000, 0, false, false);
            for (final int[] post : posts)
            {
                report.add("post " + RouteDev.post(server.overworld(), post[0], post[1]).toShortString());
            }
            for (final String cmd : commands)
            {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4), cmd);
                report.add("command " + cmd);
            }
        });
        ticks = 0;
        phase = Phase.SETUP;
    }

    private static void resize(final Minecraft mc)
    {
        final Window window = mc.getWindow();
        if (window.getWidth() != width || window.getHeight() != height)
        {
            final long handle = window.getWindow();
            final int[] w = new int[1];
            final int[] h = new int[1];
            ArrierePlan.redimensionner(handle, width, height);
            GLFW.glfwGetWindowSize(handle, w, h);
            if (w[0] != width || h[0] != height)
            {
                window.setWindowed(width, height);
                GLFW.glfwGetWindowSize(handle, w, h);
            }
            mc.resizeDisplay();
            InterregneMod.LOGGER.info("RouteShot: window asked {}x{}, now {}x{} (framebuffer {}x{})", width, height, w[0], h[0], window.getWidth(),
              window.getHeight());
        }
    }

    private static void setup(final Minecraft mc)
    {
        // The window may not take its size on the first try (still settling after the world opened)
        resize(mc);
        if (!pending.isDone())
        {
            return;
        }
        pending.join();
        pending = null;
        index = 0;
        phase = Phase.ROUTES;
    }

    private static void readPoses(final Path file) throws IOException
    {
        for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8))
        {
            final String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#"))
            {
                continue;
            }
            final String[] p = trimmed.split("\\s+");
            if (p[0].equals("find"))
            {
                readFind(p, trimmed);
                continue;
            }
            if (p[0].equals("cmd") && p.length > 1)
            {
                poses.add(new Pose("cmd", 0, 0, 0, 0, 0, -1L, trimmed.substring(3).trim()));
                continue;
            }
            if (p.length != 6 && p.length != 7)
            {
                report.add("ERROR pose ignored, expected name x y z yaw pitch [time]: " + trimmed);
                continue;
            }
            poses.add(new Pose(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
              Float.parseFloat(p[4]), Float.parseFloat(p[5]), p.length == 7 ? Long.parseLong(p[6]) : -1L));
        }
    }

    private static void readFind(final String[] p, final String line)
    {
        if (p.length != 8 && p.length != 9)
        {
            report.add("ERROR find ignored, expected find name block[prop=value,...] x z radius count distance [time]: " + line);
            return;
        }
        String block = p[2];
        final Map<String, String> props = new LinkedHashMap<>();
        final int open = block.indexOf('[');
        if (open >= 0 && block.endsWith("]"))
        {
            for (final String kv : block.substring(open + 1, block.length() - 1).split(","))
            {
                final String[] pair = kv.split("=");
                if (pair.length == 2)
                {
                    props.put(pair[0].trim(), pair[1].trim());
                }
            }
            block = block.substring(0, open);
        }
        finds.add(new Find(p[1], block, props, Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5]), Integer.parseInt(p[6]),
          Double.parseDouble(p[7]), p.length == 9 ? Long.parseLong(p[8]) : -1L, poses.size()));
    }

    /** Server thread: the poses of each find, in the order of {@link #finds}. */
    private static List<List<Pose>> resolveFinds(final ServerLevel level)
    {
        final List<List<Pose>> all = new ArrayList<>();
        for (final Find f : finds)
        {
            final List<Pose> found = new ArrayList<>();
            all.add(found);
            final ResourceLocation key = ResourceLocation.tryParse(f.block());
            if (key == null || !BuiltInRegistries.BLOCK.containsKey(key))
            {
                report.add("ERROR find " + f.name() + ": unknown block " + f.block());
                continue;
            }
            final Block block = BuiltInRegistries.BLOCK.get(key);
            final Predicate<BlockState> match = s -> s.is(block) && hasProps(s, f.props());
            final List<BlockPos> hits = new ArrayList<>();
            for (int cx = (f.x() - f.radius()) >> 4; cx <= (f.x() + f.radius()) >> 4; cx++)
            {
                for (int cz = (f.z() - f.radius()) >> 4; cz <= (f.z() + f.radius()) >> 4; cz++)
                {
                    final LevelChunk chunk = level.getChunk(cx, cz);
                    final LevelChunkSection[] sections = chunk.getSections();
                    for (int i = 0; i < sections.length; i++)
                    {
                        if (sections[i].hasOnlyAir() || !sections[i].maybeHas(match))
                        {
                            continue;
                        }
                        final int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                        for (int ly = 0; ly < 16; ly++)
                        {
                            for (int lz = 0; lz < 16; lz++)
                            {
                                for (int lx = 0; lx < 16; lx++)
                                {
                                    final int x = (cx << 4) + lx;
                                    final int z = (cz << 4) + lz;
                                    final double dx = x - f.x();
                                    final double dz = z - f.z();
                                    if (dx * dx + dz * dz <= (double) f.radius() * f.radius() && match.test(sections[i].getBlockState(lx, ly, lz)))
                                    {
                                        hits.add(new BlockPos(x, y0 + ly, z));
                                    }
                                }
                            }
                        }
                    }
                }
            }
            hits.sort(Comparator.comparingDouble(b -> (b.getX() - f.x()) * (double) (b.getX() - f.x()) + (b.getZ() - f.z()) * (double) (b.getZ() - f.z())));
            final List<BlockPos> chosen = new ArrayList<>();
            int blind = 0;
            for (final BlockPos hit : hits)
            {
                if (found.size() >= f.count())
                {
                    break;
                }
                if (chosen.stream().anyMatch(b -> b.distSqr(hit) < 36))
                {
                    continue;
                }
                final Pose pose = frame(level, hit, f, found.size() + 1);
                if (pose == null)
                {
                    blind++;
                    continue;
                }
                chosen.add(hit);
                found.add(pose);
                report.add("find " + f.name() + ": " + hit.toShortString() + " " + level.getBlockState(hit) + " -> " + pose);
            }
            report.add("find " + f.name() + ": " + hits.size() + " matching block(s) within " + f.radius() + " of " + f.x() + ", " + f.z() + ", "
                         + found.size() + " framed" + (blind > 0 ? ", " + blind + " without a clear view" : "")
                         + (found.isEmpty() ? "  ERROR nothing to capture" : ""));
        }
        return all;
    }

    private static boolean hasProps(final BlockState state, final Map<String, String> props)
    {
        for (final Map.Entry<String, String> e : props.entrySet())
        {
            final Property<?> property = state.getBlock().getStateDefinition().getProperty(e.getKey());
            if (property == null || !e.getValue().equals(valueName(state, property)))
            {
                return false;
            }
        }
        return true;
    }

    private static <T extends Comparable<T>> String valueName(final BlockState state, final Property<T> property)
    {
        return property.getName(state.getValue(property));
    }

    /** A camera in front of {@code hit}, as far as {@code f.distance()} allows, or null when no side gives a clear view. */
    private static Pose frame(final ServerLevel level, final BlockPos hit, final Find f, final int n)
    {
        final BlockState state = level.getBlockState(hit);
        final List<Direction> sides = new ArrayList<>();
        final Property<?> facing = state.getBlock().getStateDefinition().getProperty("facing");
        if (facing != null && state.getValue(facing) instanceof final Direction d && d.getAxis().isHorizontal())
        {
            sides.add(d);
        }
        else
        {
            sides.addAll(Direction.Plane.HORIZONTAL.stream().toList());
        }
        for (final Direction side : sides)
        {
            final Vec3 target = new Vec3(hit.getX() + 0.5 + side.getStepX() * 0.3, hit.getY() - 1.0, hit.getZ() + 0.5 + side.getStepZ() * 0.3);
            for (double d = f.distance(); d >= 2; d -= 1)
            {
                final Vec3 eye = target.add(side.getStepX() * d, 0.5 + d * 0.15, side.getStepZ() * d);
                if (!open(level, BlockPos.containing(eye)) || !clear(level, eye, target, hit))
                {
                    continue;
                }
                final double dx = target.x - eye.x;
                final double dy = target.y - eye.y;
                final double dz = target.z - eye.z;
                final float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                final float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                return new Pose(f.name() + "_" + n, eye.x, eye.y, eye.z, yaw, pitch, f.time());
            }
        }
        return null;
    }

    /** A cell a camera can stand in without the picture going black or under water. */
    private static boolean open(final ServerLevel level, final BlockPos pos)
    {
        final BlockState s = level.getBlockState(pos);
        return s.getCollisionShape(level, pos).isEmpty() && s.getFluidState().isEmpty() && !s.canOcclude();
    }

    private static boolean clear(final ServerLevel level, final Vec3 from, final Vec3 to, final BlockPos hit)
    {
        final double length = from.distanceTo(to);
        for (double t = 0; t < length - 0.8; t += 0.2)
        {
            final BlockPos pos = BlockPos.containing(from.lerp(to, t / length));
            if (!pos.equals(hit) && !open(level, pos))
            {
                return false;
            }
        }
        return true;
    }

    private static void routes(final Minecraft mc) throws IOException
    {
        final IntegratedServer server = mc.getSingleplayerServer();
        if (pending != null)
        {
            if (!pending.isDone())
            {
                return;
            }
            report.add(String.valueOf(pending.join()));
            pending = null;
            index++;
        }
        if (index >= routes.size() && clickIndex < clicks.size())
        {
            if (clickTimer > 0)
            {
                clickTimer--;
                return;
            }
            final int[] click = clicks.get(clickIndex++);
            final UUID id = mc.player.getUUID();
            report.add("click " + click[0] + ", " + click[1] + (click[2] != 0 ? " sneaking: " : ": ")
                         + server.submit(() -> RouteDev.click(server.overworld(), server.getPlayerList().getPlayer(id), click[0], click[1], click[2] != 0)).join());
            clickTimer = clickWait;
            return;
        }
        if (index >= routes.size() && clickTimer > 0)
        {
            clickTimer--;
            return;
        }
        if (index >= routes.size())
        {
            // The poses each route proposed for itself (its bridges, its tunnels, a few views along it)
            if (!finds.isEmpty())
            {
                if (findPending == null)
                {
                    findPending = server.submit(() -> resolveFinds(server.overworld()));
                    return;
                }
                if (!findPending.isDone())
                {
                    return;
                }
                final List<List<Pose>> found = findPending.join();
                // From the last, so the places the earlier ones go to stay where they were
                for (int i = finds.size() - 1; i >= 0; i--)
                {
                    poses.addAll(Math.min(finds.get(i).at(), poses.size()), found.get(i));
                }
                finds.clear();
                findPending = null;
            }
            final Path auto = dir().resolve(RouteDev.AUTO_SHOTS);
            if (Files.exists(auto))
            {
                readPoses(auto);
            }
            index = 0;
            ticks = 0;
            phase = Phase.MOVE;
            return;
        }
        final BlockPos[] ends = routes.get(index);
        final int roadLevel = routeLevels.get(index);
        final boolean war = routeWar.get(index);
        final boolean peace = routePeace.get(index);
        pending = server.submit(() -> RouteDev.build(server.overworld(), ends[0], ends[1], show, roadLevel, war, peace)).thenCompose(future -> future)
          .exceptionally(e -> {
              InterregneMod.LOGGER.error("RouteShot: route failed", e);
              return "ERROR route " + ends[0].toShortString() + " -> " + ends[1].toShortString() + ": " + e;
          });
    }

    private static void move(final Minecraft mc)
    {
        if (index >= poses.size())
        {
            phase = Phase.DONE;
            return;
        }
        final IntegratedServer server = mc.getSingleplayerServer();
        final Pose pose = poses.get(index);
        if (pose.command() != null)
        {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4).withSuppressedOutput(),
              pose.command()));
            report.add("cmd " + pose.command());
            index++;
            return;
        }
        final UUID id = mc.player.getUUID();
        server.execute(() -> {
            if (pose.time() >= 0)
            {
                server.overworld().setDayTime(pose.time());
            }
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                // The pose is where the camera is: the player's feet go one eye height lower
                final ServerLevel level = server.getLevel(dimension);
                player.teleportTo(level == null ? server.overworld() : level, pose.x(), pose.y() - player.getEyeHeight(), pose.z(), offAxis(pose.yaw()), pose.pitch());
            }
        });
        ticks = 0;
        stable = 0;
        lastSections = -1;
        stableBase = -1;
        lastChunks = -1;
        phase = Phase.WAIT;
    }

    /**
     * The sky is a fan of eight triangles: looking exactly along one of its seams (a multiple of 45 degrees) draws a
     * one-pixel line of horizon colour up the middle of the picture. A quarter of a degree aside, it is gone.
     */
    private static float offAxis(final float yaw)
    {
        final float off = Math.abs(yaw % 45.0F);
        return off < 0.25F || off > 44.75F ? yaw + 0.25F : yaw;
    }

    private static void capture(final Minecraft mc) throws IOException
    {
        if (ticks == 2)
        {
            resize(mc);
        }
        if (mc.screen != null)
        {
            mc.setScreen(null);
        }
        final int sections = mc.levelRenderer.countRenderedSections();
        final int chunks = mc.level.getChunkSource().getLoadedChunksCount();
        // Chunks of the view still missing on the client: the loaded count alone can hold still for a moment while a whole side of
        // the view has not arrived yet, which is how a half-empty sky view got photographed as "stable". The server sends a disc, not
        // a square (ChunkTrackingView): counting the square's corners made every pose wait for chunks that never come, then time out
        final int viewDistance = mc.options.getEffectiveRenderDistance();
        final int cx = mc.player.chunkPosition().x;
        final int cz = mc.player.chunkPosition().z;
        // The server sends a rounded view, not a square: the corners of the square ring never arrive, and counting them made every
        // pose wait out its whole timeout (60 chunks "missing" at distance 16), so a complete view could not be told from a broken one
        final int serverDistance = mc.getSingleplayerServer().getPlayerList().getViewDistance();
        int missing = 0;
        for (int dx = -viewDistance; dx <= viewDistance; dx++)
        {
            for (int dz = -viewDistance; dz <= viewDistance; dz++)
            {
                // Inside the client's view and the server's rounded one: a chunk outside either never comes
                if (ChunkTrackingView.isInViewDistance(cx, cz, viewDistance, cx + dx, cz + dz)
                    && ChunkTrackingView.isWithinDistance(cx, cz, serverDistance, cx + dx, cz + dz, true)
                    && mc.level.getChunkSource().getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null)
                {
                    missing++;
                }
            }
        }
        // A busy city never reports "all sections rendered" (animals, particles, lanterns keep recompiling a few): the counts holding
        // still is what matters, with a tolerance that follows the size of the view, and hasRenderedAllSections only decides when
        // the pose has waited long enough for that to be unreliable
        final int tolerance = Math.max(2, sections / 300);
        // The drift is measured from the first still tick, not from the previous one: a tick-to-tick tolerance accepts a renderer
        // that is still compiling a dozen sections every tick, which is how pictures with light-blue holes got photographed as "stable"
        final boolean calm = missing == 0 && chunks == lastChunks && sections > 0 && Math.abs(sections - lastSections) <= tolerance;
        if (calm && stable > 0 && Math.abs(sections - stableBase) > tolerance)
        {
            stable = 0;
        }
        if (calm && (mc.levelRenderer.hasRenderedAllSections() || ticks >= settle + 100))
        {
            if (stable == 0)
            {
                stableBase = sections;
                // sections the visibility graph left behind get a fresh traversal
                mc.levelRenderer.needsUpdate();
            }
            stable++;
        }
        else
        {
            stable = 0;
        }
        lastSections = sections;
        lastChunks = chunks;
        final boolean timedOut = ticks >= SHOT_TIMEOUT_TICKS;
        if (!timedOut && (ticks < settle || stable < STABLE_TICKS))
        {
            return;
        }
        final Pose pose = poses.get(index);
        final String name = pose.name() + ".png";
        mc.getToasts().clear();
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
        {
            image.writeToFile(dir().resolve("out").resolve(name));
        }
        report.add(name + "  " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ", " + ticks + " ticks, " + sections + " sections"
                     + (timedOut ? (missing > 0 ? "  ERROR (TIMEOUT: " + missing + " chunks missing on the client)" : "  ERROR (TIMEOUT: all chunks loaded, the renderer was still compiling sections)") : ""));
        index++;
        phase = Phase.MOVE;
    }

    private static void finish(final Minecraft mc)
    {
        if (optionsSaved)
        {
            mc.options.hideGui = savedHideGui;
            mc.options.pauseOnLostFocus = savedPause;
            mc.options.cloudStatus().set(savedClouds);
            mc.options.renderDistance().set(savedDistance);
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), savedWidth, savedHeight);
            mc.resizeDisplay();
            optionsSaved = false;
        }
        final IntegratedServer server = mc.getSingleplayerServer();
        if (home != null && server != null && mc.player != null)
        {
            final UUID id = mc.player.getUUID();
            final double[] at = home;
            server.submit(() -> {
                final ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null)
                {
                    player.setGameMode(GameType.CREATIVE);
                    player.teleportTo(server.overworld(), at[0], at[1], at[2], (float) at[3], (float) at[4]);
                }
            }).join();
        }
        final long timeouts = report.stream().filter(l -> l.contains("TIMEOUT")).count();
        report.add(timeouts == 0 ? "RESULT: every pose waited for its chunks" : "RESULT: ERROR " + timeouts + " pose(s) TIMED OUT, their pictures may show unloaded chunks");
        report.add("ran in " + (System.currentTimeMillis() - started) / 1000 + " s");
        try
        {
            Files.createDirectories(dir());
            Files.write(dir().resolve("done.txt"), report, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("RouteShot could not write its report", e);
        }
        InterregneMod.LOGGER.info("RouteShot done: {} lines", report.size());
        ClientTutorial.setSuspended(savedTutorial);
        pending = null;
        phase = Phase.IDLE;
        if (quit)
        {
            mc.stop();
        }
    }
}
