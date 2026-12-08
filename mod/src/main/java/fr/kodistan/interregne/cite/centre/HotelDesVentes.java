package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.sud.Portail;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.centre.Toiture.Aile;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.ArrayList;
import java.util.List;

/**
 * The Auction House (n° 9): a tall timber-framed market hall with a covered arcade of stalls along its front and a belfry
 * at one corner whose bell calls the sales. Inside, a raised podium where the auctioneer stands (the
 * {@code commissaire_priseur}), benches for the bidders (kit benches, players sit on them), side stalls and mannequins showing the lots, a gallery above. Behind,
 * a loading yard with crates and a cart.
 */
public final class HotelDesVentes implements CiteStructure
{
    public static final String ID = "hotel_des_ventes";

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("34x31", 34, 31, 21), new Sample("31x30", 31, 30, 22));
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
        // The hall's door on the gate's axis: a plot turned to face north puts the declared door one column off the middle,
        // and the porch only joins a gate and a door that line up
        final int gx = Portail.declared(site) ? Portail.declaredX(site) : -1;
        final int dm = gx >= 0 && Math.abs(gx + 1 - mid) <= 1 ? gx + 1 : mid;
        final Palette p = Palettes.COLOMBAGES.withPlaster(Palettes.CREPI_CREME).withShutter(Palettes.VOLET_VERT);

        final int x0 = 3;
        final int x1 = w - 4;
        final int zf = d - 11;
        final int zb = Math.max(3, zf - 14);
        final int zq = zf + 4;
        final int[] floorY = {yg, yg + 6, yg + 10};
        final int[] towerFloor = {yg, yg + 5, yg + 9, yg + 13};
        final int tx1 = x0 + 4;

        cour(c, site, w, d, yg, zb, zq, seed);

        Detail.coque(c, x0, zb, x1, zf, floorY, p, Timber.CROIX, seed, true, site::ground);
        Detail.coque(c, x0, zf, tx1, zq, towerFloor, p, Timber.POTEAUX, seed + 1, true, site::ground);
        final int px0 = mid - 5;
        final int px1 = mid + 4;
        Detail.coque(c, px0, zf, px1, zq, floorY, p, Timber.CHEVRONS, seed + 2, true, site::ground);

        // Roofs: the hall, the belfry's spire, dormers on the front slope; the arcade's lean-to is made by hand below
        final List<Aile> main = new ArrayList<>();
        final Aile hall = new Aile(x0, zb, x1, zf, RoofKind.PIGNON_X, yg + 10, 1, 1);
        main.add(hall);
        main.add(new Aile(x0, zf, tx1, zq, RoofKind.CROUPE, towerFloor[3], 1, 2));
        final Aile front = new Aile(px0, zf, px1, zq, RoofKind.PIGNON_Z, floorY[2], 1, 2);
        main.add(front);
        final List<Aile> roofs = new ArrayList<>(main);
        // A dormer kept three blocks from each gable, or its roof runs into the gable's rive on a narrower hall
        final int spread = Math.min(10, x1 - mid - 3);
        final int[] dormers = {mid - spread, mid + spread};
        final int dz = zf - 3;
        for (final int dx : dormers)
        {
            roofs.add(Toiture.lucarneAile(dx, dz, Direction.SOUTH, Toiture.hauteur(main, dx, dz), 1));
        }
        final Toiture.Result roof = Toiture.build(c, roofs, p.roof(), p.plaster());
        for (final int dx : dormers)
        {
            Toiture.lucarneMurs(c, main, dx, dz, Direction.SOUTH, p);
        }
        Toiture.pignon(c, hall, Direction.WEST, p);
        Toiture.pignon(c, hall, Direction.EAST, p);
        Toiture.pignon(c, front, Direction.SOUTH, p);
        arcade(c, tx1 + 1, px0 - 1, zf, zq, yg, p, seed);
        arcade(c, px1 + 1, x1, zf, zq, yg, p, seed + 1);

        belfry(c, x0, tx1, zf, zq, towerFloor, p, roof, seed);

        // Windows and doors
        final List<int[]> boxes = List.of(new int[] {x0, zb, x1, zf}, new int[] {x0, zf, tx1, zq}, new int[] {px0, zf, px1, zq});
        Detail.baiesAutour(boxes, boxes.get(0), c, new int[] {yg + 2, floorY[1] + 1}, new int[] {3, 2}, 2, p, true, 0.4, seed, u -> true, Direction.SOUTH);
        Detail.baiesAutour(boxes, boxes.get(1), c, new int[] {yg + 2, towerFloor[1] + 1}, new int[] {2, 2}, 1, p, true, 0.0, seed + 5, u -> true, Direction.SOUTH);
        Detail.baiesAutour(boxes, boxes.get(2), c, new int[] {yg + 2, floorY[1] + 1}, new int[] {3, 2}, 2, p, true, 0.4, seed + 9, u -> true, Direction.SOUTH);
        porte(c, dm, zq, yg, p);
        for (int x = dm - 2; x <= dm + 1; x++)
        {
            c.clear(x, yg + 1, zf, x, yg + 4, zf);
            c.set(x, yg + 5, zf, p.timber().axis(Direction.Axis.X));
        }
        Brush.door(c, x0 + 1, yg + 1, zq, Direction.SOUTH, p.door(), false);

        interieur(c, site, x0, x1, zb, zf, mid, floorY, p, seed);

        // Chimney and weather vane
        final int rz = (zb + zf) / 2;
        Brush.chimney(c, x1 - 3, zb + 2, floorY[2] + 1, roof.surface(x1 - 3, zb + 2) + 2, p);
        c.setIfAir(mid, roof.surface(mid, rz) + 1, rz, Detail.GIROUETTE.get());
        // Ivy on the stone of the hall, trees at the back
        Detail.lierre(c, x0, zb, x0, zf, Direction.WEST, yg + 1, yg + 5, seed, 0.6);
        Detail.lierre(c, x1, zb, x1, zf, Direction.EAST, yg + 1, yg + 5, seed + 1, 0.6);
        Detail.lierre(c, x0, zb, x1, zb, Direction.NORTH, yg + 1, yg + 5, seed + 2, 0.4);
        arriere(c, site, w, zb, yg, mid, seed);
        if (zb >= 5)
        {
            Detail.arbre(c, 5, yg + 1, 2, 5, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
            Detail.arbre(c, w - 6, yg + 1, 2, 5, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
        }
        // The plot's gate on its edge, where the logical plan declares the door (the building stands back behind its yard).
        // No fence: the yard stays open with its stalls. On the hall's axis, a roofed porch joins the gate to the hall's door,
        // or the gate stood alone in the yard like a stone box with a door, and nobody saw where the way in was
        if (gx >= 0)
        {
            Portail.gate(site, c, gx, 2, yg, p.door(), p.trim().get(), Palettes.PAVE.get(), null);
            if (gx == dm - 1)
            {
                porche(c, dm, zq, d - 1, yg, p);
            }
        }
    }

    /**
     * The covered way from the plot's gate (row zg) to the hall's door (row zq), two blocks wide between stone walls under a
     * low tiled roof, the hall's own door left an open archway so the gate is the only door. The roof stays under the shop
     * sign hung above the hall's door, which needs the cells around it empty.
     */
    private static void porche(final Canvas c, final int mid, final int zq, final int zg, final int yg, final Palette p)
    {
        c.clear(mid - 1, yg + 1, zq, mid, yg + 2, zq);
        final Mat stairs = p.roof().stairs();
        for (int z = zq + 1; z < zg; z++)
        {
            for (int x = mid - 1; x <= mid; x++)
            {
                c.set(x, yg, z, (x + z) % 2 == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
                c.clear(x, yg + 1, z, x, yg + 2, z);
                c.set(x, yg + 3, z, p.roof().full().get());
                c.roof(x, yg + 3, z);
                if (z > zq + 1)
                {
                    c.set(x, yg + 4, z, p.roof().slab().slab(false));
                    c.roof(x, yg + 4, z);
                }
            }
            for (final int x : new int[] {mid - 2, mid + 1})
            {
                c.set(x, yg + 1, z, p.trim().get());
                c.set(x, yg + 2, z, (z - zq) % 3 == 0 ? Blocks.GLASS_PANE.defaultBlockState() : p.trim().get());
                c.set(x, yg + 3, z, stairs.stairs(x < mid ? Direction.EAST : Direction.WEST, false));
                c.roof(x, yg + 3, z);
            }
        }
        for (int x = mid - 1; x <= mid; x++)
        {
            c.set(x, yg + 4, zg, p.roof().slab().slab(false));
            c.roof(x, yg + 4, zg);
        }
    }

    private static void cour(final Canvas c, final Site site, final int w, final int d, final int yg, final int zb, final int zq, final long seed)
    {
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < d; z++)
            {
                for (int y = Math.min(site.ground(x, z), yg - 1); y < yg; y++)
                {
                    c.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
                final double n = Brush.noise(seed + 3, x, yg, z);
                final boolean paved = z > zq - 1 || x < 2 || x > w - 3;
                c.set(x, yg, z, paved ? (n < 0.5 ? Palettes.PAVE.get() : n < 0.8 ? Detail.PAVE_B.get() : Detail.PAVE_PLACE.get()) : Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, yg + 1, z, x, yg + 5, z);
                if (!paved && z < zb - 1 && n < 0.2)
                {
                    c.set(x, yg + 1, z, Brush.flower(seed, x, yg, z));
                }
            }
        }
        final int ramp = Detail.descente(c, site, yg, seed);
        // Outdoor stalls in the front yard: striped awnings, crates, a stall every five blocks, leaving the way to the door free
        final int mid = w / 2;
        int index = 0;
        for (int x = 9; x < w - 5; x += 6)
        {
            if (Math.abs(x + 1 - mid) < 4 || x + 3 >= w - 2)
            {
                continue;
            }
            etalDehors(c, x, d - 5, yg, index++, seed);
        }
        for (int x = 0; x < w; x += 5)
        {
            if (Math.abs(x - mid) > 3 && ramp == 0)
            {
                c.set(x, yg + 1, d - 1, Detail.BORNE.get());
            }
        }
        Detail.lampadaire(c, mid - 5, yg + 1, zq + 2);
        Detail.lampadaire(c, mid + 4, yg + 1, zq + 2);
        for (final int bx : new int[] {mid - 8, mid + 7})
        {
            c.setIfAir(bx, yg + 1, zq + 2, Detail.BANC.facing(Direction.SOUTH));
        }
        // Side hedges
        for (int z = 1; z < zq; z++)
        {
            c.set(0, yg + 1, z, Palettes.HAIE.get());
            c.set(w - 1, yg + 1, z, Palettes.HAIE.get());
        }
    }

    /**
     * A little street stall: counter, awning on four posts, crates and a flower pot.
     */
    private static void etalDehors(final Canvas c, final int x, final int z, final int yg, final int index, final long seed)
    {
        final Mat awning = switch (index % 3)
        {
            case 0 -> Detail.AUVENT_ROUGE;
            case 1 -> Detail.AUVENT_BLEU;
            default -> Detail.AUVENT_VERT;
        };
        for (final int px : new int[] {x, x + 3})
        {
            for (final int pz : new int[] {z, z + 1})
            {
                for (int y = 1; y <= 3; y++)
                {
                    c.set(px, yg + y, pz, Blocks.SPRUCE_FENCE.defaultBlockState());
                }
            }
        }
        for (int ax = x; ax <= x + 3; ax++)
        {
            c.set(ax, yg + 4, z, awning.facing(Direction.NORTH));
            c.set(ax, yg + 4, z + 1, awning.facing(Direction.SOUTH));
        }
        for (int ax = x + 1; ax <= x + 2; ax++)
        {
            c.set(ax, yg + 1, z, Detail.ETAL.facing(Direction.SOUTH));
        }
        c.set(x + 1, yg + 1, z - 1, Brush.noise(seed, x, yg, z) < 0.5 ? Detail.CAISSE_POMMES.get() : Blocks.BARREL.defaultBlockState());
        c.set(x + 2, yg + 1, z + 1, Brush.pottedFlower(seed, x, yg, z));
        Brush.hangingLantern(c, x + 1, yg + 3, z);
    }

    /**
     * Arcade: a row of posts along the front, a beam, a lean-to roof of stairs climbing to the hall's wall, a stone floor.
     */
    private static void arcade(final Canvas c, final int xa, final int xb, final int zf, final int zq, final int yg, final Palette p, final long seed)
    {
        for (int x = xa; x <= xb; x++)
        {
            for (int z = zf + 1; z <= zq; z++)
            {
                c.set(x, yg, z, (x + z) % 2 == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        final Mat stairs = p.roof().stairs();
        for (int x = xa; x <= xb; x++)
        {
            for (int z = zf + 1; z <= zq + 1; z++)
            {
                final int y = yg + 5 + (zq + 1 - z) * 1 + 0;
                c.set(x, y, z, stairs.stairs(Direction.NORTH, false));
                c.roof(x, y, z);
                if (c.isAir(x, y - 1, z) && y - 1 > yg + 5)
                {
                    c.set(x, y - 1, z, stairs.stairs(Direction.SOUTH, true));
                }
            }
            c.set(x, yg + 5, zq, p.timber().axis(Direction.Axis.X));
        }
        for (int x = xa; x <= xb; x += 4)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x, y, zq, p.timber().axis(Direction.Axis.Y));
            }
            // Brackets
            c.set(x, yg + 4, zq - 1, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.TOP));
        }
        for (int y = yg + 1; y <= yg + 4; y++)
        {
            c.set(xb, y, zq, p.timber().axis(Direction.Axis.Y));
        }
        // Stalls under the arcade: counters along the hall's wall, flowers in tubs at the posts
        for (int x = xa + 2; x < xb - 2; x++)
        {
            if ((x - xa) % 5 < 3)
            {
                c.set(x, yg + 1, zf + 1, Detail.ETAL.facing(Direction.SOUTH));
                if ((x - xa) % 5 == 1)
                {
                    c.set(x, yg + 2, zf + 1, Brush.pottedFlower(seed, x, yg, zf));
                }
            }
        }
        for (int x = xa + 2; x <= xb; x += 4)
        {
            Brush.hangingLantern(c, x, yg + 4, zq);
        }
    }

    /**
     * A belfry on the corner: a ladder up, an open top storey with posts and rails, a bell, a steep pyramid roof.
     */
    private static void belfry(final Canvas c, final int tx0, final int tx1, final int tz0, final int tz1, final int[] f, final Palette p, final Toiture.Result roof,
      final long seed)
    {
        final int cx = (tx0 + tx1) / 2;
        final int cz = (tz0 + tz1) / 2;
        // Ladder on the inside of the front wall, a hole in each floor above it
        final int lz = tz1 - 1;
        for (int y = f[0] + 1; y <= f[2]; y++)
        {
            c.set(cx, y, lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        }
        c.clear(cx, f[1], lz, cx, f[1], lz);
        c.set(cx, f[1], lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        c.set(cx, f[2], lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        // The top storey opens between its corner posts
        for (int x = tx0 + 1; x <= tx1 - 1; x++)
        {
            for (final int z : new int[] {tz0, tz1})
            {
                if (z == tz0)
                {
                    continue;
                }
                c.clear(x, f[2] + 1, z, x, f[3] - 1, z);
                c.set(x, f[2] + 1, z, p.fence().get());
            }
        }
        for (int z = tz0 + 1; z <= tz1 - 1; z++)
        {
            for (final int x : new int[] {tx0, tx1})
            {
                c.clear(x, f[2] + 1, z, x, f[3] - 1, z);
                c.set(x, f[2] + 1, z, p.fence().get());
            }
        }
        c.clear(cx, f[3], cz, cx, f[3], cz);
        c.set(cx, f[3], cz, p.timber().axis(Direction.Axis.X));
        c.set(cx, f[3] - 1, cz, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING).setValue(BellBlock.FACING, Direction.NORTH));
        c.fill(tx0 + 1, f[3], tz0 + 1, tx1 - 1, f[3], tz1 - 1, p.timber().get());
        for (int x = tx0 + 1; x <= tx1 - 1; x++)
        {
            for (int z = tz0 + 1; z <= tz1 - 1; z++)
            {
                if (x != cx || z != cz)
                {
                    c.set(x, f[3], z, p.floor().get());
                }
            }
        }
        c.set(cx, f[3], cz, p.timber().axis(Direction.Axis.X));
        Brush.hangingLantern(c, cx, f[1] + 3, cz);
        c.set(cx, f[1] + 4, cz, p.floor().get());
        // The bell-ringer's room: a table, a stool, a bookcase, a rolled bed
        Detail.table(c, tx0 + 1, f[1] + 1, tz0 + 1, 2, Direction.SOUTH, true);
        Detail.tabouret(c, tx0 + 2, f[1] + 1, tz0 + 1);
        Detail.bibliotheque(c, tx1 - 1, f[1] + 1, tz0 + 1, 2);
        Detail.lit(c, tx1 - 1, f[1] + 1, tz0 + 2, Direction.SOUTH, Blocks.WHITE_BED);
    }

    /**
     * The double door of the hall behind the arcade, with a lantern each side.
     */
    private static void porte(final Canvas c, final int mid, final int zf, final int yg, final Palette p)
    {
        c.clear(mid - 1, yg + 1, zf, mid, yg + 3, zf);
        Brush.door(c, mid - 1, yg + 1, zf, Direction.SOUTH, p.door(), false);
        Brush.door(c, mid, yg + 1, zf, Direction.SOUTH, p.door(), true);
        for (int x = mid - 2; x <= mid + 1; x++)
        {
            c.set(x, yg + 3, zf, p.trim().get());
        }
        for (final int x : new int[] {mid - 2, mid + 1})
        {
            c.set(x, yg + 1, zf, p.trim().get());
            c.set(x, yg + 2, zf, p.trim().get());
        }
        Brush.wallLantern(c, mid - 3, yg + 2, zf, Direction.SOUTH, p);
        Brush.wallLantern(c, mid + 2, yg + 2, zf, Direction.SOUTH, p);
        Detail.accroche(c, mid - 4, yg + 4, zf, Direction.SOUTH, Detail.BANNIERE);
        Detail.accroche(c, mid + 3, yg + 4, zf, Direction.SOUTH, Detail.BANNIERE);
        Devanture.put(c, mid - 1, yg + 5, zf + 1, Direction.SOUTH, "hotel_des_ventes");
    }

    private static void interieur(final Canvas c, final Site site, final int x0, final int x1, final int zb, final int zf, final int mid, final int[] floorY,
      final Palette p, final long seed)
    {
        final int yg = floorY[0];
        // Floor: boards, with a red carpet down the middle
        for (int x = x0 + 1; x <= x1 - 1; x++)
        {
            for (int z = zb + 1; z <= zf - 1; z++)
            {
                c.set(x, yg, z, (x + z) % 4 == 0 ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        }
        // Void of the gallery
        final int vx0 = x0 + 4;
        final int vx1 = x1 - 4;
        final int vz1 = zf - 3;
        c.clear(vx0, floorY[1], zb + 1, vx1, floorY[1], vz1);
        for (int x = vx0 - 1; x <= vx1 + 1; x++)
        {
            c.set(x, floorY[1] + 1, vz1 + 1, p.fence().get());
        }
        for (int z = zb + 1; z <= vz1; z++)
        {
            c.set(vx0 - 1, floorY[1] + 1, z, p.fence().get());
            c.set(vx1 + 1, floorY[1] + 1, z, p.fence().get());
        }
        Brush.flight(c, x0 + 1, zf - 2, floorY[0], floorY[1], Direction.NORTH, Mat.of(Blocks.DARK_OAK_STAIRS));
        c.clear(x0 + 1, floorY[1] + 1, vz1 + 1, x0 + 1, floorY[1] + 1, vz1 + 1);
        for (final int lx : new int[] {mid - 8, mid, mid + 7})
        {
            Detail.lustre(c, lx, floorY[2], zb + 8, 4);
        }

        // Podium at the back: two steps up, a lectern, the auctioneer; banners behind
        final int py = yg + 1;
        c.fill(mid - 4, py, zb + 1, mid + 3, py, zb + 3, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        for (int x = mid - 4; x <= mid + 3; x++)
        {
            c.set(x, py, zb + 4, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        }
        c.set(mid - 1, py + 1, zb + 3, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.NORTH));
        c.set(mid, py + 1, zb + 3, Blocks.ANVIL.defaultBlockState().setValue(net.minecraft.world.level.block.AnvilBlock.FACING, Direction.NORTH));
        // The reception counter just inside the door, where the Empire buys and sells: the auctioneer stands behind it
        for (int x = mid - 9; x <= mid - 4; x++)
        {
            c.set(x, yg + 1, zf - 3, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,
              net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
            Detail.tabouret(c, x, yg + 1, zf - 2);
        }
        c.set(mid - 9, yg + 2, zf - 3, Detail.candle(3));
        c.set(mid - 4, yg + 2, zf - 3, Brush.pottedFlower(seed, mid, yg, zf));
        c.set(mid - 6, yg + 2, zf - 3, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.SOUTH));
        c.set(mid - 7, yg + 2, zf - 3, Blocks.GRINDSTONE.defaultBlockState());
        site.vendor(mid - 6, yg + 1, zf - 4, Direction.SOUTH, "commissaire_priseur");
        // Bidders in the aisle and at the podium's foot, a guard at the door
        Spots.figurant(site, mid - 3, yg + 1, zb + 10, Direction.NORTH, "bourgeois", "enchere-1");
        Spots.figurant(site, mid + 2, yg + 1, zb + 12, Direction.NORTH, "passante", "enchere-2");
        Spots.figurant(site, mid - 3, yg + 1, zb + 14, Direction.NORTH, "courtisan", "enchere-3");
        Spots.figurant(site, mid + 2, yg + 1, zb + 8, Direction.NORTH, "passant", "enchere-4");
        Spots.figurant(site, mid + 4, yg + 1, zf - 3, Direction.NORTH, "garde_imperial", "porte");
        for (final int bx : new int[] {mid - 3, mid + 2})
        {
            Detail.accroche(c, bx, yg + 4, zb, Direction.SOUTH, Detail.BANNIERE);
        }
        Detail.accroche(c, mid - 1, yg + 5, zb, Direction.SOUTH, Detail.ENSEIGNE_SAC);
        Detail.tapis(c, mid - 2, zb + 5, mid + 1, zf - 1, yg + 1, Blocks.RED_CARPET);
        // Benches facing the podium
        for (int z = zb + 7; z <= zf - 7; z += 2)
        {
            for (int x = mid - 8; x <= mid + 7; x++)
            {
                if (x >= mid - 3 && x <= mid + 2)
                {
                    continue;
                }
                Detail.chaise(c, x, yg + 1, z, Direction.NORTH);
            }
        }
        // Side walls: stalls of lots, mannequins, crates
        for (int z = zb + 2; z <= zf - 4; z += 3)
        {
            c.set(x0 + 1, yg + 1, z, Detail.ETAL.facing(Direction.EAST));
            c.set(x0 + 1, yg + 1, z + 1, Detail.ETAL.facing(Direction.EAST));
            c.set(x0 + 1, yg + 2, z, Brush.pottedFlower(seed, x0, yg, z));
            c.set(x1 - 1, yg + 1, z, Detail.MANNEQUIN.facing(Direction.WEST));
            c.set(x1 - 1, yg + 1, z + 1, Detail.CAISSE_POMMES.get());
            Brush.hangingLantern(c, x0 + 1, floorY[1] - 1, z);
        }
        // Gallery: a reading corner and cases
        for (int z = zb + 2; z <= zf - 5; z += 3)
        {
            Detail.bibliotheque(c, x1 - 1, floorY[1] + 1, z, 2);
            Detail.table(c, x0 + 1, floorY[1] + 1, z, 2, Direction.SOUTH, true);
            Detail.chaise(c, x0 + 2, floorY[1] + 1, z, Direction.WEST);
        }
        Detail.tapis(c, x0 + 1, zf - 2, x1 - 1, zf - 1, floorY[1] + 1, Blocks.BROWN_CARPET);
        // Loft above the hall: bales and crates of lots yet to be sold
        for (int x = x0 + 2; x <= x1 - 2; x += 2)
        {
            c.set(x, floorY[2] + 1, zb + 2, x % 4 == 0 ? Blocks.HAY_BLOCK.defaultBlockState() : Blocks.BARREL.defaultBlockState());
        }
    }

    /**
     * Back yard: a loading bay with crates, a cart, barrels, a pile of hay and a tree.
     */
    private static void arriere(final Canvas c, final Site site, final int w, final int zb, final int yg, final int mid, final long seed)
    {
        for (int x = 4; x < w - 4; x += 3)
        {
            if (Brush.noise(seed, x, yg, 1) < 0.6)
            {
                c.set(x, yg + 1, 1, Blocks.BARREL.defaultBlockState());
                if (Brush.noise(seed, x, yg, 2) < 0.5)
                {
                    c.set(x, yg + 2, 1, Detail.CAISSE_POMMES.get());
                }
            }
        }
        // A hay cart: two wheels of trapdoors, a bed of planks, hay
        final int cx = mid - 6;
        final int cz = Math.max(2, zb - 3);
        if (cz + 2 < zb)
        {
            c.fill(cx, yg + 2, cz, cx + 3, yg + 2, cz + 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
            c.fill(cx, yg + 3, cz, cx + 3, yg + 3, cz, Blocks.SPRUCE_FENCE.defaultBlockState());
            c.fill(cx, yg + 3, cz + 1, cx + 3, yg + 3, cz + 1, Blocks.HAY_BLOCK.defaultBlockState());
            for (final int wx : new int[] {cx + 1, cx + 3})
            {
                c.set(wx, yg + 1, cz, Blocks.SPRUCE_FENCE.defaultBlockState());
                c.set(wx, yg + 1, cz + 1, Blocks.SPRUCE_FENCE.defaultBlockState());
            }
            c.set(cx - 1, yg + 2, cz, Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        site.animal(cx + 6, yg + 1, cz + 1, "minecraft:chicken", "poule-0");
        site.animal(cx + 7, yg + 1, cz, "minecraft:chicken", "poule-1");
    }
}
