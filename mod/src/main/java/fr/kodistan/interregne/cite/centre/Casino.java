package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.centre.Toiture.Aile;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.ArrayList;
import java.util.List;

/**
 * The casino (n° 24): a chic hall of white plaster and dark timbers under slate, two round corner towers with conical
 * roofs, a gabled entrance pavilion with a striped marquee, a red carpet to the street. Inside, a gaming floor under
 * chandeliers (felt tables, a roulette, slot machines: decor only, the games are another work site's), a cashier's cage
 * with its counters, the croupier at the big table, a VIP gallery above. The counters are markers for the "pnj" layer
 * ({@link #COMPTOIR}).
 */
public final class Casino implements CiteStructure
{
    public static final String ID = "casino";

    /**
     * The block the cashier's counters are: the games' work site registers it, until then the layer only logs it.
     */
    public static final String COMPTOIR = "interregne:guichet_imperial";

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("36x31", 36, 31, 41), new Sample("33x30", 33, 30, 42));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final int w = site.width();
        final int d = site.depth();
        final int yg = site.y();
        final long seed = site.seed();
        final int mid = w / 2;
        final Palette p = Palettes.PIERRE_NOBLE.withShutter(Palettes.VOLET_ROUGE).withTimber(Palettes.COLOMBAGE).withDoor(Palettes.PORTE_SOMBRE);

        final int x0 = 5;
        final int x1 = w - 6;
        final int zf = d - 9;
        final int zb = zf - 15;
        final int zq = zf + 4;
        final int px0 = mid - 5;
        final int px1 = mid + 4;
        final int[] floorY = {yg, yg + 7, yg + 11};
        final int[] pavilionFloor = {yg, yg + 7, yg + 11};
        final int[] towerFloor = {yg, yg + 7, yg + 11, yg + 15};

        cour(c, site, w, d, yg, mid, zq, px0, px1, seed);

        Detail.coque(c, x0, zb, x1, zf, floorY, p, Timber.CROIX, seed, true, site::ground);
        Detail.coque(c, px0, zf, px1, zq, pavilionFloor, p, Timber.CHEVRONS, seed + 1, true, site::ground);

        final List<Aile> main = new ArrayList<>();
        final Aile hall = new Aile(x0, zb, x1, zf, RoofKind.PIGNON_X, floorY[2], 1, 1);
        final Aile front = new Aile(px0, zf, px1, zq, RoofKind.PIGNON_Z, pavilionFloor[2], 1, 2);
        main.add(hall);
        main.add(front);
        final Toiture.Result roof = Toiture.build(c, main, p.roof(), p.plaster());
        Toiture.pignon(c, hall, Direction.WEST, p);
        Toiture.pignon(c, hall, Direction.EAST, p);
        Toiture.pignon(c, front, Direction.SOUTH, p);

        final List<int[]> boxes = List.of(new int[] {x0, zb, x1, zf}, new int[] {px0, zf, px1, zq});
        Detail.baiesAutour(boxes, boxes.get(0), c, new int[] {yg + 2, floorY[1] + 1}, new int[] {4, 2}, 2, p, true, 0.4, seed, u -> u < 5 || u > x1 - x0 - 5, Direction.SOUTH);
        Detail.baiesAutour(boxes, boxes.get(1), c, new int[] {yg + 2, floorY[1] + 1}, new int[] {3, 2}, 2, p, true, 0.3, seed + 3, u -> true, Direction.SOUTH);
        facade(c, px0, px1, zq, mid, yg, floorY, p, seed);
        Detail.accroche(c, x0 + 7, yg + 5, zf, Direction.SOUTH, Detail.BANNIERE);
        Detail.accroche(c, x1 - 7, yg + 5, zf, Direction.SOUTH, Detail.BANNIERE);
        // Round towers on the front corners of the hall
        final double r = 3.6;
        for (final int tx : new int[] {x0, x1})
        {
            Detail.tourRonde(c, tx, zf, r, towerFloor, p, seed + tx, site::ground);
            Toiture.cone(c, tx, zf, r, towerFloor[3], 2.0, Palettes.ARDOISE);
        }

        Brush.chimney(c, x0 + 3, zb + 3, floorY[2] + 1, roof.surface(x0 + 3, zb + 3) + 2, p);
        c.setIfAir(mid, roof.surface(mid, (zb + zf) / 2) + 1, (zb + zf) / 2, Detail.GIROUETTE.get());

        galerie(c, x0, x1, zb, zf, mid, floorY, p, seed);
        salle(c, site, x0, x1, zb, zf, mid, floorY, p, seed);
        Detail.lierre(c, x0, zb, x0, zf, Direction.WEST, yg + 1, yg + 5, seed, 0.5);
        Detail.lierre(c, x1, zb, x1, zf, Direction.EAST, yg + 1, yg + 5, seed + 1, 0.5);
        Detail.lierre(c, x0, zb, x1, zb, Direction.NORTH, yg + 1, yg + 6, seed + 2, 0.4);
        Detail.arbre(c, 2, yg + 1, zb + 6, 5, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
        Detail.arbre(c, w - 3, yg + 1, zb + 6, 5, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
        arriere(c, site, w, zb, yg, mid, seed);
    }

    private static int cour(final Canvas c, final Site site, final int w, final int d, final int yg, final int mid, final int zq, final int px0, final int px1,
      final long seed)
    {
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                for (int y = Math.min(site.ground(x, z), yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                final double n = Brush.noise(seed + 5, x, yg, z);
                final boolean paved = z > zq - 1 || x < 3 || x > w - 4;
                c.set(x, yg, z, paved ? ((x + z) % 2 == 0 ? Detail.PAVE_PLACE.get() : n < 0.5 ? Palettes.PAVE.get() : Detail.PAVE_B.get()) : Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, yg + 1, z, x, yg + 6, z);
            }
        }
        final int ramp = Detail.descente(c, site, yg, seed);
        // Red carpet to the street, with posts and lanterns at both sides, and flowerbeds in the corners
        for (int z = zq + 1; z < d - ramp; z++)
        {
            // Flush with the paving: a carpet's thin edge would stop the checks' walker, and the strip reads the same from afar
            c.set(mid - 1, yg, z, Blocks.RED_WOOL.defaultBlockState());
            c.set(mid, yg, z, Blocks.RED_WOOL.defaultBlockState());
            c.set(mid - 2, yg, z, Blocks.GOLD_BLOCK.defaultBlockState());
            c.set(mid + 1, yg, z, Blocks.GOLD_BLOCK.defaultBlockState());
            if ((z - zq) % 3 == 1)
            {
                Detail.lampadaire(c, mid - 3, yg + 1, z);
                Detail.lampadaire(c, mid + 2, yg + 1, z);
            }
        }
        for (final int sx : new int[] {px0 - 6, px1 + 2})
        {
            if (zq + 4 < d - 1)
            {
                Detail.parterre(c, sx, zq + 2, sx + 3, Math.min(zq + 4, d - 2), yg + 1, seed + sx);
            }
        }
        // Topiary: tall hedge cones either side of the entrance
        for (final int tx : new int[] {px0 - 1, px1 + 1})
        {
            for (int y = 1; y <= 4; y++)
            {
                c.set(tx, yg + y, zq + 1, y == 1 ? Blocks.COMPOSTER.defaultBlockState() : Palettes.HAIE.get());
            }
        }
        for (int x = 1; x < w; x += 4)
        {
            if (Math.abs(x - mid) > 4 && ramp == 0)
            {
                c.set(x, yg + 1, d - 1, Detail.BORNE.get());
            }
        }
        return ramp;
    }

    /**
     * The entrance: a grand double door under a stone arch, a striped marquee, the sign of the dice, columns, banners, lanterns.
     */
    private static void facade(final Canvas c, final int px0, final int px1, final int zq, final int mid, final int yg, final int[] floorY, final Palette p, final long seed)
    {
        final Direction out = Direction.SOUTH;
        c.clear(mid - 1, yg + 1, zq, mid, yg + 4, zq);
        Brush.door(c, mid - 1, yg + 1, zq, out, p.door(), false);
        Brush.door(c, mid, yg + 1, zq, out, p.door(), true);
        for (int x = mid - 2; x <= mid + 1; x++)
        {
            c.set(x, yg + 3, zq, p.trim().get());
            c.set(x, yg + 4, zq, Blocks.GOLD_BLOCK.defaultBlockState());
        }
        for (final int x : new int[] {mid - 2, mid + 1})
        {
            c.set(x, yg + 1, zq, p.trim().get());
            c.set(x, yg + 2, zq, p.trim().get());
        }
        // Columns with gold capitals, joined by the marquee
        for (final int cx : new int[] {mid - 4, mid + 3})
        {
            for (int y = yg + 1; y <= yg + 5; y++)
            {
                c.set(cx, y, zq + 2, y == yg + 5 ? Blocks.GOLD_BLOCK.defaultBlockState() : y == yg + 1 ? p.trim().get() : Blocks.QUARTZ_PILLAR.defaultBlockState());
            }
        }
        for (int x = mid - 4; x <= mid + 3; x++)
        {
            for (int z = zq + 1; z <= zq + 2; z++)
            {
                c.set(x, yg + 6, z, (x + z) % 2 == 0 ? Detail.AUVENT_ROUGE.facing(Direction.SOUTH) : Blocks.WHITE_WOOL.defaultBlockState());
            }
        }
        Brush.hangingLantern(c, mid - 1, yg + 5, zq + 2);
        c.set(mid - 1, yg + 6, zq + 2, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        Brush.hangingLantern(c, mid, yg + 5, zq + 2);
        // Sign of the dice above the marquee, banners on the pavilion, a balcony on the first floor
        Detail.accroche(c, mid - 1, yg + 8, zq, out, Detail.ENSEIGNE_DE);
        Detail.accroche(c, mid, yg + 8, zq, out, Detail.ENSEIGNE_DE);
        Detail.accroche(c, mid - 4, yg + 3, zq, out, Detail.BANNIERE);
        Detail.accroche(c, mid + 3, yg + 3, zq, out, Detail.BANNIERE);
    }

    /**
     * The gaming floor: felt tables with chairs, a roulette under the biggest chandelier with the croupier, rows of slot
     * machines along the east wall, the cashier's cage at the back, a bar, chandeliers; a grand stair up to the gallery.
     */
    private static void salle(final Canvas c, final Site site, final int x0, final int x1, final int zb, final int zf, final int mid, final int[] floorY, final Palette p,
      final long seed)
    {
        final int yg = floorY[0];
        // Checkered floor of black and white stone, a red carpet through the middle, a gold ring round the roulette
        for (int x = x0 + 1; x <= x1 - 1; x++)
        {
            for (int z = zb + 1; z <= zf - 1; z++)
            {
                c.set(x, yg, z, (x + z) % 2 == 0 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blocks.QUARTZ_BLOCK.defaultBlockState());
            }
        }
        final int zr = (zb + zf) / 2;
        Detail.tapis(c, mid - 1, zr + 3, mid, zf - 1, yg + 1, Blocks.RED_CARPET);
        // Roulette: a round table, a wheel in the middle, the croupier behind
        for (int x = mid - 2; x <= mid + 1; x++)
        {
            for (int z = zr - 1; z <= zr + 1; z++)
            {
                final boolean corner = (x == mid - 2 || x == mid + 1) && (z == zr - 1 || z == zr + 1);
                if (corner)
                {
                    continue;
                }
                c.set(x, yg + 1, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                c.set(x, yg + 2, z, (x + z) % 2 == 0 ? Blocks.RED_CARPET.defaultBlockState() : Blocks.BLACK_CARPET.defaultBlockState());
            }
        }
        c.set(mid, yg + 2, zr, Blocks.CAULDRON.defaultBlockState());
        c.set(mid - 1, yg + 2, zr, Blocks.GREEN_CARPET.defaultBlockState());
        site.vendor(mid, yg + 1, zr - 2, Direction.SOUTH, "croupier");
        for (int x = mid - 1; x <= mid; x++)
        {
            c.set(x, yg + 1, zr + 2, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        }
        Detail.lustre(c, mid, floorY[2], zr, 4);
        // Felt tables each side, with four chairs around
        final int[][] tables = {{x0 + 5, zr - 4}, {x0 + 5, zr + 3}, {x1 - 9, zr - 4}, {x1 - 9, zr + 3}};
        for (final int[] t : tables)
        {
            for (int tx = t[0]; tx <= t[0] + 2; tx++)
            {
                c.set(tx, yg + 1, t[1], Blocks.DARK_OAK_PLANKS.defaultBlockState());
                c.set(tx, yg + 2, t[1], Blocks.GREEN_CARPET.defaultBlockState());
                c.set(tx, yg + 1, t[1] + 1, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                c.set(tx, yg + 2, t[1] + 1, Blocks.GREEN_CARPET.defaultBlockState());
                Detail.chaise(c, tx, yg + 1, t[1] - 1, Direction.SOUTH);
                Detail.chaise(c, tx, yg + 1, t[1] + 2, Direction.NORTH);
            }
            c.set(t[0] + 1, yg + 3, t[1], Detail.candle(2));
            Detail.lustre(c, t[0] + 1, floorY[2], t[1] + 1, 4);
        }
        // Slot machines along the back wall: a dispenser face, a glowing lamp above
        for (int x = x0 + 4; x <= x1 - 4; x += 2)
        {
            if ((x >= mid - 6 && x <= mid + 5) || x < x0 + 9 || x > x1 - 9)
            {
                continue;
            }
            c.set(x, yg + 1, zb + 1, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.SOUTH));
            c.set(x, yg + 2, zb + 1, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true));
            c.set(x, yg + 3, zb + 1, Blocks.GOLD_BLOCK.defaultBlockState());
            Detail.tabouret(c, x, yg + 1, zb + 2);
        }
        // The big prize in a glass case at the back left: a mannequin in rare armour, a gem, spotlights
        final int vx = x0 + 3;
        final int vz = zb + 1;
        for (int x = vx; x <= vx + 4; x++)
        {
            for (int z = vz; z <= vz + 4; z++)
            {
                final boolean edge = x == vx || x == vx + 4 || z == vz || z == vz + 4;
                c.set(x, yg + 1, z, edge ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.QUARTZ_BLOCK.defaultBlockState());
                if (edge)
                {
                    for (int y = yg + 2; y <= yg + 5; y++)
                    {
                        c.set(x, y, z, Blocks.GLASS.defaultBlockState());
                    }
                }
                c.set(x, yg + 6, z, edge ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.SEA_LANTERN.defaultBlockState());
            }
        }
        c.set(vx + 2, yg + 2, vz + 2, Blocks.QUARTZ_PILLAR.defaultBlockState());
        c.set(vx + 2, yg + 3, vz + 2, Detail.MANNEQUIN.facing(Direction.SOUTH));
        c.set(vx + 1, yg + 2, vz + 1, Detail.GEMME.get());
        c.set(vx + 3, yg + 2, vz + 1, Blocks.GOLD_BLOCK.defaultBlockState());
        c.set(vx + 3, yg + 2, vz + 3, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        c.set(vx + 1, yg + 2, vz + 3, Blocks.GOLD_BLOCK.defaultBlockState());
        // The wheel of fortune on the back wall, right: a disc of coloured wool round a golden hub
        final int wx = x1 - 6;
        final int wy = yg + 5;
        for (int dx = -3; dx <= 3; dx++)
        {
            for (int dy = -3; dy <= 3; dy++)
            {
                final double r = Math.hypot(dx, dy);
                if (r > 3.4)
                {
                    continue;
                }
                final int sector = (int) Math.floor((Math.atan2(dy, dx) + Math.PI) / (Math.PI / 4));
                c.set(wx + dx, wy + dy, zb + 1, r < 1.1 ? Blocks.GOLD_BLOCK.defaultBlockState() : r > 2.9 ? Blocks.DARK_OAK_PLANKS.defaultBlockState()
                                                : (sector % 2 == 0 ? Blocks.RED_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState()));
            }
        }
        c.set(wx, wy + 4, zb + 1, Blocks.GOLD_BLOCK.defaultBlockState());
        // The cashier's cage in the back middle: bars, two counters, a safe of gold
        for (int x = mid - 5; x <= mid + 4; x++)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x, y, zb + 4, y == yg + 1 ? Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,
                  net.minecraft.world.level.block.state.properties.SlabType.DOUBLE) : Blocks.IRON_BARS.defaultBlockState());
            }
            c.set(x, yg + 5, zb + 4, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        for (final int x : new int[] {mid - 5, mid - 1, mid + 4})
        {
            for (int y = yg + 1; y <= yg + 5; y++)
            {
                c.set(x, y, zb + 4, p.timber().axis(Direction.Axis.Y));
            }
        }
        site.counter(mid - 3, yg + 1, zb + 4, Direction.SOUTH, COMPTOIR);
        site.counter(mid + 2, yg + 1, zb + 4, Direction.SOUTH, COMPTOIR);
        c.clear(mid - 3, yg + 2, zb + 4, mid - 3, yg + 3, zb + 4);
        c.clear(mid + 2, yg + 2, zb + 4, mid + 2, yg + 3, zb + 4);
        for (int x = mid - 4; x <= mid + 3; x += 2)
        {
            c.set(x, yg + 1, zb + 1, Blocks.GOLD_BLOCK.defaultBlockState());
            c.set(x, yg + 2, zb + 1, x % 4 == 0 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING,
              Direction.SOUTH));
        }
        Detail.tapis(c, mid - 4, zb + 2, mid + 3, zb + 3, yg + 1, Blocks.RED_CARPET);
        // The bar, east side: a counter with stools, shelves of bottles
        for (int z = zr + 6; z <= zf - 2; z++)
        {
            c.set(x1 - 3, yg + 1, z, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,
              net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
            Detail.tabouret(c, x1 - 4, yg + 1, z);
            c.set(x1 - 1, yg + 1, z, z % 2 == 0 ? Blocks.BARREL.defaultBlockState() : Detail.TONNEAU_COUCHE.facing(Direction.WEST));
            c.set(x1 - 1, yg + 2, z, Blocks.BOOKSHELF.defaultBlockState());
        }
        // Banners and a gilded balustrade on the stair; the grand stair on the west wall
        Brush.flight(c, x0 + 1, zf - 2, yg, floorY[1], Direction.NORTH, Mat.of(Blocks.POLISHED_BLACKSTONE_STAIRS));
        for (int z = zr - 4; z <= zf - 3; z += 4)
        {
            Detail.accroche(c, x0, yg + 4, z, Direction.EAST, Detail.BANNIERE);
        }
        c.setIfAir(x1 - 1, yg + 1, zr - 1, Blocks.POTTED_FLOWERING_AZALEA.defaultBlockState());
    }

    /**
     * The VIP gallery above the hall: a void in the floor with a railing, sofas, small tables, a reading corner, a bust of gold.
     */
    private static void galerie(final Canvas c, final int x0, final int x1, final int zb, final int zf, final int mid, final int[] floorY, final Palette p, final long seed)
    {
        final int y = floorY[1];
        final int vx0 = x0 + 5;
        final int vx1 = x1 - 5;
        final int vz0 = zb + 5;
        final int vz1 = zf - 4;
        c.clear(vx0, y, vz0, vx1, y, vz1);
        for (int x = vx0 - 1; x <= vx1 + 1; x++)
        {
            c.set(x, y + 1, vz0 - 1, p.fence().get());
            c.set(x, y + 1, vz1 + 1, p.fence().get());
        }
        for (int z = vz0; z <= vz1; z++)
        {
            c.set(vx0 - 1, y + 1, z, p.fence().get());
            c.set(vx1 + 1, y + 1, z, p.fence().get());
        }
        // Sofas along the outer walls, a table in front of each
        for (int x = x0 + 3; x <= x1 - 8; x += 6)
        {
            for (int k = 0; k < 3; k++)
            {
                c.setIfAir(x + k, y + 1, zb + 1, Blocks.RED_WOOL.defaultBlockState());
                c.setIfAir(x + k, y + 1, zb + 2, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
            }
            Detail.table(c, x, y + 1, zb + 3, 3, Direction.EAST, true);
        }
        for (int z = vz0; z <= vz1 - 1; z += 3)
        {
            Detail.bibliotheque(c, x1 - 1, y + 1, z, 2);
            c.setIfAir(x0 + 1, y + 1, z, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
            c.setIfAir(x0 + 2, y + 1, z, Blocks.DARK_OAK_SLAB.defaultBlockState());
        }
        Detail.tapis(c, vx0 - 3, zb + 1, vx1 + 3, zb + 3, y + 1, Blocks.PURPLE_CARPET);
        Detail.lustre(c, mid, floorY[2], zb + 3, 2);
        c.setIfAir(mid, y + 1, vz1 + 2, Detail.GEMME.get());
        // Attic: stacked chests of prizes
        for (int x = x0 + 3; x <= x1 - 3; x += 3)
        {
            c.setIfAir(x, floorY[2] + 1, zb + 2, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        }
    }

    /**
     * The back: a service door, crates, a lantern, a sleepy cat.
     */
    private static void arriere(final Canvas c, final Site site, final int w, final int zb, final int yg, final int mid, final long seed)
    {
        final int z = Math.max(1, zb - 2);
        Brush.door(c, mid + 6, yg + 1, zb, Direction.NORTH, Palettes.PORTE_SOMBRE, false);
        for (int x = mid - 8; x <= mid + 8; x += 2)
        {
            if (Brush.noise(seed, x, yg, z) < 0.5 && Math.abs(x - mid - 6) > 1)
            {
                c.set(x, yg + 1, z, Brush.noise(seed, x, yg, 7) < 0.5 ? Blocks.BARREL.defaultBlockState() : Detail.CAISSE_POMMES.get());
            }
        }
        for (int x = 3; x < w - 3; x += 2)
        {
            c.set(x, yg + 1, 0, Palettes.HAIE.get());
        }
        site.animal(mid - 10, yg + 1, z, "minecraft:cat", "chat-0");
    }
}
