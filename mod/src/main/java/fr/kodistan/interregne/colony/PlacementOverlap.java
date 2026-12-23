package fr.kodistan.interregne.colony;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.util.ColonyUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

/**
 * A hut placed with the build tool must not overlap a building of the colony: MineColonies places it anyway and the
 * builder then flattens the old building in silence (warehouse under the depot, town hall under the academy, playtest
 * 2026-11-27). Both footprints are taken at their maximum level, since a level 1 that fits can still grow into the
 * neighbour.
 */
public final class PlacementOverlap
{
    /**
     * Buildings farther than this from the new footprint are not checked at their maximum level (that means reading
     * their blueprint): no hut grows by that much.
     */
    private static final int MAX_LEVEL_MARGIN = 32;

    private static final int HIGHEST_LEVEL = 5;

    private PlacementOverlap()
    {
    }

    /**
     * Why the blueprint cannot go there, or null when its footprint touches no building of the colony.
     */
    @Nullable
    public static Component refusal(
      @Nullable final IColony colony,
      final Level world,
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final BlockPos pos,
      final RotationMirror rotMir)
    {
        if (colony == null)
        {
            return null;
        }
        final BoundingBox placed = maxLevelBox(world, blueprint, packName, blueprintPath, pos, rotMir);
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            // The same hut put down again where it stands is MineColonies' own business, not an overlap
            if (building.getPosition().equals(pos))
            {
                continue;
            }
            if (placed.intersects(existingBox(world, building, placed)))
            {
                return Component.literal("Impossible de construire ici : l'emprise touche ")
                  .append(Component.translatable(building.getBuildingDisplayName()))
                  .append(" (" + building.getPosition().toShortString() + ").")
                  .withStyle(ChatFormatting.RED);
            }
        }
        return null;
    }

    /** Reads a blueprint of a pack, or null; the build mode keeps what it read (PlacementCheck), the server reads again. */
    @FunctionalInterface
    public interface Chargeur
    {
        @Nullable
        Blueprint charger(String pack, String path);
    }

    /** The footprint of a blueprint about to be placed at {@code pos}, at its highest level (server side: the plans are read here). */
    public static BoundingBox maxLevelBox(
      final Level world,
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final BlockPos pos,
      final RotationMirror rotMir)
    {
        return maxLevelBox(world, box(ColonyUtils.calculateCorners(pos, world, blueprint, rotMir)), packName, blueprintPath, pos, rotMir,
          (pack, path) -> load(world, pack, path));
    }

    /**
     * The footprint {@code current} of a blueprint about to be placed, grown to what its highest level will cover. Shared by
     * the server's refusal and the build mode's check, so the two always agree (tour 1, E3).
     */
    public static BoundingBox maxLevelBox(
      final Level world,
      final BoundingBox current,
      final String packName,
      final String blueprintPath,
      final BlockPos pos,
      final RotationMirror rotMir,
      final Chargeur chargeur)
    {
        if (cheminNiveau(blueprintPath, 0) == null)
        {
            return current;
        }
        for (int max = HIGHEST_LEVEL; max > niveauDuChemin(blueprintPath); max--)
        {
            final Blueprint blueprint = chargeur.charger(packName, cheminNiveau(blueprintPath, max));
            if (blueprint != null)
            {
                return union(current, box(ColonyUtils.calculateCorners(pos, world, blueprint, rotMir)));
            }
        }
        return current;
    }

    /** The extent of a building of the colony, at its maximum level when it is near {@code near} (server side). */
    public static BoundingBox existingBox(final Level world, final IBuilding building, final BoundingBox near)
    {
        return existingBox(world, box(building.getCorners()), building.getBuildingLevel(), building.getMaxBuildingLevel(), building.getStructurePack(),
          building.getBlueprintPath(), building.getPosition(), building.getRotationMirror(), near, (pack, path) -> load(world, pack, path));
    }

    /**
     * The extent {@code current} of a building of the colony, grown to its maximum level when it is near {@code near} and not
     * there yet.
     */
    public static BoundingBox existingBox(
      final Level world,
      final BoundingBox current,
      final int level,
      final int maxLevel,
      final String pack,
      final String path,
      final BlockPos pos,
      final RotationMirror rotMir,
      final BoundingBox near,
      final Chargeur chargeur)
    {
        if (!current.inflatedBy(MAX_LEVEL_MARGIN).intersects(near) || level >= maxLevel)
        {
            return current;
        }
        final String higher = cheminNiveau(path, maxLevel);
        final Blueprint max = higher == null ? null : chargeur.charger(pack, higher);
        return max == null ? current : union(current, box(ColonyUtils.calculateCorners(pos, world, max, rotMir)));
    }

    /**
     * The plateau P of a building standing at {@code pos} with this plan: the Y of the plan's ground layer
     * ({@code pos.y − ground anchor offset}). Shared by the server's automatic ground and the build mode, so a new building
     * snaps to the same neighbour plateau on both sides (terrain.Sol.hauteurConseillee). {@link Integer#MIN_VALUE} when the
     * plan cannot be read.
     */
    public static int plateau(final BlockPos pos, final String pack, final String path, final Chargeur chargeur)
    {
        final Blueprint plan = chargeur.charger(pack, path);
        return plan == null ? Integer.MIN_VALUE : pos.getY() - com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils.getGroundAnchorOffset(plan, 1);
    }

    /**
     * A building's box counts as a neighbour of a footprint for the plateau snapping when the horizontal gap between them is
     * at most {@code terrain.Sol.MARGE_MAX} columns on both axes (as client.build.SolApercu): the widest slope reaches that far.
     */
    public static boolean voisin(final BoundingBox autre, final BoundingBox emprise)
    {
        final int dx = Math.max(0, Math.max(emprise.minX() - autre.maxX(), autre.minX() - emprise.maxX()));
        final int dz = Math.max(0, Math.max(emprise.minZ() - autre.maxZ(), autre.minZ() - emprise.maxZ()));
        return Math.max(dx, dz) <= fr.kodistan.interregne.terrain.Sol.MARGE_MAX;
    }

    /**
     * The path of the same plan at another level: {@code fundamentals/townhall1.blueprint} at 5 is
     * {@code fundamentals/townhall5.blueprint}. Null for a plan whose name does not end with its level.
     */
    @Nullable
    public static String cheminNiveau(final String path, final int level)
    {
        final String stem = path.replace(".blueprint", "");
        if (stem.isEmpty() || !Character.isDigit(stem.charAt(stem.length() - 1)))
        {
            return null;
        }
        return stem.substring(0, stem.length() - 1) + level + ".blueprint";
    }

    /** The level the plan's name ends with, or 0. */
    public static int niveauDuChemin(final String path)
    {
        final String stem = path.replace(".blueprint", "");
        return stem.isEmpty() || !Character.isDigit(stem.charAt(stem.length() - 1)) ? 0 : stem.charAt(stem.length() - 1) - '0';
    }

    /** Reads the plans from the structure packs (server side). */
    public static Chargeur chargeur(final Level world)
    {
        return (pack, path) -> load(world, pack, path);
    }

    @Nullable
    private static Blueprint load(final Level world, final String pack, final String path)
    {
        try
        {
            return StructurePacks.getBlueprint(pack, path, true, world.registryAccess());
        }
        catch (final RuntimeException e)
        {
            return null;
        }
    }

    private static BoundingBox box(final Tuple<BlockPos, BlockPos> corners)
    {
        return BoundingBox.fromCorners(corners.getA(), corners.getB());
    }

    private static BoundingBox union(final BoundingBox a, final BoundingBox b)
    {
        return new BoundingBox(Math.min(a.minX(), b.minX()), Math.min(a.minY(), b.minY()), Math.min(a.minZ(), b.minZ()),
          Math.max(a.maxX(), b.maxX()), Math.max(a.maxY(), b.maxY()), Math.max(a.maxZ(), b.maxZ()));
    }
}
