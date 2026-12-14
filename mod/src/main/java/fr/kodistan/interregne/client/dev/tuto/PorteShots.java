package fr.kodistan.interregne.client.dev.tuto;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.colony.DoorSide;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/**
 * UiShot {@code tuto} targets of task D2 (chantier tutoriel-1b): the green door arrow on a ghost, per style. Only D2 writes here.
 * <p>
 * {@code screen=tuto:porte} takes them all, {@code tuto:porte:<nom>} one. Each sets a blueprint's ghost down on open
 * ground near the player, as a player would in the build mode, and looks at it from above, between the entrance's side
 * and the side it takes once turned a quarter: the same view for a plan and its turned twin, so the arrow is seen to
 * turn with the building.
 * <ul>
 * <li>{@code caledonia}, {@code caledonia-r90} (turned 90°), {@code medievaloak}, {@code savane}: the lumberjack's hut
 * in three styles;</li>
 * <li>{@code desaccord-1} to {@code -5}: five plans where DoorSide and the bay rule alone disagree
 * ({@code build/doorside-desaccords.txt}), drawn at random among distinct buildings (seed 20261214): is the door
 * really on DoorSide's side? Seen from straight in front of that side.</li>
 * </ul>
 * Not tutorial captures: the tutorial stays suspended, as for any ordinary target.
 */
public final class PorteShots
{
    /** How far from the player the ghost is set down: clear of the colony's own buildings around him. */
    private static final int AWAY = 30;
    /** Half the side of the square of ground sampled for flatness. */
    private static final int HALF = 8;
    /** The camera's distance to the ghost: a hut of 10 to 20 blocks fills the middle of the view. */
    private static final double DISTANCE = 24;

    private PorteShots()
    {
    }

    public static void add(final UiScenarios.TutoTargets targets)
    {
        shot(targets, "caledonia", "Caledonia", "fundamentals/lumberjack1.blueprint", RotationMirror.NONE);
        shot(targets, "caledonia-r90", "Caledonia", "fundamentals/lumberjack1.blueprint", RotationMirror.R90);
        shot(targets, "medievaloak", "Medieval Oak", "fundamentals/lumberjack1.blueprint", RotationMirror.NONE);
        shot(targets, "savane", "Urban Savanna", "fundamentals/lumberjack1.blueprint", RotationMirror.NONE);
        // DoorSide east (porte réelle), baie north
        shot(targets, "desaccord-1", "Caledonia", "craftsmanship/masonry/sifter2.blueprint", RotationMirror.NONE);
        // DoorSide north (passage), baie east
        shot(targets, "desaccord-2", "Incan", "craftsmanship/metallurgy/blacksmith1.blueprint", RotationMirror.NONE);
        // DoorSide north (passage), baie west
        shot(targets, "desaccord-3", "Incan", "craftsmanship/metallurgy/smeltery1.blueprint", RotationMirror.NONE);
        // DoorSide east (passage), baie west
        shot(targets, "desaccord-4", "Pagoda", "craftsmanship/metallurgy/mechanic1.blueprint", RotationMirror.NONE);
        // DoorSide south (passage), baie west
        shot(targets, "desaccord-5", "Urban Birch", "military/guardtower1.blueprint", RotationMirror.NONE);
    }

    private static void shot(final UiScenarios.TutoTargets targets, final String name, final String pack, final String file, final RotationMirror rotation)
    {
        // No tutorial state: an ordinary capture of the build mode
        targets.add("porte", name, 40, () -> open(name, pack, file, rotation), null);
    }

    private static void open(final String name, final String pack, final String file, final RotationMirror rotation)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null)
        {
            return;
        }
        final StructurePackMeta meta = StructurePacks.getStructurePack(pack);
        if (meta == null)
        {
            InterregneMod.LOGGER.warn("PorteShots {}: pack {} absent", name, pack);
            return;
        }
        final BlockPos ground = ground(mc);
        if (!BuildMode.showForUiShot(new CatalogueIndex.Ref(pack, meta.getPath().resolve(file)), "Porte : " + name, ground, rotation))
        {
            InterregneMod.LOGGER.warn("PorteShots {}: {} {} unreadable", name, pack, file);
            return;
        }
        mc.setScreen(new BuildModeScreen());
        final Direction side = BuildMode.doorSide();
        InterregneMod.LOGGER.info("PorteShots {}: {} {} {} -> door side {}", name, pack, file, rotation, side);
        if (side == null)
        {
            return;
        }
        final double dx;
        final double dz;
        if (name.startsWith("desaccord"))
        {
            // Right in front of the side found: is the door there?
            dx = side.getStepX();
            dz = side.getStepZ();
        }
        else
        {
            // The camera of the unturned plan, for both: halfway between its door side and that side turned a quarter
            final Direction unturned = rotation == RotationMirror.R90 ? DoorSide.rotate(side, RotationMirror.R270) : side;
            final Direction turned = DoorSide.rotate(unturned, RotationMirror.R90);
            dx = unturned.getStepX() + turned.getStepX();
            dz = unturned.getStepZ() + turned.getStepZ();
        }
        // AerialCamera stands at focus + (sin yaw, -cos yaw) * distance
        final float yaw = (float) Math.toDegrees(Math.atan2(dx, -dz));
        AerialCamera.start(ground.above(), yaw, ground, 110);
        // Close enough to see the door and the arrow: the distance is kept from whatever used the camera before
        AerialCamera.zoom(DISTANCE / AerialCamera.distance());
    }

    /**
     * The ground block to set the ghost on: the flattest of four spots {@link #AWAY} blocks from the player.
     */
    private static BlockPos ground(final Minecraft mc)
    {
        final BlockPos player = mc.player.blockPosition();
        BlockPos best = null;
        int bestSpread = Integer.MAX_VALUE;
        for (final Direction direction : Direction.Plane.HORIZONTAL)
        {
            final BlockPos centre = player.relative(direction, AWAY);
            final Integer spread = spread(mc, centre);
            if (spread != null && spread < bestSpread)
            {
                bestSpread = spread;
                best = centre;
            }
        }
        final BlockPos at = best != null ? best : player;
        return new BlockPos(at.getX(), mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) - 1, at.getZ());
    }

    /** Highest minus lowest ground on the square around this spot, null if part of it is not loaded. */
    @Nullable
    private static Integer spread(final Minecraft mc, final BlockPos centre)
    {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int x = centre.getX() - HALF; x <= centre.getX() + HALF; x++)
        {
            for (int z = centre.getZ() - HALF; z <= centre.getZ() + HALF; z++)
            {
                if (!mc.level.hasChunk(x >> 4, z >> 4))
                {
                    return null;
                }
                final int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        return high - low;
    }
}
