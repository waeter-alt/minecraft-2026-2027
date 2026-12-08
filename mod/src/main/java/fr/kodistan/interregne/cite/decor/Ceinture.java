package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.CitePlan.Line;
import fr.kodistan.interregne.cite.CitePlan.Tower;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.CiteTerrain.Surface;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * "decor" layer, across the plan: the countryside round the ramparts and the strip of lawn inside their foot. The ground
 * between the walls and the open country is not left a lawn: it is cut into 26-block plots, and each plot that lies whole
 * on dry flat grass becomes a small scene (an orchard, a farm pen with its animals, a flower meadow with a picnic, a pond with
 * a jetty, a copse with a campfire, a wayside cross), each with a person or two. Between the scenes, footpaths wander and the grass
 * is sown with flowers, ferns and the odd tree. Inside the walls, the first blocks along the foot of the rampart get the same
 * flowers, so that no band of bare lawn is left between the stone and the city.
 */
public final class Ceinture implements CiteStructure
{
    public static final String ID = "ceinture_cite";

    /** The belt is bounded by the walls and by this distance from them. */
    public static final int REACH = 76;

    /** The belt's box: the hexagon's, widened by this much east and west and pushed this much north of the bastion. */
    private static final int MARGIN_X = 85;
    private static final int MARGIN_NORTH = 80;
    /** South edge of the belt: the river, the bridge and the south suburbs, which the walls do not move. */
    private static final int SOUTH_Z = 230; // reduction: inchangé, campagne sud (fleuve, faubourgs) fixe

    private static final int CELL = 26;
    private static final int PLOT = 22;

