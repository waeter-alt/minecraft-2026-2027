package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.routes.plan.HeightField;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * No road changes a block of the imperial city's lands (its zone grown by {@code cite.marge}: walls, moats, mound,
 * Duncan's decor). The planner treats the lands, and {@link #BUFFER} blocks around them for the road's shoulders, cuts
 * and felled trees, as out of bounds and goes round them; a road whose end lies inside stops instead at the edge of the
 * lands, on the axis of the south bridge (the causeway the players know); the survey band is widened so a way round
 * exists between two towns on either side of the city. {@link fr.kodistan.interregne.colony.RouteSite} also skips any
 * block in the lands, as a last net.
 */
public final class RouteCite
{
    /** Beyond the lands, the road's half width plus its cut and fill shoulders and the reach of a felled tree. */
    public static final int BUFFER = 8;
    /** Room around the lands for a road to go round them. */
    public static final int DETOUR = 64;
    /** Half the road's width plus one: the open ground an arrival keeps on each side of it and ahead. */
    public static final int APPROACH = 4;
    /** How far past {@link #bridgeEnd}, along the bridge's axis, an arrival looks for open ground. */
    public static final int SCAN = 160;
    /** How much the open ground round an arrival may rise or fall. */
    private static final int OPEN_STEP = 2;

    private RouteCite()
    {
    }

    /**
     * The city of this level, null when it has none or the guard is off.
     */
    @Nullable
    public static CityZone zone(final ServerLevel level)
    {
        if (!CiteGarde.enabled())
        {
            return null;
        }
        final CityZone zone = Empire.get(level.getServer()).cityZone();
        return zone != null && zone.dimension().equals(level.dimension().location().toString()) ? zone : null;
    }

    /**
     * Whether a road may not touch this column: in the lands or within {@link #BUFFER} of them.
     */
    public static boolean interdit(@Nullable final CityZone zone, final int marge, final double x, final double z)
    {
        return zone != null && zone.distance(x, z) <= marge + BUFFER;
    }

    /**
     * The box {minX, minZ, maxX, maxZ} a survey must also cover to go round the lands, or null when the band between a and
     * b ({@code half} wide) does not come near them.
     */
    @Nullable
    public static int[] detour(@Nullable final CityZone zone, final int marge, final int ax, final int az, final int bx, final int bz, final int half)
    {
        if (zone == null)
        {
            return null;
        }
        final double[] b = zone.bounds();
        final int reach = marge + BUFFER + DETOUR;
        final int minX = (int) Math.floor(b[0]) - reach;
        final int minZ = (int) Math.floor(b[1]) - reach;
        final int maxX = (int) Math.ceil(b[2]) + reach;
        final int maxZ = (int) Math.ceil(b[3]) + reach;
        final boolean near = Math.min(ax, bx) - half <= maxX && Math.max(ax, bx) + half >= minX && Math.min(az, bz) - half <= maxZ
                               && Math.max(az, bz) + half >= minZ;
        return near ? new int[] {minX, minZ, maxX, maxZ} : null;
    }

    /**
     * Marks out of bounds every column of the field a road may not touch.
     */
    public static void exclude(final HeightField field, @Nullable final CityZone zone, final int marge)
    {
        if (zone == null)
        {
            return;
        }
        final double[] b = zone.bounds();
        final int reach = marge + BUFFER;
        final int minX = Math.max(field.x0, (int) Math.floor(b[0]) - reach);
        final int minZ = Math.max(field.z0, (int) Math.floor(b[1]) - reach);
        final int maxX = Math.min(field.x0 + field.w - 1, (int) Math.ceil(b[2]) + reach);
        final int maxZ = Math.min(field.z0 + field.h - 1, (int) Math.ceil(b[3]) + reach);
        for (int z = minZ; z <= maxZ; z++)
        {
            for (int x = minX; x <= maxX; x++)
            {
                if (interdit(zone, marge, x + 0.5, z + 0.5))
                {
                    field.mark(x, z, HeightField.FOREIGN);
                }
            }
        }
    }

    /**
     * Where a road bound for the city stops, as the lands' shape alone tells: on the axis of the south bridge (the
     * southernmost box of a generated city), the first block south of it whose last {@link #APPROACH} rows, {@link #APPROACH}
     * columns either side, lie out of the lands and their buffer (the road's own width and its way in from the side are
     * then clear of them); for a city without a bridge, the same straight south of its centre.
     */
    public static int[] bridgeEnd(final CityZone zone, final int marge)
    {
        CityZone.Box south = null;
        if (zone.walls().size() >= 3)
        {
            for (final CityZone.Box box : zone.boxes())
            {
                if (south == null || box.maxZ() > south.maxZ())
                {
                    south = box;
                }
            }
        }
        final double[] b = zone.bounds();
        final int x = (int) Math.round(south == null ? (b[0] + b[2]) / 2 : (south.minX() + south.maxX()) / 2);
        int z = (int) Math.ceil(south == null ? b[3] : south.maxZ());
        while (!clear(zone, marge, x, z))
        {
            z++;
        }
        return new int[] {x, z};
    }

