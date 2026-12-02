package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the palace in its own frame (x 0…99 along the front, z 0 at the back to 59 at the court, Y absolute).
 * <p>
 * Everything is first poured as solid masses, then skinned from outside (stone below, plaster above, belts, pilasters,
 * quoins), roofed, hollowed into rooms, and only then pierced with windows and doors: the same rules dress every wall, and
 * a wall of two blocks keeps its panes recessed behind a stone frame.
 * <pre>
 *   z=2…39   keep, x 34…65, with four turrets that hold spiral stairs
 *   z=12…57  wings, x 0…23 and 76…99, round towers at their four corners
 *   z=12…35  annexes between wings and keep, x 24…35 and 64…75, a terrace on top
 *   z=56…58  gate wall, x 24…75, an arch on the axis; the court lies between it and the keep
 * </pre>
 */
final class PalaisBuild
{
    static final int W = 100;
    static final int D = 60;

    /** A rectangular mass: outer box, its top row, and the top of its stone plinth. */
    record Box(int x0, int z0, int x1, int z1, int top, int plinth)
    {
        boolean has(final int x, final int z)
        {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    /** A round tower: centre, radius, top row of its wall, cone pitch, and whether its cone is slate rather than red. */
    record Tour(int cx, int cz, int r, int top, double pitch, boolean slate)
    {
    }

    final Site site;
    final Pen p;
    final Canvas c;
    final int g;
    final int fl;
    final int f1;
    final int f2;
    final int f3;
    final long seed;

    final Box wingW;
    final Box wingE;
    final Box annexW;
    final Box annexE;
    final Box keep;
    final Box gate;
    final List<Box> boxes = new ArrayList<>();
    final List<Tour> towers = new ArrayList<>();
    /** Work that waits for the rooms to be carved (windows are found on the solid walls, cut afterwards). */
    final List<Runnable> later = new ArrayList<>();

    PalaisBuild(final Site site)
    {
        this.site = site;
        this.c = site.canvas();
        this.p = new Pen(c);
        this.g = site.y();
        this.fl = g + 2;
        this.f1 = fl + 10;
        this.f2 = fl + 18;
        this.f3 = f2 + 9;
        this.seed = site.seed();
        wingW = new Box(0, 12, 23, 57, f2, fl);
        wingE = new Box(76, 12, 99, 57, f2, fl);
        annexW = new Box(24, 12, 35, 35, f1, fl);
        annexE = new Box(64, 12, 75, 35, f1, fl);
        keep = new Box(34, 2, 65, 39, f3, fl);
        gate = new Box(24, 56, 75, 58, f1, g + 1);
        boxes.addAll(List.of(wingW, wingE, annexW, annexE, keep, gate));
        final int cornerTop = f2 + 14;
        towers.add(new Tour(6, 17, 5, cornerTop, 2.0, false));
        towers.add(new Tour(93, 17, 5, cornerTop, 2.0, false));
        towers.add(new Tour(6, 53, 5, cornerTop, 2.0, false));
        towers.add(new Tour(93, 53, 5, cornerTop, 2.0, false));
        towers.add(new Tour(28, 53, 3, f1 + 8, 2.0, true));
        towers.add(new Tour(71, 53, 3, f1 + 8, 2.0, true));
        final int turretTop = f3 + 6;
        towers.add(new Tour(32, 4, 3, turretTop, 2.5, false));
        towers.add(new Tour(67, 4, 3, turretTop, 2.5, false));
        towers.add(new Tour(32, 37, 3, turretTop, 2.5, false));
        towers.add(new Tour(67, 37, 3, turretTop, 2.5, false));
    }

    void run()
    {
        Cour.pave(this);
        for (final Box b : boxes)
        {
            p.box(b.x0, g, b.z0, b.x1, b.top, b.z1, Pen.STONE);
        }
        Facades.skin(this);
        Facades.roofs(this);
        Facades.roofDetails(this);
        // Towers after the roofs: where a roof runs into a tower, the round wall wins
        Facades.towers(this);
        Facades.planWindows(this);
        Salles.rooms(this);
        Facades.openings(this);
        Cour.build(this);
        Salles.furnish(this);
        Facades.ornaments(this);
        p.finishRails();
    }

    boolean inPlot(final int x, final int z)
    {
        return x >= 0 && x < W && z >= 0 && z < D;
    }

    static final Direction[] FACES = {Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST};
}
