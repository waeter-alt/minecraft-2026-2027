package fr.kodistan.interregne.client.build;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.placement.handlers.placement.PlacementError;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.core.items.ItemSupplyCampDeployer;
import com.minecolonies.core.items.ItemSupplyChestDeployer;
import net.minecraft.world.entity.player.Player;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.colony.ClientFondation;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.HutQuotas;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.garrison.Caserne;
import fr.kodistan.interregne.colony.UniqueHuts;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the client can tell, before the order goes out, of the spot where a building would stand. A red line is a sure
 * refusal: it is worked out as the server works it out (MineColonies' own « inside the colony » test, our overlap test at
 * the maximum level of both buildings, the unique huts, the quotas, the barracks' towers), so the build mode greys the
 * validation and says why instead of sending an order bound to fail (tour 1, E3). Amber is only a doubt (slope, ground not
 * loaded yet) and never forbids confirming.
 */
final class PlacementCheck
{
    /** A drop of this many blocks between points of the footprint is worth a word. */
    private static final int STEEP = 6;
    /** Blueprints read for the maximum-level test, by pack and path: the checks run again every few hundred milliseconds. */
    private static final Map<String, Optional<Blueprint>> LUS = new ConcurrentHashMap<>();
    /** The world {@link #LUS} was read in: a plan keeps the first world it was turned in, and throws « World mismatch » in any other. */
    private static java.lang.ref.WeakReference<Level> mondeLu = new java.lang.ref.WeakReference<>(null);

    /** One line of the report: its colour and what it says. */
    record Row(Ui.State state, String text)
    {
    }

    /** The plan being placed, for the test at its maximum level; null fields when it is not known. */
    record Plan(@Nullable String pack, @Nullable String path, RotationMirror rotation)
    {
    }

    private PlacementCheck()
    {
    }

    public static final String CASERNE_DEBORDE = "La caserne doit tenir dans ta ville";

    static List<Row> of(final Level level, final BoundingBox box, @Nullable final BlockPos anchor, final String buildingId, final boolean hut, final Plan plan)
    {
        final List<Row> rows = new ArrayList<>();
        final BlockPos centre = new BlockPos(box.getCenter().getX(), anchor == null ? box.minY() : anchor.getY(), box.getCenter().getZ());
        final IColonyView colony = IColonyManager.getInstance().getClosestColonyView(level, centre);
        final boolean townHall = "townhall".equals(buildingId);

        if (townHall)
        {
            // The same rule the server checks before placing (Fondation): refused here, the hut block is never put down
            final BlockPos at = anchor == null ? centre : anchor;
            final FondationLimites.Refus loin = colony != null && colony.isCoordInColony(level, at) ? null
              : ClientFondation.refus(level, at.getX(), at.getZ());
            rows.add(loin == null ? new Row(Ui.State.OK, "Fondation d'une ville") : new Row(Ui.State.BAD, loin.phrase()));
        }
        else if (colony == null || anchor != null && chargee(level, anchor.getX(), anchor.getZ()) && !colony.isCoordInColony(level, anchor))
        {
            rows.add(new Row(Ui.State.BAD, "Hors de ta ville"));
        }
        else
        {
            final Boolean dedans = dansLaVille(level, colony, box, anchor == null ? centre.getY() : anchor.getY(), Caserne.ID.equals(buildingId));
            if (dedans == null)
            {
                rows.add(new Row(Ui.State.WAIT, "Terres pas encore chargées"));
            }
            else if (!dedans)
            {
                rows.add(new Row(Ui.State.BAD, Caserne.ID.equals(buildingId) ? CASERNE_DEBORDE : "Déborde de ta ville"));
            }
            else
            {
                rows.add(new Row(Ui.State.OK, "Dans ta ville"));
            }
        }

        if (colony != null && !townHall)
        {
            final String touched = touched(level, colony, box, anchor, plan);
            rows.add(touched == null ? new Row(Ui.State.OK, "Emplacement libre") : new Row(Ui.State.BAD, "Touche : " + touched));
            if (hut && UniqueHuts.isUnique(buildingId) && count(colony, buildingId) > 0)
            {
                rows.add(new Row(Ui.State.BAD, "Un seul par ville : déjà construit"));
            }
            final int hallLevel = colony.getTownHall() == null ? 0 : colony.getTownHall().getBuildingLevel();
            if (hut && HutQuotas.atQuota(buildingId, count(colony, buildingId), hallLevel))
            {
                final int next = HutQuotas.nextLevel(buildingId, hallLevel);
                rows.add(new Row(Ui.State.BAD, next < 0 ? "Plafond atteint : " + HutQuotas.max(buildingId, hallLevel) + " au plus"
                  : "Plafond atteint : hôtel de ville niveau " + next + " pour un autre"));
            }
        }

        final int drop = slope(level, box);
        if (drop >= STEEP)
        {
            // « Terrain en pente : 12 blocs » was cut on the plate
            rows.add(new Row(Ui.State.WAIT, "Pente : " + drop + " blocs"));
        }
        else if (drop >= 0)
        {
            rows.add(new Row(Ui.State.OK, "Terrain praticable"));
        }
        return rows;
    }

    /**
     * The reason of the first sure refusal among these lines, or null when none is red.
     */
    @Nullable
    static String refus(final List<Row> rows)
    {
        return rows.stream().filter(row -> row.state() == Ui.State.BAD).map(Row::text).findFirst().orElse(null);
    }

    /**
     * Whether the footprint lies in the town as the server tests it: MineColonies samples one point per chunk from the
     * second block of each side ({@code SurvivalHandler.isBlueprintInColony}); for the barracks, our rule wants its four
     * corners ({@code CaserneRules}). Null when part of that ground is not loaded here: no verdict then.
     */
    @Nullable
    private static Boolean dansLaVille(final Level level, final IColonyView colony, final BoundingBox box, final int y, final boolean caserne)
    {
        final List<int[]> points = new ArrayList<>(pointsServeur(box.minX(), box.maxX(), box.minZ(), box.maxZ()));
        if (caserne)
        {
            points.addAll(List.of(new int[] {box.minX(), box.minZ()}, new int[] {box.maxX(), box.minZ()}, new int[] {box.minX(), box.maxZ()},
              new int[] {box.maxX(), box.maxZ()}));
        }
        for (final int[] point : points)
        {
            if (!chargee(level, point[0], point[1]))
            {
                return null;
            }
            if (!colony.isCoordInColony(level, new BlockPos(point[0], y, point[1])))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * The points MineColonies tests for « the plan is inside the colony »: from one past the low corner, every 16 blocks,
     * short of the high corner, on both axes.
     */
    static List<int[]> pointsServeur(final int minX, final int maxX, final int minZ, final int maxZ)
    {
        final List<int[]> points = new ArrayList<>();
        for (int x = minX + 1; x < maxX; x += 16)
        {
            for (int z = minZ + 1; z < maxZ; z += 16)
            {
                points.add(new int[] {x, z});
            }
        }
        return points;
    }

    private static boolean chargee(final Level level, final int x, final int z)
    {
        return level.hasChunk(x >> 4, z >> 4);
    }

    /**
     * The starting camp's or ship's own verdict, MineColonies' checks of the ground (solid ground and clear air for the camp,
     * water for the ship, no other colony's land) summed up in a line per kind of fault.
     */
    static List<Row> ofSupplies(final Level level, final boolean camp, final BlockPos pos, final Blueprint blueprint, final Player player)
    {
        final List<PlacementError> errors = new ArrayList<>();
        final boolean fits;
        try
        {
            fits = camp ? ItemSupplyCampDeployer.canCampBePlaced(level, pos, errors, player) : ItemSupplyChestDeployer.canShipBePlaced(level, pos, blueprint, errors, player);
        }
        catch (final RuntimeException e)
        {
            return List.of(new Row(Ui.State.WAIT, "Terrain non vérifié"));
        }
        // The camp and the ship carry a town hall: unpacked too close to the city, it could never found its town
        final FondationLimites.Refus loin = ClientFondation.refus(level, pos.getX(), pos.getZ());
        if (fits)
        {
            return loin == null ? List.of(new Row(Ui.State.OK, camp ? "Terrain adapté au camp" : "Assez d'eau sous le navire"))
              : List.of(new Row(Ui.State.BAD, loin.phrase()));
        }
        final List<Row> rows = new ArrayList<>();
        if (loin != null)
        {
            rows.add(new Row(Ui.State.BAD, loin.phrase()));
        }
        for (final PlacementError.PlacementErrorType type : PlacementError.PlacementErrorType.values())
        {
            final long count = errors.stream().filter(error -> error.getType() == type).count();
            if (count > 0)
            {
                rows.add(new Row(Ui.State.BAD, switch (type)
                {
                    case INSIDE_COLONY -> "Sur les terres d'une ville";
                    case NOT_SOLID -> "Pas de sol solide : " + count + " blocs";
                    case NEEDS_AIR_ABOVE -> "Des blocs gênent au-dessus : " + count;
                    case NOT_WATER -> "Pas assez d'eau : " + count + " blocs";
                }));
            }
        }
        return rows.isEmpty() ? List.of(new Row(Ui.State.BAD, "Terrain inadapté")) : rows;
    }

    /**
     * The name of a building whose present extent the footprint touches, or null.
     */
    @Nullable
    private static String touched(final Level level, final IColonyView colony, final BoundingBox box, @Nullable final BlockPos anchor, final Plan plan)
    {
        // Both at their maximum level, as the server's PlacementOverlap: a level 1 that fits can still grow into the neighbour
        final BoundingBox placed = anchor != null && plan.pack() != null && plan.path() != null
          ? PlacementOverlap.maxLevelBox(level, box, plan.pack(), plan.path(), anchor, plan.rotation(), (pack, path) -> lire(level, pack, path)) : box;
        for (final IBuildingView building : colony.getBuildings())
        {
            // The same hut put down again where it stands is MineColonies' own business, not an overlap
            if (building.getPosition().equals(anchor) || !(level.getBlockEntity(building.getPosition()) instanceof AbstractTileEntityColonyBuilding hutBlock))
            {
                continue;
            }
            final Tuple<BlockPos, BlockPos> corners = hutBlock.getSchematicCorners();
            if (corners == null || corners.getA() == null || corners.getB() == null)
            {
                continue;
            }
            final BoundingBox current = footprint(building.getPosition(), corners.getA(), corners.getB());
            final BoundingBox existing = building.getStructurePack() == null || building.getStructurePath() == null ? current
              : PlacementOverlap.existingBox(level, current, building.getBuildingLevel(), building.getBuildingMaxLevel(), building.getStructurePack(),
                building.getStructurePath(), building.getPosition(), building.getRotationMirror(), placed, (pack, path) -> lire(level, pack, path));
            if (placed.intersects(existing))
            {
                // A building its parent's plan put down (the warehouse's « Hutte du Livre ») is named by that parent: the
                // player never placed it (naif-2, 057). The catalogue's name: the registry id read « Touche : warehouse » (integ-1)
                final BlockPos parentPos = building.getParent();
                final IBuildingView parent = parentPos == null || BlockPos.ZERO.equals(parentPos) ? null : colony.getBuilding(parentPos);
                final IBuildingView named = parent != null && parent.getBuildingType() != null ? parent : building;
                return CatalogueIndex.buildingName(named.getBuildingType().getRegistryName().getPath(),
                  Component.translatable(named.getBuildingDisplayName()).getString());
            }
        }
        return null;
    }

    @Nullable
    private static Blueprint lire(final Level level, final String pack, final String path)
    {
        if (mondeLu.get() != level)
        {
            // Reconnected, or back from another dimension (arena, dungeon): the game crashed on the next building placed
            LUS.clear();
            mondeLu = new java.lang.ref.WeakReference<>(level);
        }
        return LUS.computeIfAbsent(pack + "|" + path, key -> {
            try
            {
                return Optional.ofNullable(StructurePacks.getBlueprint(pack, path, true, level.registryAccess()));
            }
            catch (final RuntimeException e)
            {
                return Optional.empty();
            }
        }).orElse(null);
    }

    /**
     * The extent of a hut in the world: the hut block keeps the corners of its plan relative to itself.
     */
    static BoundingBox footprint(final BlockPos hut, final BlockPos cornerA, final BlockPos cornerB)
    {
        return BoundingBox.fromCorners(hut.offset(cornerA), hut.offset(cornerB));
    }

    private static int count(final IColonyView colony, final String buildingId)
    {
        int count = 0;
        for (final IBuildingView building : colony.getBuildings())
        {
            if (building.getBuildingType().getRegistryName().getPath().equals(buildingId))
            {
                count++;
            }
        }
        return count;
    }

    /**
     * The greatest difference in ground height between the corners and the centre of the footprint, -1 when it is not loaded.
     */
    private static int slope(final Level level, final BoundingBox box)
    {
        final int[][] points = {
          {box.minX(), box.minZ()}, {box.maxX(), box.minZ()}, {box.minX(), box.maxZ()}, {box.maxX(), box.maxZ()},
          {box.getCenter().getX(), box.getCenter().getZ()}};
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (final int[] point : points)
        {
            if (!level.hasChunk(point[0] >> 4, point[1] >> 4))
            {
                return -1;
            }
            final int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING, point[0], point[1]);
            low = Math.min(low, height);
            high = Math.max(high, height);
        }
        return high - low;
    }
}
