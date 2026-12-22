package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.tutorial.Anchors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * UiShot {@code chemin} targets: the path traced two clicks per run (Duncan, 2026-12-22), every click made on the build mode's
 * screen as the mouse makes it ({@link SimulatedMouse}), on a free spot of the town near its hall. In survival with a rich
 * treasury, so the price shows (but the order of {@code chemin-5-valide} goes in creative, free: the server does not see the
 * client's made-up treasury). {@code chemin-5-valide} really sends the order: run it on a copy of the world.
 * <ul>
 * <li>{@code chemin-1-premier-clic}: one click, the mouse further on: the line follows it;</li>
 * <li>{@code chemin-2-segment-pose}: the second click, the mouse gone elsewhere: nothing follows it any more;</li>
 * <li>{@code chemin-3-virage}: one more click, the mouse elsewhere: the next run follows it from the end of the first;</li>
 * <li>{@code chemin-4-deux-segments}: its end clicked, the mouse on « Valider le chemin »;</li>
 * <li>{@code chemin-5-valide}: « Valider le chemin » clicked.</li>
 * </ul>
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class CheminShots
{
    private static final int OUVRIR = 15;
    private static final int PREMIER_CLIC = 35;
    private static final int PAS = 6;

    private record Etape(int tick, Runnable action)
    {
    }

    private static final List<Etape> ETAPES = new ArrayList<>();
    private static int ticks;
    @Nullable
    private static BlockPos centre;

    private CheminShots()
    {
    }

    public static void add(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        if (colony == null || colony.getTownHall() == null)
        {
            throw new IllegalStateException("chemin : il faut une ville avec son hôtel de ville près du joueur (SandboxV2)");
        }
        centre = choisir(colony);
        InterregneMod.LOGGER.info("[CheminShots] centre {}", centre);
        final Predicate<Screen> ecran = s -> s instanceof BuildModeScreen;
        targets.add(new UiScenarios.Target("chemin-1-premier-clic", 70, () -> scene(1), ecran));
        targets.add(new UiScenarios.Target("chemin-2-segment-pose", 70, () -> scene(2), ecran));
        targets.add(new UiScenarios.Target("chemin-3-virage", 70, () -> scene(3), ecran));
        targets.add(new UiScenarios.Target("chemin-4-deux-segments", 80, () -> scene(4), ecran));
        targets.add(new UiScenarios.Target("chemin-5-valide", 110, () -> scene(5), ecran));
    }

    /** Nearest the town hall, a spot 30 blocks across in the town and away from every building. */
    private static BlockPos choisir(final IColonyView colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        final BlockPos hall = colony.getTownHall().getPosition();
        final List<BlockPos> batiments = colony.getBuildings().stream().map(IBuildingView::getPosition).toList();
        for (int r = 16; r <= 80; r += 4)
        {
            for (int dx = -r; dx <= r; dx += 4)
            {
                for (int dz = -r; dz <= r; dz += 4)
                {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r)
                    {
                        continue;
                    }
                    final int cx = hall.getX() + dx;
                    final int cz = hall.getZ() + dz;
                    if (batiments.stream().anyMatch(b -> Math.abs(b.getX() - cx) < 26 && Math.abs(b.getZ() - cz) < 26))
                    {
                        continue;
                    }
                    boolean dedans = true;
                    for (final int[] c : new int[][] {{-15, -15}, {15, -15}, {-15, 15}, {15, 15}})
                    {
                        dedans &= colony.isCoordInColony(mc.level, new BlockPos(cx + c[0], 64, cz + c[1]));
                    }
                    if (dedans)
                    {
                        return new BlockPos(cx, 0, cz);
                    }
                }
            }
        }
        throw new IllegalStateException("chemin : pas de place libre de 30 blocs dans la ville");
    }

    private static BlockPos sol(final int dx, final int dz)
    {
        final Minecraft mc = Minecraft.getInstance();
        final int x = centre.getX() + dx;
        final int z = centre.getZ() + dz;
        return new BlockPos(x, mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
    }

    /** GUI pixels of this ground block's top, or null when it is not in view. */
    @Nullable
    private static double[] pixel(final BlockPos sol)
    {
        final Minecraft mc = Minecraft.getInstance();
        final double[] f = AerialCamera.ecran(Vec3.atCenterOf(sol).add(0, 0.5, 0));
        return f == null ? null : new double[] {f[0] * mc.getWindow().getGuiScaledWidth(), f[1] * mc.getWindow().getGuiScaledHeight()};
    }

    private static void survoler(final BlockPos sol)
    {
        final double[] p = pixel(sol);
        DevOverrides.hover = p == null ? new int[] {-1000, -1000} : new int[] {(int) p[0], (int) p[1]};
    }

    private static void cliquer(final BlockPos sol)
    {
        final Minecraft mc = Minecraft.getInstance();
        final double[] p = pixel(sol);
        if (p == null || mc.screen == null)
        {
            InterregneMod.LOGGER.error("[CheminShots] {} hors de l'écran", sol);
            return;
        }
        DevOverrides.hover = new int[] {(int) p[0], (int) p[1]};
        SimulatedMouse.click(mc.screen, p[0], p[1]);
    }

    private static void surValider(final boolean clic)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Anchors.Rect r = Anchors.get(Anchors.BUILD_PATH_CONFIRM);
        if (r == null || mc.screen == null)
        {
            InterregneMod.LOGGER.error("[CheminShots] bouton Valider absent");
            return;
        }
        final int x = r.x() + r.width() / 2;
        final int y = r.y() + r.height() / 2;
        DevOverrides.hover = new int[] {x, y};
        if (clic)
        {
            SimulatedMouse.click(mc.screen, x, y);
        }
    }

    /**
     * The path traced up to this moment (1 to 5), every click a few ticks after the last so that the screen has drawn between
     * them, as it does under a real mouse.
     */
    private static void scene(final int moment)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (moment < 5)
        {
            // The treasury above is the client's only: the order itself is sent as the world's own creative player, for free
            UiScenarios.survival(mc);
        }
        else if (mc.getSingleplayerServer() != null && mc.player != null)
        {
            final var server = mc.getSingleplayerServer();
            final java.util.UUID id = mc.player.getUUID();
            server.execute(() -> {
                final net.minecraft.server.level.ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null)
                {
                    UiScenarios.remember(player);
                    player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    player.getAbilities().invulnerable = true;
                    player.onUpdateAbilities();
                }
            });
            mc.gameMode.setLocalMode(net.minecraft.world.level.GameType.CREATIVE);
        }
        DevOverrides.treasury = 1_000_000L;
        DevOverrides.hover = new int[] {-1000, -1000};
        final BlockPos a = sol(-12, -6);
        final BlockPos b = sol(6, -6);
        final BlockPos ailleurs = sol(-6, 10);
        final BlockPos c = sol(6, 10);
        final List<Etape> etapes = new ArrayList<>();
        etapes.add(new Etape(OUVRIR, () -> {
            DevOverrides.treasury = 1_000_000L;
            BuildMode.openPath();
            AerialCamera.start(sol(0, 2), 180, 200);
            AerialCamera.zoom(38 / AerialCamera.distance());
            AerialCamera.rotate(0, 52 - AerialCamera.pitch());
        }));
        int t = PREMIER_CLIC;
        etapes.add(new Etape(t, () -> cliquer(a)));
        if (moment == 1)
        {
            etapes.add(new Etape(t + PAS, () -> survoler(b)));
        }
        else
        {
            t += PAS;
            etapes.add(new Etape(t, () -> cliquer(b)));
        }
        if (moment == 2)
        {
            etapes.add(new Etape(t + PAS, () -> survoler(c)));
        }
        if (moment >= 3)
        {
            t += PAS;
            // The first click of the bend lands anywhere: the run starts from the end of the first
            etapes.add(new Etape(t, () -> cliquer(ailleurs)));
        }
        if (moment == 3)
        {
            etapes.add(new Etape(t + PAS, () -> survoler(c)));
        }
        if (moment >= 4)
        {
            t += PAS;
            etapes.add(new Etape(t, () -> cliquer(c)));
            etapes.add(new Etape(t + PAS, () -> surValider(false)));
        }
        if (moment == 5)
        {
            etapes.add(new Etape(t + 2 * PAS, () -> surValider(true)));
            etapes.add(new Etape(t + 3 * PAS, () -> DevOverrides.hover = new int[] {-1000, -1000}));
        }
        programmer(etapes);
    }

    private static void programmer(final List<Etape> etapes)
    {
        ETAPES.clear();
        ETAPES.addAll(etapes);
        ticks = 0;
        UiScenarios.apresCapture(() -> {
            ETAPES.clear();
            ticks = 0;
        });
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (ETAPES.isEmpty())
        {
            return;
        }
        ticks++;
        for (final Etape etape : List.copyOf(ETAPES))
        {
            if (etape.tick() == ticks)
            {
                try
                {
                    etape.action().run();
                }
                catch (final Exception e)
                {
                    InterregneMod.LOGGER.error("[CheminShots] étape {} : {}", ticks, e.toString(), e);
                }
            }
        }
    }
}
