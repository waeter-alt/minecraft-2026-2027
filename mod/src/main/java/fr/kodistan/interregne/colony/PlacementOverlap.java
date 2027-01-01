package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.terrain.AncreSol;
import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.util.ColonyUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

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
            if (memesColonnes(placed, existingBox(world, building, placed)))
            {
                return Component.literal("Impossible de construire ici : l'emprise touche ")
                  .append(Component.translatable(building.getBuildingDisplayName()))
                  .append(".")
                  .withStyle(ChatFormatting.RED);
            }
        }
        // A depot put on a wall still being built left a hole in it, open for good
        final var mur = world.getServer() == null ? null : fr.kodistan.interregne.walls.WallRegistry.get(world.getServer()).of(colony);
        if (mur != null && fr.kodistan.interregne.walls.WallTrace.touche(mur.points(), mur.closed(), placed.minX(), placed.minZ(), placed.maxX(), placed.maxZ()))
        {
            return Component.literal("Impossible de construire ici : l'emprise touche ta muraille.").withStyle(ChatFormatting.RED);
        }
        return null;
    }

    /**
     * Whether two footprints share a column, whatever their heights: a tavern aimed low in a slope went under the yard of the
     * bank above it, and left that yard hanging over a cave (terrain v3).
     */
    public static boolean memesColonnes(final BoundingBox a, final BoundingBox b)
    {
        return a.intersects(b.minX(), b.minZ(), b.maxX(), b.maxZ());
    }

    /** Reads a blueprint of a pack, or null; the build mode keeps what it read (PlacementCheck), the server reads again. */
    @FunctionalInterface
    public interface Chargeur
    {
        @Nullable
        Blueprint charger(String pack, String path);
    }

    /** The extent of a plan placed at {@code pos} with {@code rotMir}, or null when the plan cannot be read. */
    @FunctionalInterface
    private interface Boite
    {
        @Nullable
        BoundingBox de(String pack, String path, BlockPos pos, RotationMirror rotMir);
    }

    private record Forme(String pack, String path, RotationMirror rotMir)
    {
    }

    /**
     * Server side, the extent of each plan at the origin, per pack, plan and rotation (empty when unreadable). Structurize
     * reads and unzips a plan at every call: four or five plans read per placement tick made it last 135 to 193 ms
     * (terraformation v2, T5). The extent only depends on the plan's file, so it is read once.
     */
    private static final Map<Forme, Optional<BoundingBox>> BOITES = new ConcurrentHashMap<>();
    /** Server side, the ground anchor offset of each plan ({@link #plateau}), read once for the same reason. */
    private static final Map<Forme, Optional<Integer>> ANCRES_SOL = new ConcurrentHashMap<>();
    /** The plans {@link #plateauxLus} is reading. */
    private static final Set<Forme> EN_LECTURE = ConcurrentHashMap.newKeySet();

    /** The footprint of a blueprint about to be placed at {@code pos}, at its highest level (server side: the plans are read here). */
    public static BoundingBox maxLevelBox(
      final Level world,
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final BlockPos pos,
      final RotationMirror rotMir)
    {
        return maxLevelBox(box(ColonyUtils.calculateCorners(pos, world, blueprint, rotMir)), packName, blueprintPath, pos, rotMir, boiteServeur(world));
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
        return maxLevelBox(current, packName, blueprintPath, pos, rotMir, boite(world, chargeur));
    }

    private static BoundingBox maxLevelBox(
      final BoundingBox current,
      final String packName,
      final String blueprintPath,
      final BlockPos pos,
      final RotationMirror rotMir,
      final Boite boite)
    {
        if (cheminNiveau(blueprintPath, 0) == null)
        {
            return current;
        }
        for (int max = HIGHEST_LEVEL; max > niveauDuChemin(blueprintPath); max--)
        {
            final BoundingBox higher = boite.de(packName, cheminNiveau(blueprintPath, max), pos, rotMir);
            if (higher != null)
            {
                return union(current, higher);
            }
        }
        return current;
    }

    /** The extent of a building of the colony, at its maximum level when it is near {@code near} (server side). */
    public static BoundingBox existingBox(final Level world, final IBuilding building, final BoundingBox near)
    {
        return existingBox(box(building.getCorners()), building.getBuildingLevel(), building.getMaxBuildingLevel(), building.getStructurePack(),
          building.getBlueprintPath(), building.getPosition(), building.getRotationMirror(), near, boiteServeur(world));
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
        return existingBox(current, level, maxLevel, pack, path, pos, rotMir, near, boite(world, chargeur));
    }

    private static BoundingBox existingBox(
      final BoundingBox current,
      final int level,
      final int maxLevel,
      final String pack,
      final String path,
      final BlockPos pos,
      final RotationMirror rotMir,
      final BoundingBox near,
      final Boite boite)
    {
        if (!memesColonnes(current.inflatedBy(MAX_LEVEL_MARGIN), near) || level >= maxLevel)
        {
            return current;
        }
        final String higher = cheminNiveau(path, maxLevel);
        final BoundingBox max = higher == null ? null : boite.de(pack, higher, pos, rotMir);
        return max == null ? current : union(current, max);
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
        return plan == null ? Integer.MIN_VALUE : pos.getY() - AncreSol.decalage(plan);
    }

    /** {@link #plateau(BlockPos, String, String, Chargeur)} server side, each plan read once. */
    public static int plateau(final Level world, final BlockPos pos, final String pack, final String path)
    {
        return ANCRES_SOL.computeIfAbsent(new Forme(pack, path, RotationMirror.NONE), f -> {
            final Blueprint plan = load(world, pack, path);
            return plan == null ? Optional.empty() : Optional.of(AncreSol.decalage(plan));
        }).map(offset -> pos.getY() - offset).orElse(Integer.MIN_VALUE);
    }

    /**
     * Reads, off the server thread, the plans {@link #plateau(Level, BlockPos, String, String)} will need for these
     * buildings: one plan read and unzipped in the tick costs 20 to 35 ms, and a town has dozens.
     *
     * @return true once they are all known: {@code plateau} then reads nothing
     */
    public static boolean plateauxLus(final Level world, final Collection<IBuilding> buildings)
    {
        boolean lus = true;
        for (final IBuilding b : buildings)
        {
            final String pack = b.getStructurePack();
            final String path = b.getBlueprintPath();
            if (pack == null || path == null)
            {
                continue;
            }
            final Forme forme = new Forme(pack, path, RotationMirror.NONE);
            if (!ANCRES_SOL.containsKey(forme))
            {
                lus = false;
                if (EN_LECTURE.add(forme))
                {
                    CompletableFuture.runAsync(() -> plateau(world, BlockPos.ZERO, pack, path), Util.ioPool())
                      .whenComplete((r, e) -> EN_LECTURE.remove(forme));
                }
            }
        }
        return lus;
    }

    /** Forgets the plans read server side (to measure a placement tick from cold, or after the packs changed). */
    public static void oublierPlans()
    {
        BOITES.clear();
        ANCRES_SOL.clear();
    }

    /** As {@link #BOITES}, for the plans the build mode reads. */
    private static final Map<Forme, BoundingBox> BOITES_LUES = new ConcurrentHashMap<>();

    /** The build mode changed worlds. */
    public static void oublierBoitesLues()
    {
        BOITES_LUES.clear();
    }

    private static Boite boite(final Level world, final Chargeur chargeur)
    {
        return (pack, path, pos, rotMir) -> {
            final Forme forme = new Forme(pack, path, rotMir);
            BoundingBox boite = BOITES_LUES.get(forme);
            if (boite == null)
            {
                final Blueprint plan = chargeur.charger(pack, path);
                if (plan == null)
                {
                    return null;
                }
                // Kept: calculateCorners turns the whole plan, and two houses of one plan facing two ways had it turned twice a check
                boite = box(ColonyUtils.calculateCorners(BlockPos.ZERO, world, plan, rotMir));
                BOITES_LUES.put(forme, boite);
            }
            return boite.moved(pos.getX(), pos.getY(), pos.getZ());
        };
    }

    /** The extent is the plan's at the origin, moved to {@code pos} ({@link ColonyUtils#calculateCorners} only translates). */
    private static Boite boiteServeur(final Level world)
    {
        return (pack, path, pos, rotMir) -> BOITES.computeIfAbsent(new Forme(pack, path, rotMir), f -> {
            final Blueprint plan = load(world, pack, path);
            return plan == null ? Optional.empty() : Optional.of(box(ColonyUtils.calculateCorners(BlockPos.ZERO, world, plan, rotMir)));
        }).map(b -> b.moved(pos.getX(), pos.getY(), pos.getZ())).orElse(null);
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