    private static boolean clear(final CityZone zone, final int marge, final int x, final int z)
    {
        for (int dz = 0; dz <= APPROACH; dz++)
        {
            for (int dx = -APPROACH; dx <= APPROACH; dx++)
            {
                if (interdit(zone, marge, x + dx + 0.5, z - dz + 0.5))
                {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Where the roads to the Empire end on this relief: {@link #bridgeEnd}, or further south on the bridge's axis, up to
     * {@link #SCAN} blocks, the first place a road can come to. Out of the lands the bridge may still run on over a
     * causeway between fields, ditches or a drop (Cite_test_80: farmland down to a void, crossed by a holed causeway): a
     * road can neither be laid there nor reach a point there, so it stops where the ground opens, {@link #APPROACH}
     * blocks either side and ahead of it natural and dry, even within {@link #OPEN_STEP}. Back to {@link #bridgeEnd} when
     * none is found. Pure; {@code RouteCiteTest}.
     *
     * @param field covers the bridge's axis from {@link #bridgeEnd} on, {@link #APPROACH} either side
     */
    public static int[] arrivee(final HeightField field, final CityZone zone, final int marge)
    {
        final int[] end = bridgeEnd(zone, marge);
        for (int z = end[1]; z <= end[1] + SCAN; z++)
        {
            if (open(field, end[0], z))
            {
                return new int[] {end[0], z};
            }
        }
        return end;
    }

    private static boolean open(final HeightField field, final int x, final int z)
    {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int dz = 0; dz <= APPROACH; dz++)
        {
            for (int dx = -APPROACH; dx <= APPROACH; dx++)
            {
                if (!field.inside(x + dx, z + dz) || field.flags(x + dx, z + dz) != 0)
                {
                    return false;
                }
                final int y = field.ground(x + dx, z + dz);
                min = Math.min(min, y);
                max = Math.max(max, y);
            }
        }
        return max - min <= OPEN_STEP;
    }

    /**
     * {@link #arrivee} in this level, on its ground block. Surveys the bridge's axis on the spot (a dozen chunks, loaded
     * or generated synchronously): called once per world, when the south gate is recorded.
     */
    public static BlockPos porteOuverte(final ServerLevel level, final CityZone zone, final int marge)
    {
        final int[] end = bridgeEnd(zone, marge);
        final int minX = end[0] - APPROACH;
        final int maxX = end[0] + APPROACH;
        final int minZ = end[1];
        final int maxZ = end[1] + SCAN + APPROACH;
        final HeightField field = new HeightField(minX, minZ, maxX - minX + 1, maxZ - minZ + 1);
        Arrays.fill(field.flags, (byte) HeightField.UNKNOWN);
        for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++)
        {
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++)
            {
                RouteProbe.sample(level, level.getChunk(cx, cz)).copyTo(field, cx, cz);
            }
        }
        final int[] at = arrivee(field, zone, marge);
        final int y = field.inside(at[0], at[1]) && field.flags(at[0], at[1]) == 0 ? field.ground(at[0], at[1])
                        : level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at[0], at[1]) - 1;
        return new BlockPos(at[0], y, at[1]);
    }

    /**
     * The same end, or one moved to {@link #bridgeEnd} when it lies where no road may go (a dock or post set inside the
     * lands). Loads the column it moves to, to stand on its ground.
     */
    public static RouteEnds.End horsDesTerres(final ServerLevel level, final RouteEnds.End end)
    {
        final BlockPos at = horsDesTerres(level, end.at());
        return at == end.at() ? end : new RouteEnds.End(at, null, end.colony(), -1, false);
    }

    /**
     * Same for a bare end (a Poste commercial's ground).
     */
    public static BlockPos horsDesTerres(final ServerLevel level, final BlockPos at)
    {
        final CityZone zone = zone(level);
        final int marge = CiteGarde.marge();
        if (!interdit(zone, marge, at.getX() + 0.5, at.getZ() + 0.5))
        {
            return at;
        }
        final int[] out = bridgeEnd(zone, marge);
        // On an unloaded chunk getHeight answers the bottom of the world: no road would ever reach that end
        level.getChunk(out[0] >> 4, out[1] >> 4);
        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, out[0], out[1]) - 1;
        return new BlockPos(out[0], y, out[1]);
    }
}
