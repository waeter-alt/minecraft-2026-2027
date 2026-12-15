package fr.kodistan.interregne.client.dev.tuto;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.tutorial.ArrowAim;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * UiShot {@code tuto} targets of task E5 (chantier tutoriel-1b): world arrows and the HUD card. Only E5 writes here.
 * <ul>
 * <li>{@code tuto-fleche-dedans}: the player inside the town hall, a few blocks from its hut block, at the hub's step: the
 * small arrow just over the hut block, in view (Duncan's point 6). The player is put back where he stood once the target is
 * done;</li>
 * <li>{@code tuto-fleche-habitations}: the card of the habitations, « Habitations posées : n / 5 »;</li>
 * <li>{@code tuto-fleche-caduque}: the card of a visit whose building the colony does not have (demolished);</li>
 * <li>{@code tuto-fleche-fin}: the end, a bubble with « Suivant » on the hub.</li>
 * </ul>
 */
public final class FlecheShots
{
    /** How far from the hut block the player may stand, horizontally. */
    private static final int REACH = 6;
    /** Ticks after the last opening of the inside target before the player is put back anyway. */
    private static final int HOME_AFTER = 200;
    /** Ticks after the opening when the proof line is written in the log. */
    private static final int PROOF_AT = 30;

    /** Where the player stood before the inside target ({@code x, y, z, yaw, pitch}), or null. */
    @Nullable
    private static double[] home;
    @Nullable
    private static CameraType homeCamera;
    private static int sinceOpen;
    private static boolean listening;

    private FlecheShots()
    {
    }

    public static void add(final UiScenarios.TutoTargets targets)
    {
        final IColonyView colony = targets.colony();
        final Minecraft mc = Minecraft.getInstance();
        targets.add("fleche", "dedans", 40, () -> inside(colony),
          new UiScenarios.Tuto(UiScenarios.at(colony, Parcours.HUB, false), null, "flèche sur le bloc de hutte", List.of(), UiScenarios.Expect.ARROW_IN, null, false));
        targets.add("fleche", "habitations", 10, () -> {
            goHome();
            mc.setScreen(null);
        }, new UiScenarios.Tuto(UiScenarios.at(colony, Parcours.RESIDENCE, false), null, "carte des habitations", List.of(), UiScenarios.Expect.CARD, null, false));
        targets.add("fleche", "caduque", 10, () -> {
            goHome();
            mc.setScreen(null);
        }, new UiScenarios.Tuto(() -> UiScenarios.at(colony, waivedStep(colony), true).get(), null, "carte d'une visite caduque", List.of(),
          UiScenarios.Expect.CARD, null, false));
        // The end: a bubble with « Suivant » on the hub the player opens (no bubble on the HUD any more, unlike tuto-fin-bulle)
        targets.add("fleche", "fin", 40, () -> {
            goHome();
            final IBuildingView townHall = colony.getTownHall();
            if (townHall != null)
            {
                ColonyHubScreen.openDev(townHall, "overview", 0);
            }
        }, new UiScenarios.Tuto(UiScenarios.at(colony, Parcours.FIN, false), s -> s.guideId().endsWith(":" + Parcours.FIN), "bulle de fin sur le hub", List.of(),
          UiScenarios.Expect.BUBBLE, null, false));
    }

    /**
     * The first step with a visit whose building the colony does not have: its objective held as reached, the visit is
     * waived. The Taverne when the colony has every building (the card then shows the visit, and the report says so).
     */
    private static String waivedStep(final IColonyView colony)
    {
        for (final Parcours.Etape etape : Parcours.steps(Parcours.Chapitre.COLONIE))
        {
            if (etape.kind() == Parcours.Kind.BUILDING && etape.visit() && etape.visitBuilding() != null && !has(colony, etape.visitBuilding()))
            {
                return etape.id();
            }
        }
        return Parcours.TAVERNE;
    }

    private static boolean has(final IColonyView colony, final String type)
    {
        for (final IBuildingView view : colony.getBuildings())
        {
            if (view.getBuildingType() != null && type.equals(view.getBuildingType().getRegistryName().getPath()))
            {
                return true;
            }
        }
        return false;
    }

    // --- Inside the town hall ---

    /**
     * Puts the player inside the town hall, 2 to 6 blocks from its hut block, on a floor, under its roof, with a clear view
     * of the hut block and of the arrow's tip, facing them, in first person.
     */
    private static void inside(final IColonyView colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        listen();
        sinceOpen = 0;
        final ClientLevel level = mc.level;
        final IBuildingView townHall = colony.getTownHall();
        if (level == null || mc.player == null || townHall == null)
        {
            InterregneMod.LOGGER.warn("UiShot fleche-dedans : pas d'hôtel de ville ou pas de joueur");
            return;
        }
        final BlockPos hut = townHall.getPosition();
        final BlockPos feet = spot(level, hut);
        if (feet == null)
        {
            InterregneMod.LOGGER.warn("UiShot fleche-dedans : aucune place libre à moins de {} blocs du bloc de hutte {}", REACH, hut.toShortString());
            return;
        }
        if (home == null)
        {
            home = new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot()};
            homeCamera = mc.options.getCameraType();
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        final Vec3 eye = new Vec3(feet.getX() + 0.5, feet.getY() + mc.player.getEyeHeight(), feet.getZ() + 0.5);
        // Aimed at the hut block's top face: the block below, the small arrow above
        final double dx = hut.getX() + 0.5 - eye.x;
        final double dy = hut.getY() + 1.0 - eye.y;
        final double dz = hut.getZ() + 0.5 - eye.z;
        final float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        final float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        teleport(mc, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, yaw, pitch);
    }

    /**
     * The best place to stand: a free floor 2 to 6 blocks from the hut block, under a roof, both the hut block and the
     * arrow's tip in plain sight; the nearest to 3.5 blocks first. Without a roof anywhere, the same in the open.
     */
    @Nullable
    private static BlockPos spot(final ClientLevel level, final BlockPos hut)
    {
        final List<BlockPos> roofed = new ArrayList<>();
        final List<BlockPos> open = new ArrayList<>();
        for (int dx = -REACH; dx <= REACH; dx++)
        {
            for (int dz = -REACH; dz <= REACH; dz++)
            {
                final double horizontal = Math.sqrt(dx * dx + dz * dz);
                if (horizontal < 2 || horizontal > REACH)
                {
                    continue;
                }
                for (int dy = -1; dy <= 1; dy++)
                {
                    final BlockPos feet = hut.offset(dx, dy, dz);
                    if (!free(level, feet) || !free(level, feet.above())
                          || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                          || !sees(level, feet, hut))
                    {
                        continue;
                    }
                    (level.canSeeSky(feet.above()) ? open : roofed).add(feet.immutable());
                }
            }
        }
        final Comparator<BlockPos> closeTo = Comparator.comparingDouble(p -> Math.abs(Math.sqrt(p.distSqr(hut)) - 3.5));
        roofed.sort(closeTo);
        open.sort(closeTo);
        return !roofed.isEmpty() ? roofed.get(0) : open.isEmpty() ? null : open.get(0);
    }

    private static boolean free(final ClientLevel level, final BlockPos pos)
    {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /**
     * From the eye standing on {@code feet}: nothing between it and the arrow's tip, and the first block toward the hut block
     * is the hut block.
     */
    private static boolean sees(final ClientLevel level, final BlockPos feet, final BlockPos hut)
    {
        final Vec3 eye = new Vec3(feet.getX() + 0.5, feet.getY() + 1.62, feet.getZ() + 0.5);
        final Vec3 tip = new Vec3(hut.getX() + 0.5, hut.getY() + ArrowAim.NEAR_TIP, hut.getZ() + 0.5);
        final Minecraft mc = Minecraft.getInstance();
        final BlockHitResult toTip = level.clip(new ClipContext(eye, tip, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (toTip.getType() != HitResult.Type.MISS)
        {
            return false;
        }
        final BlockHitResult toHut = level.clip(new ClipContext(eye, Vec3.atCenterOf(hut), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        return toHut.getType() == HitResult.Type.BLOCK && toHut.getBlockPos().equals(hut);
    }

    // --- Putting the player back ---

    private static void listen()
    {
        if (!listening)
        {
            listening = true;
            NeoForge.EVENT_BUS.addListener(FlecheShots::onTick);
        }
    }

    /**
     * Writes the proof line once the player stands inside, and puts him back once another target runs (another step forced,
     * a screen open, the tutorial suspended again at the end of UiShot), or after 10 s anyway.
     */
    private static void onTick(final ClientTickEvent.Pre event)
    {
        if (home == null)
        {
            return;
        }
        sinceOpen++;
        final Minecraft mc = Minecraft.getInstance();
        if (sinceOpen == PROOF_AT)
        {
            proof(mc);
        }
        final Parcours.Etape etape = ClientTutorial.current();
        if (mc.screen != null || ClientTutorial.suspended() || etape == null || !Parcours.HUB.equals(etape.id()) || sinceOpen > HOME_AFTER)
        {
            goHome();
        }
    }

    private static void proof(final Minecraft mc)
    {
        final BlockPos target = Guides.worldTarget();
        if (target == null || mc.player == null || mc.level == null)
        {
            InterregneMod.LOGGER.warn("UiShot fleche-dedans : pas de cible dans le monde");
            return;
        }
        final boolean near = WorldArrows.near(target);
        final Vec3 tip = WorldArrows.arrowPoint(target, near);
        final Vec3 eye = mc.player.getEyePosition();
        final double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, tip.subtract(eye).normalize().dot(mc.player.getLookAngle())))));
        // The arrow's top: its tip plus its height at the close scale (3 blocks at 1), bobbing included
        final double top = tip.y + 3 * (near ? ArrowAim.NEAR_SCALE : 1) + 0.25 * (near ? ArrowAim.NEAR_SCALE : 1) - (target.getY() + 1);
        InterregneMod.LOGGER.info("UiShot fleche-dedans : joueur en {}, sous un toit : {}, flèche {} ; pointe à {} bloc(s) au-dessus du bloc de hutte {}, "
            + "haut de la flèche à {} bloc(s) au-dessus de sa face, {}° de la visée ({})",
          mc.player.blockPosition().toShortString(), !mc.level.canSeeSky(BlockPos.containing(eye)), near ? "proche" : "loin",
          String.format(java.util.Locale.ROOT, "%.2f", tip.y - (target.getY() + 1)), target.toShortString(), String.format(java.util.Locale.ROOT, "%.2f", top),
          Math.round(angle), angle < mc.options.fov().get() / 2.0 ? "dans le champ" : "hors champ");
    }

    private static void goHome()
    {
        if (home == null)
        {
            return;
        }
        final double[] at = home;
        home = null;
        final Minecraft mc = Minecraft.getInstance();
        if (homeCamera != null)
        {
            mc.options.setCameraType(homeCamera);
            homeCamera = null;
        }
        teleport(mc, at[0], at[1], at[2], (float) at[3], (float) at[4]);
    }

    /**
     * Moves the player on the integrated server and, at once, on the client: the next target must not see the old place.
     */
    private static void teleport(final Minecraft mc, final double x, final double y, final double z, final float yaw, final float pitch)
    {
        if (mc.player == null)
        {
            return;
        }
        final IntegratedServer server = mc.getSingleplayerServer();
        if (server != null)
        {
            final UUID id = mc.player.getUUID();
            server.submit(() -> {
                final ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null)
                {
                    player.teleportTo(player.serverLevel(), x, y, z, yaw, pitch);
                }
            }).join();
        }
        mc.player.moveTo(x, y, z, yaw, pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
        mc.player.setYHeadRot(yaw);
        mc.player.setDeltaMovement(Vec3.ZERO);
    }
}
