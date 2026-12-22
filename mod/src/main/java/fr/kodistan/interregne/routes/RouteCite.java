package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.routes.plan.HeightField;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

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
     * Where a road bound for the city stops: on the axis of the south bridge (the southernmost box of a generated city),
     * the first block south of it outside the lands and their buffer; for a city without a bridge, the first such block
     * straight south of its centre.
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
        while (interdit(zone, marge, x + 0.5, z + 0.5))
        {
            z++;
        }
        return new int[] {x, z + 1};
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
        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, out[0], out[1]) - 1;
        return new BlockPos(out[0], y, out[1]);
    }
}
