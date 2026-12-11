package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.opengl.GL11C;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Dev-only measure of what the arena's smoke bomb costs to draw (retours 2, conception 2.4), the same pose before and
 * after the smoke is redone.
 * <p>
 * Started by a RouteShot pass whose poses are named {@code fumigene-mesure*}, all at one camera position
 * ({@code mod/tools/captures-arenes/piege-objets.txt}): once RouteShot has brought the camera there and the view has
 * settled, three cases of {@link #MEASURE_TICKS} each, the camera never moving:
 * <ul>
 * <li>{@code sans-nuage}: nothing thrown;</li>
 * <li>{@code 3-nuages-dehors}: three overlapping clouds where the camera looks, {@link #MIN_OUTSIDE} blocks away at least,
 * measured {@link #GROW_TICKS} after they land;</li>
 * <li>{@code camera-dans-nuage}: one cloud landed at the camera's feet;</li>
 * <li>{@code sans-nuage-fin}: nothing again, to see the drift of the timings over the run.</li>
 * </ul>
 * The clouds land through {@code /arene dev objet fumigene}, the way a thrown one does. Each frame's time is taken from
 * {@link RenderFrameEvent.Pre} to {@link RenderFrameEvent.Post}, with a {@code glFinish} at Post so that the GPU work of
 * the frame (the fill of large translucent quads) is in it: the hidden test client is capped at 30 frames a second, so a
 * frame rate would measure nothing. The live particles are counted each tick. Results are appended, case by case, to
 * {@code routeshot/mesures.txt} in the game directory; RouteShot's own captures go on meanwhile (the poses do not move).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class SmokeBench
{
    public static final String POSE_PREFIX = "fumigene-mesure";
    private static final int SETTLE_TICKS = 200;
    private static final int MEASURE_TICKS = 60;
    private static final int GROW_TICKS = 80;
    private static final int CLEAR_TICKS = 20;
    private static final double MIN_OUTSIDE = 10;
    private static final double REACH = 48;
    /** The three outside clouds, side by side across the view, overlapping. */
    private static final double SPREAD = 2.5;

    private enum Phase
    {
        IDLE, SETTLE, MEASURE, GROW, CLEAR, DONE
    }

    /** The empty sky is measured again last: how far the timings drift on their own over the run. */
    private static final String[] CASES = {"sans-nuage", "3-nuages-dehors", "camera-dans-nuage", "sans-nuage-fin"};

    private static Phase phase = Phase.IDLE;
    private static int ticks;
    private static int caseIndex;
    private static long shotsStamp = -1;
    private static Vec3 anchor;
    private static String poseLine = "";
    private static String note = "";

    private static boolean measuring;
    private static long frameStart;
    private static final List<Double> frameMs = new ArrayList<>();
    private static final List<Integer> particleCounts = new ArrayList<>();

    private SmokeBench()
    {
    }

    private static Path dir()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("routeshot");
    }

    @SubscribeEvent
    public static void onFrameStart(final RenderFrameEvent.Pre event)
    {
        if (measuring)
        {
            frameStart = System.nanoTime();
        }
    }

    @SubscribeEvent
    public static void onFrameEnd(final RenderFrameEvent.Post event)
    {
        if (measuring && frameStart != 0)
        {
            GL11C.glFinish();
            frameMs.add((System.nanoTime() - frameStart) / 1_000_000.0);
            frameStart = 0;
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
                case IDLE -> watch(mc);
                case SETTLE ->
                {
                    if (ticks >= SETTLE_TICKS)
                    {
                        caseIndex = 0;
                        begin(mc);
                    }
                }
                case GROW ->
                {
                    if (ticks >= GROW_TICKS)
                    {
                        startMeasure();
                    }
                }
                case MEASURE -> measure(mc);
                case CLEAR ->
                {
                    if (ticks >= CLEAR_TICKS)
                    {
                        begin(mc);
                    }
                }
                case DONE -> finish(mc);
            }
        }
        catch (final Exception e)
        {
            InterregneMod.LOGGER.error("SmokeBench failed", e);
            write("ERREUR en " + phase + " : " + e);
            measuring = false;
            phase = Phase.DONE;
        }
    }

    /** Waits for RouteShot to bring the camera onto a {@code fumigene-mesure} pose of its current pose file. */
    private static void watch(final Minecraft mc) throws IOException
    {
        if (ticks % 10 != 0 || mc.player == null || mc.level == null || mc.getSingleplayerServer() == null)
        {
            return;
        }
        final Path shots = dir().resolve("shots.txt");
        if (!Files.exists(shots))
        {
            return;
        }
        final long stamp = Files.getLastModifiedTime(shots).toMillis();
        if (stamp == shotsStamp)
        {
            return;
        }
        for (final String line : Files.readAllLines(shots, StandardCharsets.UTF_8))
        {
            final String[] p = line.trim().split("\\s+");
            if (p.length < 6 || !p[0].startsWith(POSE_PREFIX))
            {
                continue;
            }
            final Vec3 pose = new Vec3(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
            if (mc.player.getEyePosition().distanceTo(pose) < 0.5)
            {
                // One run per pose file: a new RouteShot run writes a new one
                shotsStamp = stamp;
                anchor = pose;
                poseLine = line.trim();
                note = "";
                Files.createDirectories(dir());
                Files.write(dir().resolve("mesures.txt"), List.of(
                  "# SmokeBench " + Instant.now() + ", pose " + poseLine + ", dimension " + mc.level.dimension().location(),
                  "# fenetre " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ", distance de rendu "
                    + mc.options.getEffectiveRenderDistance() + ", particules " + mc.options.particles().get(),
                  "# temps d'image = RenderFrameEvent.Pre -> Post, glFinish compris (travail GPU de l'image) ; "
                    + MEASURE_TICKS / 20 + " s par cas",
                  "cas | images | moyenne ms | p95 ms | max ms | particules moy | particules max | note"), StandardCharsets.UTF_8);
                InterregneMod.LOGGER.info("SmokeBench: pose {}, mesure dans {} ticks", poseLine, SETTLE_TICKS);
                ticks = 0;
                phase = Phase.SETTLE;
                return;
            }
        }
    }

    /** Lands the clouds of the current case (none for the first), then lets them grow. */
    private static void begin(final Minecraft mc)
    {
        if (caseIndex >= CASES.length)
        {
            phase = Phase.DONE;
            return;
        }
        if (!still(mc))
        {
            write("ERREUR la camera a quitte la pose avant le cas " + CASES[caseIndex] + " : il faut plus de poses " + POSE_PREFIX
                    + " dans la passe");
            phase = Phase.DONE;
            return;
        }
        note = "";
        switch (CASES[caseIndex])
        {
            case "3-nuages-dehors" ->
            {
                final Vec3 eye = mc.player.getEyePosition();
                final Vec3 look = mc.player.getViewVector(1);
                final var hit = mc.level.clip(new ClipContext(eye, eye.add(look.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                  mc.player));
                final Vec3 target = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(16)) : hit.getLocation();
                final double distance = target.distanceTo(eye);
                final Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(SPREAD);
                note = String.format(Locale.ROOT, "nuages a %.1f blocs de la camera (%.1f %.1f %.1f)%s", distance, target.x, target.y, target.z,
                  distance < MIN_OUTSIDE ? ", TROP PRES" : "");
                land(mc, target.subtract(side));
                land(mc, target);
                land(mc, target.add(side));
            }
            case "camera-dans-nuage" ->
            {
                final Vec3 feet = mc.player.position();
                note = String.format(Locale.ROOT, "nuage aux pieds de la camera (%.1f %.1f %.1f)", feet.x, feet.y, feet.z);
                land(mc, feet);
            }
            default ->
            {
            }
        }
        ticks = 0;
        if (CASES[caseIndex].startsWith("sans-nuage"))
        {
            startMeasure();
        }
        else
        {
            phase = Phase.GROW;
        }
    }

    private static void land(final Minecraft mc, final Vec3 at)
    {
        final IntegratedServer server = mc.getSingleplayerServer();
        final var dimension = mc.level.dimension();
        final String command = String.format(Locale.ROOT, "arene dev objet fumigene %.2f %.2f %.2f", at.x, at.y, at.z);
        server.execute(() -> {
            final ServerLevel level = server.getLevel(dimension);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level == null ? server.overworld() : level)
              .withPermission(4), command);
        });
    }

    private static void startMeasure()
    {
        frameMs.clear();
        particleCounts.clear();
        frameStart = 0;
        measuring = true;
        ticks = 0;
        phase = Phase.MEASURE;
    }

    private static void measure(final Minecraft mc)
    {
        particleCounts.add(Integer.parseInt(mc.particleEngine.countParticles()));
        if (ticks < MEASURE_TICKS)
        {
            return;
        }
        measuring = false;
        final double[] ms = frameMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        final String name = CASES[caseIndex];
        if (!still(mc))
        {
            note += (note.isEmpty() ? "" : ", ") + "CAMERA DEPLACEE pendant la mesure";
        }
        if (ms.length == 0)
        {
            write(name + " | 0 | - | - | - | - | - | ERREUR aucune image mesuree");
        }
        else
        {
            write(String.format(Locale.ROOT, "%s | %d | %.2f | %.2f | %.2f | %.0f | %d | %s", name, ms.length, Arrays.stream(ms).average().orElse(0),
              ms[Math.min(ms.length - 1, (int) Math.floor(ms.length * 0.95))], ms[ms.length - 1],
              particleCounts.stream().mapToInt(Integer::intValue).average().orElse(0), particleCounts.stream().mapToInt(Integer::intValue).max().orElse(0),
              note));
        }
        // Next case from a clean sky: the clouds and every particle gone
        final IntegratedServer server = mc.getSingleplayerServer();
        final var dimension = mc.level.dimension();
        server.execute(() -> {
            final ServerLevel level = server.getLevel(dimension);
            if (level != null)
            {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput(),
                  "kill @e[type=" + InterregneMod.MODID + ":arena_smoke_cloud]");
            }
        });
        mc.particleEngine.iterateParticles(particle -> particle.remove());
        caseIndex++;
        ticks = 0;
        phase = Phase.CLEAR;
    }

    private static boolean still(final Minecraft mc)
    {
        return mc.player != null && anchor != null && mc.player.getEyePosition().distanceTo(anchor) < 0.5;
    }

    private static void finish(final Minecraft mc)
    {
        measuring = false;
        write("# fini");
        InterregneMod.LOGGER.info("SmokeBench done: {}", dir().resolve("mesures.txt"));
        phase = Phase.IDLE;
    }

    private static void write(final String line)
    {
        try
        {
            Files.createDirectories(dir());
            Files.write(dir().resolve("mesures.txt"), List.of(line), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("SmokeBench could not write its results", e);
        }
        InterregneMod.LOGGER.info("SmokeBench: {}", line);
    }
}