    public static void register(final CiteRegistry r)
    {
        r.structure(ID, CiteRegistry.DECOR, new Ceinture());
        r.pass(ID);
    }

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 0;
    }

    private static BlockState s(final Block b)
    {
        return b.defaultBlockState();
    }

    /** The state of one column of the belt. */
    private static final class Ctx
    {
        final CitePlan plan;
        final CiteTerrain terrain;
        final Canvas c;
        final Site site;
        final long seed;
        final boolean[][] valid;
        final int[][] dist;
        final boolean[][] claimed;
        final boolean[][] tree;
        final int minX;
        final int maxX;
        final int minZ;
        final int maxZ;

        Ctx(final Site site, final CitePlan plan, final CiteTerrain terrain, final int[] box, final boolean[][] valid, final int[][] dist)
        {
            this.minX = box[0];
            this.maxX = box[1];
            this.minZ = box[2];
            this.maxZ = box[3];
            this.site = site;
            this.plan = plan;
            this.terrain = terrain;
            this.c = site.canvas();
            this.seed = site.seed();
            this.valid = valid;
            this.dist = dist;
            this.claimed = new boolean[valid.length][valid[0].length];
            this.tree = new boolean[valid.length][valid[0].length];
        }

        int g(final int x, final int z)
        {
            return terrain.ground(x, z);
        }
    }

    @Override
    public void build(final Site site)
    {
        final CitePlan plan = site.plan();
        if (plan == null)
        {
            return;
        }
        final CiteTerrain terrain = new CiteTerrain(plan);
        final int[] box = box(plan);
        final int minX = box[0];
        final int minZ = box[2];
        final int w = box[1] - minX + 1;
        final int d = box[3] - minZ + 1;
        final boolean[][] valid = new boolean[w][d];
        for (int i = 0; i < w; i++)
        {
            for (int j = 0; j < d; j++)
            {
                valid[i][j] = outerFree(plan, terrain, minX + i, minZ + j);
            }
        }
        final Ctx x = new Ctx(site, plan, terrain, box, valid, ZonesLibres.distances(valid));
        scenes(x);
        for (int i = 0; i < w; i++)
        {
            for (int j = 0; j < d; j++)
            {
                if (valid[i][j] && !x.claimed[i][j])
                {
                    plant(x, minX + i, minZ + j, i, j);
                }
            }
        }
        footOfTheWall(x);
    }

    /** {minX, maxX, minZ, maxZ} of the belt, from the walls. */
    private static int[] box(final CitePlan plan)
    {
        final double[] hex = plan.hexagonBounds();
        return new int[] {(int) Math.floor(hex[0]) - MARGIN_X, (int) Math.ceil(hex[2]) + MARGIN_X, (int) Math.floor(plan.northZ()) - MARGIN_NORTH, SOUTH_Z};
    }

    /** Dry, plain grass outside the walls that no plot, road, tower or bank claims. */
    private static boolean outerFree(final CitePlan plan, final CiteTerrain terrain, final int bx, final int bz)
    {
        final double x = bx + 0.5;
        final double z = bz + 0.5;
        if (terrain.insideWalls(x, z))
        {
            return false;
        }
        final double wall = Geo.distToPolyline(plan.hexagon, true, x, z);
        if (wall < 7 || wall > REACH || terrain.surface(bx, bz) != Surface.GRASS || terrain.water(bx, bz) != Integer.MIN_VALUE || terrain.river(x, z) < plan.riverWidth / 2 + 7)
        {
            return false;
        }
        return clearOfPlan(plan, x, z, 4, 3, 7);
    }

    private static boolean clearOfPlan(final CitePlan plan, final double x, final double z, final double plot, final double road, final double tower)
    {
        for (final Element e : plan.elements)
        {
            if (e.shape().outside(x, z) < plot)
            {
                return false;
            }
        }
        for (final Line r : plan.roads)
        {
            if (Geo.distToPolyline(r.points(), false, x, z) <= r.width() / 2 + road)
            {
                return false;
            }
        }
        for (final Tower t : plan.towers)
        {
            if (Geo.dist(x, z, t.x(), t.z()) < t.r() + tower)
            {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- the scenes

    private static void scenes(final Ctx x)
    {
        for (int cx = Math.floorDiv(x.minX, CELL); cx <= Math.floorDiv(x.maxX, CELL); cx++)
        {
            for (int cz = Math.floorDiv(x.minZ, CELL); cz <= Math.floorDiv(x.maxZ, CELL); cz++)
            {
                final int x0 = cx * CELL + 2;
                final int z0 = cz * CELL + 2;
                if (x0 - 1 <= x.minX || z0 - 1 <= x.minZ || x0 + PLOT + 1 >= x.maxX || z0 + PLOT + 1 >= x.maxZ || !whole(x, x0, z0))
                {
                    continue;
                }
                final double pick = CiteTerrain.hash(cx * 31 + 7, cz * 17 - 3);
                if (pick < 0.05)
                {
                    continue;
                }
                final int spread = spread(x, x0, z0);
                int kind = (int) (CiteTerrain.hash(cx * 13 + 1, cz * 29 + 5) * 7);
                if (kind == 3 && spread != 0)
                {
                    kind = 2;
                }
                claim(x, x0, z0);
                final long k = x.seed + cx * 1009L + cz * 31L;
                switch (kind)
                {
                    case 0 -> orchard(x, x0, z0, k);
                    case 1 -> farm(x, x0, z0, k, cx, cz);
                    case 2 -> meadow(x, x0, z0, k);
                    case 3 -> pond(x, x0, z0, k);
                    case 4 -> copse(x, x0, z0, k);
                    case 5 -> shrine(x, x0, z0, k);
                    default -> farm(x, x0, z0, k, cx, cz);
                }
            }
        }
    }

    private static boolean whole(final Ctx x, final int x0, final int z0)
    {
        for (int dx = -1; dx <= PLOT; dx++)
        {
            for (int dz = -1; dz <= PLOT; dz++)
            {
                final int i = x0 + dx - x.minX;
                final int j = z0 + dz - x.minZ;
                if (!x.valid[i][j])
                {
                    return false;
                }
            }
        }
        return spread(x, x0, z0) <= 4;
    }

    /** Highest minus lowest ground of the plot: a pond needs 0, any scene at most 3. */
    private static int spread(final Ctx x, final int x0, final int z0)
    {
        int lo = Integer.MAX_VALUE;
        int hi = Integer.MIN_VALUE;
        for (int dx = -1; dx <= PLOT; dx++)
        {
            for (int dz = -1; dz <= PLOT; dz++)
            {
                final int g = x.g(x0 + dx, z0 + dz);
                lo = Math.min(lo, g);
                hi = Math.max(hi, g);
            }
        }
        return hi - lo;
    }

    private static void claim(final Ctx x, final int x0, final int z0)
    {
        for (int dx = -1; dx <= PLOT; dx++)
        {
            for (int dz = -1; dz <= PLOT; dz++)
            {
                x.claimed[x0 + dx - x.minX][z0 + dz - x.minZ] = true;
            }
        }
    }

    /** Grass floor of the plot, sown with flowers and grass in the gaps. */
    private static void lawn(final Ctx x, final int x0, final int z0, final long k, final double flowers)
    {
        for (int dx = 0; dx < PLOT; dx++)
        {
            for (int dz = 0; dz < PLOT; dz++)
            {
                final int bx = x0 + dx;
                final int bz = z0 + dz;
                final int g = x.g(bx, bz);
                x.c.set(bx, g, bz, s(Blocks.GRASS_BLOCK));
                final double n = Brush.noise(k, bx, g, bz);
                if (n < flowers)
                {
                    tall(x.c, bx, g + 1, bz, k, n / flowers);
                }
                else if (n < flowers + 0.22)
                {
                    x.c.set(bx, g + 1, bz, s(Blocks.SHORT_GRASS));
                }
            }
        }
    }

    /** A flower, now and then a two-block one (lilac, rose, peony, sunflower). */
    private static void tall(final Canvas c, final int x, final int y, final int z, final long k, final double t)
    {
        if (t < 0.22)
        {
            final Block b = switch ((int) (Brush.noise(k + 3, x, y, z) * 4))
            {
                case 0 -> Blocks.LILAC;
                case 1 -> Blocks.ROSE_BUSH;
                case 2 -> Blocks.PEONY;
                default -> Blocks.SUNFLOWER;
            };
            c.set(x, y, z, s(b).setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
            c.set(x, y + 1, z, s(b).setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        }
        else
        {
            c.set(x, y, z, Brush.flower(k, x, y, z));
        }
    }

    private static void fenceRing(final Ctx x, final int x0, final int z0)
    {
        final int xe = x0 + PLOT - 1;
        final int ze = z0 + PLOT - 1;
        for (int dx = 0; dx < PLOT; dx++)
        {
            fence(x, x0 + dx, z0, false);
            fence(x, x0 + dx, ze, dx == 10);
        }
        for (int dz = 1; dz < PLOT - 1; dz++)
        {
            fence(x, x0, z0 + dz, false);
            fence(x, xe, z0 + dz, false);
        }
    }

    private static void fence(final Ctx x, final int bx, final int bz, final boolean gate)
    {
        final int g = x.g(bx, bz);
        x.c.set(bx, g, bz, s(Blocks.GRASS_BLOCK));
        x.c.set(bx, g + 1, bz, gate ? s(Blocks.OAK_FENCE_GATE).setValue(FenceGateBlock.FACING, Direction.SOUTH) : s(Blocks.OAK_FENCE));
    }

    private static void person(final Ctx x, final int bx, final int bz, final Direction facing, final String who, final String tag)
    {
        x.site.planFigurant(bx, x.g(bx, bz) + 1, bz, facing, who, "ceinture-" + tag);
    }

    private static void animal(final Ctx x, final int bx, final int bz, final String entity, final String tag)
    {
        x.c.marker(Marker.animal(bx, x.g(bx, bz) + 1, bz, entity, "ceinture-" + tag));
    }

    /** Four fruit trees eleven blocks apart (a tree prunes the leaves five blocks round it), berry rows, a gardener. */
    private static void orchard(final Ctx x, final int x0, final int z0, final long k)
    {
        lawn(x, x0, z0, k, 0.1);
        fenceRing(x, x0, z0);
        for (int i = 0; i < 2; i++)
        {
            for (int j = 0; j < 2; j++)
            {
                final int tx = x0 + 5 + i * 11;
                final int tz = z0 + 5 + j * 11;
                final int g = x.g(tx, tz);
                if ((i + j) % 2 == 0)
                {
                    Trees.blossom(x.c, tx, g, tz, k + i * 3 + j);
                }
                else
                {
                    Trees.round(x.c, tx, g, tz, k + i * 3 + j, 3, 2.6, Mats.FEUILLES_CHENE, s(Blocks.OAK_LOG));
                    for (int a = -2; a <= 2; a++)
                    {
                        for (int b = -2; b <= 2; b++)
                        {
                            if (Brush.noise(k + 9, tx + a, g, tz + b) < 0.06 && x.g(tx + a, tz + b) == g && x.c.isAir(tx + a, g + 1, tz + b))
                            {
                                x.c.set(tx + a, g + 1, tz + b, s(Blocks.RED_MUSHROOM));
                            }
                        }
                    }
                }
            }
        }
        for (int row = 0; row < 2; row++)
        {
            final int rz = z0 + 10 + row * 2;
            for (int dx = 3; dx < PLOT - 3; dx++)
            {
                final int bx = x0 + dx;
                final int g = x.g(bx, rz);
                if (x.c.isAir(bx, g + 1, rz))
                {
                    x.c.set(bx, g + 1, rz, s(Blocks.SWEET_BERRY_BUSH).setValue(SweetBerryBushBlock.AGE, 3));
                }
            }
        }
        crates(x, x0 + PLOT - 4, z0 + 2);
        person(x, x0 + 11, z0 + 12, Direction.NORTH, "ouvrier", "verger" + x0 + "_" + z0);
    }

    private static void crates(final Ctx x, final int bx, final int bz)
    {
        final int g = x.g(bx, bz);
        x.c.set(bx, g + 1, bz, s(Blocks.BARREL));
        x.c.set(bx + 1, g + 1, bz, s(Blocks.HAY_BLOCK));
        x.c.set(bx, g + 1, bz + 1, s(Blocks.HAY_BLOCK));
        x.c.set(bx, g + 2, bz, s(Blocks.HAY_BLOCK));
    }

    /** A fenced pen with its animals, a trough, bales under a slab canopy and a farmhand. */
    private static void farm(final Ctx x, final int x0, final int z0, final long k, final int cx, final int cz)
    {
        lawn(x, x0, z0, k, 0.04);
        fenceRing(x, x0, z0);
        final String[] beasts = {"minecraft:sheep", "minecraft:cow", "minecraft:chicken", "minecraft:pig"};
        final String beast = beasts[Math.floorMod(cx * 3 + cz, beasts.length)];
        final int n = beast.endsWith("chicken") ? 4 : 3;
        for (int i = 0; i < n; i++)
        {
            animal(x, x0 + 6 + i * 4, z0 + 12 + (i % 2) * 3, beast, "ferme" + x0 + "_" + z0 + "_" + i);
        }
        // Trough: a cauldron full of water between two bales
        final int tx = x0 + 11;
        final int tz = z0 + 6;
        final int tg = x.g(tx, tz);
        x.c.set(tx, tg + 1, tz, s(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        x.c.set(tx - 1, tg + 1, tz, s(Blocks.HAY_BLOCK));
        x.c.set(tx + 1, tg + 1, tz, s(Blocks.HAY_BLOCK));
        // Canopy: four posts and a slab roof, bales and a barrel under it
        final int px = x0 + 3;
        final int pz = z0 + 3;
        final int pg = Math.max(Math.max(x.g(px, pz), x.g(px + 4, pz)), Math.max(x.g(px, pz + 3), x.g(px + 4, pz + 3)));
        for (final int[] p : new int[][] {{0, 0}, {4, 0}, {0, 3}, {4, 3}})
        {
            for (int y = x.g(px + p[0], pz + p[1]) + 1; y < pg + 3; y++)
            {
                x.c.set(px + p[0], y, pz + p[1], s(Blocks.OAK_LOG));
            }
        }
        for (int dx = -1; dx <= 5; dx++)
        {
            for (int dz = -1; dz <= 4; dz++)
            {
                x.c.set(px + dx, pg + 3, pz + dz, s(Blocks.SPRUCE_SLAB).setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM));
            }
        }
        for (int dx = 1; dx <= 3; dx++)
        {
            x.c.set(px + dx, x.g(px + dx, pz + 1) + 1, pz + 1, s(Blocks.HAY_BLOCK));
        }
        x.c.set(px + 2, x.g(px + 2, pz + 1) + 2, pz + 1, s(Blocks.HAY_BLOCK));
        x.c.set(px + 3, x.g(px + 3, pz + 2) + 1, pz + 2, s(Blocks.BARREL));
        x.c.set(px + 3, pg + 2, pz + 3, lantern());
        person(x, x0 + 7, z0 + 8, Direction.SOUTH, "ouvrier", "ferme" + x0 + "_" + z0);
    }

    private static BlockState lantern()
    {
        return s(Blocks.LANTERN).setValue(LanternBlock.HANGING, true);
    }

    /** A flower meadow with a picnic blanket, a shade tree and a pair of strollers. */
    private static void meadow(final Ctx x, final int x0, final int z0, final long k)
    {
        lawn(x, x0, z0, k, 0.5);
        final int mx = x0 + 11;
        final int mz = z0 + 11;
        for (int dx = -2; dx <= 1; dx++)
        {
            for (int dz = -2; dz <= 1; dz++)
            {
                final int bx = mx + dx;
                final int bz = mz + dz;
                final int g = x.g(bx, bz);
                x.c.set(bx, g + 1, bz, s((dx + dz) % 2 == 0 ? Blocks.RED_CARPET : Blocks.WHITE_CARPET));
            }
        }
        x.c.set(mx, x.g(mx, mz) + 2, mz, Brush.pottedFlower(k, mx, 0, mz));
        // Lamp post and shade tree
        final int lg = x.g(mx + 4, mz - 3);
        x.c.set(mx + 4, lg + 1, mz - 3, s(Blocks.OAK_FENCE));
        x.c.set(mx + 4, lg + 2, mz - 3, s(Blocks.OAK_FENCE));
        x.c.set(mx + 4, lg + 3, mz - 3, s(Blocks.LANTERN));
        final int tx = x0 + 4;
        final int tz = z0 + 15;
        Trees.round(x.c, tx, x.g(tx, tz), tz, k + 1, 4, 3.0, Mats.FEUILLES_CHENE, s(Blocks.OAK_LOG));
        // Maypole at the other corner
        final int px = x0 + 17;
        final int pz = z0 + 5;
        final int pg = x.g(px, pz);
        for (int y = 1; y <= 7; y++)
        {
            x.c.set(px, pg + y, pz, s(Blocks.OAK_LOG));
        }
        final Block[] banners = {Blocks.RED_WOOL, Blocks.YELLOW_WOOL, Blocks.BLUE_WOOL, Blocks.WHITE_WOOL};
        for (int i = 0; i < 4; i++)
        {
            final Direction d = Direction.from2DDataValue(i);
            for (int len = 1; len <= 3; len++)
            {
                x.c.set(px + d.getStepX(), pg + 7 - len, pz + d.getStepZ(), s(banners[i]));
            }
        }
        person(x, mx + 2, mz + 2, Direction.WEST, "passante", "pre" + x0 + "_" + z0);
        person(x, mx + 3, mz + 2, Direction.EAST, "passant", "pre" + x0 + "_" + z0 + "b");
    }

    /** A pond cut in flat ground with lily pads, flowers round it, a jetty and a fisherman. */
    private static void pond(final Ctx x, final int x0, final int z0, final long k)
    {
        lawn(x, x0, z0, k, 0.18);
        final int g = x.g(x0 + 11, z0 + 11);
        final int cx = x0 + 11;
        final int cz = z0 + 11;
        for (int dx = 0; dx < PLOT; dx++)
        {
            for (int dz = 0; dz < PLOT; dz++)
            {
                final int bx = x0 + dx;
                final int bz = z0 + dz;
                final double r = Math.hypot(bx - cx, bz - cz) + 1.6 * CiteTerrain.noise(bx / 6.0 + 4, bz / 6.0 - 2);
                if (r < 6.5)
                {
                    x.c.set(bx, g, bz, s(Blocks.WATER));
                    x.c.set(bx, g - 1, bz, s(Blocks.CLAY));
                    if (Brush.noise(k + 4, bx, g, bz) < 0.18)
                    {
                        x.c.set(bx, g + 1, bz, s(Blocks.LILY_PAD));
                    }
                }
                else if (r < 8.5)
                {
                    x.c.set(bx, g + 1, bz, Brush.noise(k + 5, bx, g, bz) < 0.5 ? s(Blocks.TALL_GRASS).setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER) : Brush.flower(k, bx, g, bz));
                    if (x.c.get(bx, g + 1, bz).is(Blocks.TALL_GRASS))
                    {
                        x.c.set(bx, g + 2, bz, s(Blocks.TALL_GRASS).setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
                    }
                }
            }
        }
        // Jetty from the south shore into the water; its piles stand in the clay
        for (int dz = 5; dz <= 9; dz++)
        {
            final int bz = cz + dz - 2;
            x.c.set(cx, g, bz, s(Blocks.SPRUCE_PLANKS));
            if (dz > 5 && dz % 2 == 1)
            {
                x.c.set(cx - 1, g + 1, bz, s(Blocks.OAK_FENCE));
                x.c.set(cx + 1, g + 1, bz, s(Blocks.OAK_FENCE));
            }
        }
        x.c.set(cx, g + 1, cz + 3, s(Blocks.BARREL));
        final int wx = x0 + 3;
        final int wz = z0 + 4;
        Trees.willow(x.c, wx, x.g(wx, wz), wz, k + 2);
        person(x, cx, cz + 6, Direction.NORTH, "passant", "etang" + x0 + "_" + z0);
    }

    /** Three trees nine blocks apart round a campfire with log seats. */
    private static void copse(final Ctx x, final int x0, final int z0, final long k)
    {
        lawn(x, x0, z0, k, 0.05);
        for (int dx = 0; dx < PLOT; dx++)
        {
            for (int dz = 0; dz < PLOT; dz++)
            {
                final int bx = x0 + dx;
                final int bz = z0 + dz;
                final double n = Brush.noise(k + 6, bx, 0, bz);
                if (n < 0.08)
                {
                    x.c.set(bx, x.g(bx, bz), bz, s(Blocks.PODZOL));
                }
                else if (n < 0.14)
                {
                    x.c.set(bx, x.g(bx, bz) + 1, bz, s(Blocks.FERN));
                }
            }
        }
        final int[][] at = {{4, 4}, {17, 6}, {7, 17}};
        for (int i = 0; i < at.length; i++)
        {
            final int tx = x0 + at[i][0];
            final int tz = z0 + at[i][1];
            if (i == 1)
            {
                Trees.poplar(x.c, tx, x.g(tx, tz), tz, k + i);
            }
            else
            {
                Trees.round(x.c, tx, x.g(tx, tz), tz, k + i, 4, 3.2, i == 0 ? Mats.FEUILLES_CHENE : Mats.FEUILLES_BOULEAU, s(i == 0 ? Blocks.OAK_LOG : Blocks.BIRCH_LOG));
            }
        }
        final int cx = x0 + 12;
        final int cz = z0 + 12;
        final int g = x.g(cx, cz);
        x.c.set(cx, g, cz, s(Blocks.COBBLESTONE));
        x.c.set(cx, g + 1, cz, s(Blocks.CAMPFIRE).setValue(BlockStateProperties.LIT, true));
        final BlockState across = s(Blocks.OAK_LOG).setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        final BlockState along = s(Blocks.OAK_LOG).setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        x.c.set(cx - 2, x.g(cx - 2, cz) + 1, cz, across);
        x.c.set(cx - 3, x.g(cx - 3, cz) + 1, cz, across);
        x.c.set(cx, x.g(cx, cz + 2) + 1, cz + 2, along);
        x.c.set(cx, x.g(cx, cz + 3) + 1, cz + 3, along);
        x.c.set(cx + 3, x.g(cx + 3, cz - 2) + 1, cz - 2, s(Blocks.BARREL));
        person(x, cx - 2, cz + 1, Direction.EAST, "ouvrier", "bosquet" + x0 + "_" + z0);
        person(x, cx + 1, cz + 2, Direction.WEST, "passante", "bosquet" + x0 + "_" + z0 + "b");
    }

    /** A wayside cross on three steps among flowers, with two benches and lanterns. */
    private static void shrine(final Ctx x, final int x0, final int z0, final long k)
    {
        lawn(x, x0, z0, k, 0.35);
        final int cx = x0 + 11;
        final int cz = z0 + 11;
        final int g = x.g(cx, cz);
        final int top = g + 3;
        for (int r = 3; r >= 1; r--)
        {
            for (int dx = -r; dx <= r; dx++)
            {
                for (int dz = -r; dz <= r; dz++)
                {
                    final int bx = cx + dx;
                    final int bz = cz + dz;
                    x.c.set(bx, x.g(bx, bz), bz, s(Blocks.STONE_BRICKS));
                    for (int y = x.g(bx, bz) + 1; y < g + 4 - r; y++)
                    {
                        x.c.set(bx, y, bz, s(Blocks.STONE_BRICKS));
                    }
                    x.c.set(bx, g + 4 - r, bz, s(Blocks.STONE_BRICK_SLAB));
                }
            }
        }
        for (int y = 1; y <= 5; y++)
        {
            x.c.set(cx, top + y, cz, s(Blocks.STONE_BRICK_WALL));
        }
        x.c.set(cx - 1, top + 4, cz, s(Blocks.STONE_BRICK_WALL));
        x.c.set(cx + 1, top + 4, cz, s(Blocks.STONE_BRICK_WALL));
        x.c.set(cx, top + 6, cz, s(Blocks.STONE_BRICK_WALL));
        for (final int[] p : new int[][] {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}})
        {
            final int bx = cx + p[0];
            final int bz = cz + p[1];
            final int pg = x.g(bx, bz);
            x.c.set(bx, pg + 1, bz, s(Blocks.COBBLESTONE_WALL));
            x.c.set(bx, pg + 2, bz, s(Blocks.COBBLESTONE_WALL));
            x.c.set(bx, pg + 3, bz, s(Blocks.LANTERN));
        }
        person(x, cx, cz + 5, Direction.NORTH, "passante", "croix" + x0 + "_" + z0);
    }

    // ---------------------------------------------------------------- between the scenes

    private static void plant(final Ctx x, final int bx, final int bz, final int i, final int j)
    {
        final Canvas c = x.c;
        final int g = x.g(bx, bz);
        final int d = x.dist[i][j];
        final long seed = x.seed;
        final double groves = CiteTerrain.noise(bx / 26.0 + 11, bz / 26.0 - 7);
        if (d >= 2 && Math.abs(CiteTerrain.noise(bx / 18.0 + 70, bz / 18.0 + 31)) < 0.04)
        {
            c.set(bx, g, bz, Brush.noise(seed, bx, g, bz) < 0.3 ? s(Blocks.COARSE_DIRT) : s(Blocks.DIRT_PATH));
            return;
        }
        c.set(bx, g, bz, s(Blocks.GRASS_BLOCK));
        final double n = Brush.noise(seed + 1, bx, g, bz);
        if (d >= 5 && groves > -0.2 && Brush.noise(seed + 2, bx, g, bz) < 0.012 && !nearTree(x.tree, i, j, 10))
        {
            x.tree[i][j] = true;
            final double kind = Brush.noise(seed + 3, bx, g, bz);
            if (kind < 0.4)
            {
                Trees.round(c, bx, g, bz, seed + bx * 3 + bz, 4, 3.0, Mats.FEUILLES_CHENE, s(Blocks.OAK_LOG));
            }
            else if (kind < 0.65)
            {
                Trees.poplar(c, bx, g, bz, seed + bx * 5 + bz);
            }
            else if (kind < 0.85)
            {
                Trees.blossom(c, bx, g, bz, seed + bx * 7 + bz);
            }
            else
            {
                Trees.round(c, bx, g, bz, seed + bx, 3, 2.7, Mats.FEUILLES_BOULEAU, s(Blocks.BIRCH_LOG));
            }
            return;
        }
        if (groves > 0.05 && n < 0.07)
        {
            c.setIfAir(bx, g + 1, bz, n < 0.02 ? s(Blocks.FERN) : s(Blocks.SWEET_BERRY_BUSH).setValue(SweetBerryBushBlock.AGE, 3));
            return;
        }
        if (n < 0.16)
        {
            tall(c, bx, g + 1, bz, seed + (bx / 6) * 3 + bz / 6, n / 0.16);
        }
        else if (n < 0.19)
        {
            c.setIfAir(bx, g + 1, bz, Mats.FEUILLES_AZALEE.get());
        }
        else if (n < 0.45)
        {
            c.setIfAir(bx, g + 1, bz, s(Blocks.SHORT_GRASS));
        }
    }

    private static boolean nearTree(final boolean[][] tree, final int i, final int j, final int r)
    {
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                final int nx = i + dx;
                final int nz = j + dz;
                if (nx >= 0 && nz >= 0 && nx < tree.length && nz < tree[0].length && tree[nx][nz])
                {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- inside, at the foot of the wall

    /**
     * The seven blocks of lawn between the stone and where the city's own greenery starts: low flowers only (the doors of the
     * wall stairs open here), now and then a lilac bush, and a bench and lantern on the long stretches.
     */
    private static void footOfTheWall(final Ctx x)
    {
        final CitePlan plan = x.plan;
        for (int bx = x.minX; bx <= x.maxX; bx++)
        {
            for (int bz = x.minZ; bz <= x.maxZ; bz++)
            {
                final double px = bx + 0.5;
                final double pz = bz + 0.5;
                if (!x.terrain.insideWalls(px, pz))
                {
                    continue;
                }
                final double wall = Geo.distToPolyline(plan.hexagon, true, px, pz);
                if (wall < 6 || wall >= 11 || !clearOfPlan(plan, px, pz, 2, 1.5, 9) || nearInnerWall(plan, px, pz) || nearCanal(plan, px, pz))
                {
                    continue;
                }
                final int g = x.g(bx, bz);
                x.c.set(bx, g, bz, s(Blocks.GRASS_BLOCK));
                final double n = Brush.noise(x.seed + 11, bx, g, bz);
                if (n < 0.34)
                {
                    tall(x.c, bx, g + 1, bz, x.seed + (bx / 7) * 5 + bz / 7, n / 0.34 * 0.6);
                }
                else if (n < 0.55)
                {
                    x.c.set(bx, g + 1, bz, s(Blocks.SHORT_GRASS));
                }
            }
        }
    }

    private static boolean nearInnerWall(final CitePlan plan, final double x, final double z)
    {
        for (final Line w : plan.innerWalls)
        {
            if (Geo.distToPolyline(w.points(), false, x, z) < 5)
            {
                return true;
            }
        }
        return false;
    }

    private static boolean nearCanal(final CitePlan plan, final double x, final double z)
    {
        for (final Line w : plan.canals)
        {
            if (Geo.distToPolyline(w.points(), false, x, z) < w.width() / 2 + 4)
            {
                return true;
            }
        }
        return false;
    }
}
