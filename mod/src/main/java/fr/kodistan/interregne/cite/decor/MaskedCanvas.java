package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CiteClearance;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A plot's own canvas that leaves the walking cells of the logical plan ({@link CiteClearance}) free: a block that is not
 * air, above the plot's ground, on a reserved cell is not set. For the structures whose plot a path touches at one edge
 * (a corner garden at the end of its footpath, the palace gardens under the arms of the stair): the edge the path enters
 * stays open, the rest of the plot is drawn as before. Air and the ground itself go through.
 */
public final class MaskedCanvas implements Canvas
{
    private final Canvas        inner;
    private final Site          site;
    private final CiteClearance clearance;
    private final int           ground;

    private MaskedCanvas(final Canvas inner, final Site site, final CiteClearance clearance, final int ground)
    {
        this.inner = inner;
        this.site = site;
        this.clearance = clearance;
        this.ground = ground;
    }

    /** The site's canvas, masked when the plan has a logical plan; {@code ground} is the Y of the plot's ground block. */
    public static Canvas of(final Site site, final int ground)
    {
        if (site.plan() == null || site.plan().circulation == null)
        {
            return site.canvas();
        }
        return new MaskedCanvas(site.canvas(), site, site.plan().clearance(), ground);
    }

    /** Whether a local column of the site is a reserved cell. */
    public static boolean reserved(final Site site, final int lx, final int lz)
    {
        return site.plan() != null && site.plan().clearance().reserved(site.planX(lx, lz), site.planZ(lx, lz));
    }

    @Override
    public BlockState get(final int x, final int y, final int z)
    {
        return inner.get(x, y, z);
    }

    @Override
    public void set(final int x, final int y, final int z, final BlockState state)
    {
        if (y > ground && !state.isAir() && clearance.reserved(site.planX(x, z), site.planZ(x, z)))
        {
            return;
        }
        inner.set(x, y, z, state);
    }

    @Override
    public void marker(final Marker marker)
    {
        inner.marker(marker);
    }

    @Override
    public void roof(final int x, final int y, final int z)
    {
        inner.roof(x, y, z);
    }

    @Override
    public void roofFill(final int x, final int y, final int z)
    {
        inner.roofFill(x, y, z);
    }
}
