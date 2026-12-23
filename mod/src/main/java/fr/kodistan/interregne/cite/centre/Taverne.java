package fr.kodistan.interregne.cite.centre;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Brush.Timber;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.centre.Toiture.Aile;
import fr.kodistan.interregne.cite.kit.FoyerBlock;
import fr.kodistan.interregne.cite.decor.Mats;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;

import java.util.ArrayList;
import java.util.List;

/**
 * The tavern-inn (n° 15, concept 4): four storeys of warm plaster and dark timbers under brown shingles, a cross-gabled front
 * wing, a kitchen wing behind, a big chimney on the end wall whose smoke rises day and night. A giant barrel lying on its
 * side is the porch: one walks in through its open end, four blocks by four, to the door at its back; the giant mug,
 * foam and all, hangs from a full timber gallows at the corner of the front wing. Inside, a lively common room (bar and
 * barrels with the innkeeper behind, tables, a fireplace, chandeliers), the kitchen, and three floors of guest rooms along
 * a corridor, each with a real bed. Outside, a terrace with tables, a string of lanterns, and a small kitchen garden.
 */
public final class Taverne implements CiteStructure
{
    public static final String ID = "taverne";

    private static final String TONNEAU = "tonneau_geant";
    private static final String CHOPE   = "chope_geante";

    /** The barrel's open end, four by four: the opening the sign stands over. */
    @Override
    public Baie baie()
    {
        return new Baie(4, 4);
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("28x26", 28, 26, 31), new Sample("30x27", 30, 27, 32));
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
        final Palette p = Palettes.COLOMBAGES.withPlaster(Palettes.CREPI_OCRE).withShutter(Palettes.VOLET_ROUGE).withDoor(Palettes.PORTE)
          .withRoof(Palettes.TUILE_BRUNE);
        // The door's two leaves on either side of the plot's middle, the barrel and the front wing centred on them
        final int ax = (w - 1) / 2;

        final int x0 = 3;
        final int x1 = w - 4;
        final int zf = d - 8;
        final int zb = zf - 14;
        final int zq = zf + 2;
        final int px0 = ax - 4;
        final int px1 = ax + 5;
        final int bx0 = mid - 5;
        final int bx1 = mid + 5;
        final int bz0 = Math.max(1, zb - 4);
        final int[] floorY = {yg, yg + 5, yg + 9, yg + 13, yg + 17};
        final int[] frontFloor = {yg, yg + 5, yg + 9, yg + 13};
        final int[] backFloor = {yg, yg + 5, yg + 9};

        final int ramp = cour(c, site, w, d, yg, x0, x1, zf, zq, mid, seed);

        Detail.coque(c, bx0, bz0, bx1, zb, backFloor, p, Timber.CHEVRONS, seed + 2, true, site::ground);
        Detail.coque(c, x0, zb, x1, zf, floorY, p, Timber.CROIX, seed, true, site::ground);
        Detail.coque(c, px0, zf, px1, zq, frontFloor, p, Timber.CHEVRONS, seed + 1, true, site::ground);

        // Roofs
        final List<Aile> main = new ArrayList<>();
        final Aile inn = new Aile(x0, zb, x1, zf, RoofKind.PIGNON_X, floorY[4], 1, 1);
        final Aile front = new Aile(px0, zf, px1, zq, RoofKind.PIGNON_Z, frontFloor[3], 1, 2);
        final Aile back = new Aile(bx0, bz0, bx1, zb, RoofKind.PIGNON_Z, backFloor[2], 1, 1);
        main.add(inn);
        main.add(front);
        main.add(back);
        final List<Aile> roofs = new ArrayList<>(main);
        final int[] dormers = {x0 + 3, x1 - 3};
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
        Toiture.pignon(c, inn, Direction.WEST, p);
        Toiture.pignon(c, inn, Direction.EAST, p);
        Toiture.pignon(c, front, Direction.SOUTH, p);
        Toiture.pignon(c, back, Direction.NORTH, p);

        // Windows
        final List<int[]> boxes = List.of(new int[] {x0, zb, x1, zf}, new int[] {px0, zf, px1, zq}, new int[] {bx0, bz0, bx1, zb});
        Detail.baiesAutour(boxes, boxes.get(0), c, new int[] {yg + 2, floorY[1] + 1, floorY[2] + 1, floorY[3] + 1}, new int[] {2, 2, 2, 2}, 2, p, true, 0.6, seed, Detail.NONE,
          Direction.SOUTH);
        // No first-floor windows on the front wing: the barrel rises across them
        Detail.baiesAutour(boxes, boxes.get(1), c, new int[] {yg + 2, floorY[2] + 1, floorY[3] + 1}, new int[] {2, 2, 2}, 1, p, true, 0.5, seed + 3,
          u -> u > 1 && u < 8, Direction.SOUTH);
        Detail.baiesAutour(boxes, boxes.get(2), c, new int[] {yg + 2, floorY[1] + 1}, new int[] {2, 2}, 1, p, true, 0.3, seed + 4, Detail.NONE, Direction.WEST);
        facade(c, px1, zf, zq, ax, yg, p);

        interieur(c, site, x0, x1, zb, zf, mid, floorY, p, seed);
        cuisine(c, site, bx0, bx1, bz0, zb, yg, mid, seed);
        chambres(c, x0, x1, zb, zf, ax, floorY, p, seed);

        // Ivy on the stone
        Detail.lierre(c, x0, zb, x0, zf, Direction.WEST, yg + 1, yg + 5, seed, 0.6);
        Detail.lierre(c, x0, zb, x1, zb, Direction.NORTH, yg + 1, yg + 5, seed + 1, 0.4);
        Detail.lierre(c, bx0, bz0, bx0, zb, Direction.WEST, yg + 1, yg + 8, seed + 2, 0.7);
        Detail.lierre(c, bx0, bz0, bx1, bz0, Direction.NORTH, yg + 1, yg + 8, seed + 3, 0.6);
        // The big chimney on the east gable and one on the kitchen
        cheminee(c, x1, (zb + zf) / 2, yg, floorY[4], roof, p);
        Brush.chimney(c, bx1 - 1, bz0 + 1, backFloor[2] + 1, roof.surface(bx1 - 1, bz0 + 1) + 2, p);
        c.setIfAir(mid, roof.surface(mid, (zb + zf) / 2) + 1, (zb + zf) / 2, Detail.GIROUETTE.get());
        terrasse(c, w, d, ramp, zf, zq, yg, x0, mid, px1, seed);
        chope(c, px1, zq, ax, yg);
    }

    private static int cour(final Canvas c, final Site site, final int w, final int d, final int yg, final int x0, final int x1, final int zf, final int zq, final int mid,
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
                final boolean front = z > zf || x < 2 || x > w - 3;
                c.set(x, yg, z, front ? (n < 0.45 ? Palettes.PAVE.get() : n < 0.75 ? Detail.PAVE_B.get() : Blocks.DIRT_PATH.defaultBlockState()) : Blocks.GRASS_BLOCK.defaultBlockState());
                c.clear(x, yg + 1, z, x, yg + 5, z);
            }
        }
        return Detail.descente(c, site, yg, seed);
    }

    /**
     * The entrance: the giant barrel lying on its side against the front wing, its open end on the street; through it, the
     * double door at its back, in a frame; the board of the sign standing on the barrel over its open end; a street lantern
     * either side; and the arch from the vestibule into the common room.
     */
    private static void facade(final Canvas c, final int px1, final int zf, final int zq, final int ax, final int yg, final Palette p)
    {
        final Direction out = Direction.SOUTH;
        Geant.put(c, TONNEAU, ax, yg - 1, zq, out);
        // The passage through the barrel (its hollow), and the door at its back in a frame of the façade
        c.clear(ax - 1, yg + 1, zq + 1, ax + 2, yg + 4, zq + 5);
        for (int x = ax - 1; x <= ax + 2; x++)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x, y, zq, p.trim().get());
            }
        }
        c.clear(ax, yg + 1, zq, ax + 1, yg + 2, zq);
        Brush.doubleDoor(c, ax, yg + 1, zq, out, p.door());
        // The sign on a board standing on the barrel's top, over its open end
        c.set(ax, yg + 7, zq + 4, Palettes.PLANCHER.get());
        c.set(ax, yg + 8, zq + 4, Palettes.PLANCHER.get());
        Devanture.put(c, ax, yg + 8, zq + 5, out, "taverne");
        // The lit PUB sign on the front wing's wall, above the barrel and the board so that neither hides it from the street
        Geant.put(c, "enseigne_pub", ax, yg + 10, zq + 1, out);
        Detail.lampadaire(c, ax - 5, yg + 1, zq + 4);
        Detail.lampadaire(c, ax + 6, yg + 1, zq + 4);
        // Arch from the vestibule into the common room
        for (int x = ax - 1; x <= ax + 2; x++)
        {
            c.clear(x, yg + 1, zf, x, yg + 4, zf);
            c.set(x, yg + 5, zf, p.timber().axis(Direction.Axis.X));
        }
    }

    /**
     * The giant mug hung at the corner of the front wing from a full timber gallows: a beam out of the wing's corner, then
     * one toward the street, the mug's top right under its end.
     */
    private static void chope(final Canvas c, final int px1, final int zq, final int ax, final int yg)
    {
        final int cx = ax + 8;
        final int cz = zq + 3;
        final int y = yg + 12;
        for (int x = px1; x <= cx; x++)
        {
            c.set(x, y, zq, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
        }
        for (int z = zq + 1; z <= cz; z++)
        {
            c.set(cx, y, z, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.Z));
        }
        // A brace under the beam, against the wing's corner
        c.set(px1 + 1, y - 1, zq, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, Direction.WEST)
          .setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
        Geant.put(c, CHOPE, cx, y - 1, cz, Direction.SOUTH);
    }

    private static void terrasse(final Canvas c, final int w, final int d, final int ramp, final int zf, final int zq, final int yg, final int x0, final int mid,
      final int px1, final long seed)
    {
        // Tables with their chairs, one cluster each side of the front wing (those on the east under the mug)
        final int[][] spots = {{x0 + 1, zf + 3}, {x0 + 1, zf + 6}, {px1 + 3, zf + 3}, {px1 + 3, zf + 6}};
        for (final int[] s : spots)
        {
            final int tx = s[0];
            final int tz = s[1];
            if (tx + 2 >= w - 1 || tz + 1 > d - 1 - ramp)
            {
                continue;
            }
            Detail.table(c, tx, yg + 1, tz, 2, Direction.EAST, true);
            Detail.chaise(c, tx, yg + 1, tz - 1, Direction.SOUTH);
            Detail.chaise(c, tx + 1, yg + 1, tz - 1, Direction.SOUTH);
            Detail.chaise(c, tx, yg + 1, tz + 1, Direction.NORTH);
            Detail.chaise(c, tx + 1, yg + 1, tz + 1, Direction.NORTH);
        }
        // A string of lanterns across the west terrace, between two posts (the east one is the mug's)
        final int pe = mid - 6;
        for (final int px : new int[] {x0, pe})
        {
            for (int y = 1; y <= 5; y++)
            {
                c.setIfAir(px, yg + y, zq + 2, Blocks.DARK_OAK_FENCE.defaultBlockState());
            }
        }
        for (int x = x0 + 1; x < pe; x++)
        {
            c.setIfAir(x, yg + 5, zq + 2, Blocks.CHAIN.defaultBlockState().setValue(net.minecraft.world.level.block.ChainBlock.AXIS, Direction.Axis.X));
            if ((x - x0) % 3 == 0)
            {
                Brush.hangingLantern(c, x, yg + 4, zq + 2);
            }
        }
    }

    /**
     * The chimney breast on the east end: a tall stone stack that seats the fireplace, tapering above the roof.
     */
    private static void cheminee(final Canvas c, final int x1, final int zm, final int yg, final int yTop, final Toiture.Result roof, final Palette p)
    {
        for (int y = yg + 1; y <= yTop; y++)
        {
            for (int z = zm - 1; z <= zm + 1; z++)
            {
                c.set(x1 + 1, y, z, p.base().get());
            }
        }
        final int top = Math.max(roof.surface(x1, zm), yTop) + 3;
        for (int y = yTop + 1; y <= top; y++)
        {
            c.set(x1 + 1, y, zm, p.chimney().get());
        }
        c.set(x1 + 1, top + 1, zm, Detail.foyer(FoyerBlock.Effet.FUMEE));
    }

    /**
     * Ground floor: the common room.
     */
    private static void interieur(final Canvas c, final Site site, final int x0, final int x1, final int zb, final int zf, final int mid, final int[] floorY,
      final Palette p, final long seed)
    {
        final int yg = floorY[0];
        final int zm = (zb + zf) / 2;
        for (int x = x0 + 1; x <= x1 - 1; x++)
        {
            for (int z = zb + 1; z <= zf - 1; z++)
            {
                c.set(x, yg, z, (x + z) % 3 == 0 ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        }
        // Fireplace on the east wall
        for (int z = zm - 1; z <= zm + 1; z++)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x1 - 1, y, z, p.base().get());
                c.set(x1, y, z, p.base().get());
            }
            c.set(x1 - 2, yg + 1, z, p.base().get());
        }
        c.set(x1 - 1, yg + 1, zm, Blocks.AIR.defaultBlockState());
        c.set(x1 - 1, yg + 2, zm, Blocks.AIR.defaultBlockState());
        c.set(x1 - 1, yg + 1, zm, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true).setValue(CampfireBlock.SIGNAL_FIRE, false));
        c.set(x1 - 2, yg + 2, zm - 1, Blocks.LANTERN.defaultBlockState());
        // Two benches with their backs to the hearth (kit benches: players sit on them)
        c.set(x1 - 3, yg + 1, zm - 1, Detail.BANC.facing(Direction.WEST));
        c.set(x1 - 3, yg + 1, zm + 1, Detail.BANC.facing(Direction.WEST));
        // The bar: counter with stools, shelf of barrels behind, the innkeeper
        final int bx0 = mid - 6;
        final int bx1 = mid + 3;
        final int bz = zb + 3;
        for (int x = bx0; x <= bx1; x++)
        {
            c.set(x, yg + 1, bz, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,
              net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
            c.set(x, yg + 2, bz, Blocks.DARK_OAK_PRESSURE_PLATE.defaultBlockState());
            Detail.tabouret(c, x, yg + 1, bz + 1);
            c.set(x, yg + 1, zb + 1, x % 2 == 0 ? Detail.TONNEAU_COUCHE.facing(Direction.SOUTH) : Blocks.BARREL.defaultBlockState());
            if (x % 2 == 0)
            {
                c.set(x, yg + 2, zb + 1, Blocks.BARREL.defaultBlockState());
            }
        }
        for (int x = bx0; x <= bx1; x += 3)
        {
            c.set(x, yg + 2, bz, Detail.candle(2));
            c.set(x, yg + (x % 2 == 0 ? 3 : 2), zb + 1, Brush.pottedFlower(seed, x, yg, zb));
            Brush.hangingLantern(c, x, floorY[1] - 1, bz + 1);
        }
        site.vendor(mid - 2, yg + 1, zb + 2, Direction.SOUTH, "aubergiste");
        // The minstrel by the hearth, drinkers at the bar
        Spots.figurant(site, x1 - 5, yg + 1, zm, Direction.WEST, "menestrel", "foyer");
        Spots.figurant(site, bx0 + 1, yg + 1, bz + 3, Direction.NORTH, "ouvrier", "comptoir-1");
        Spots.figurant(site, bx1 - 2, yg + 1, bz + 3, Direction.NORTH, "passant", "comptoir-2");
        // Tables and chairs, left clear a path from the door to the bar and the fireplace its hearth
        for (final int z : new int[] {zb + 7, zb + 11})
        {
            for (int x = x0 + 4; x <= x1 - 5; x += 4)
            {
                if (x + 1 >= mid - 1 && x <= mid)
                {
                    continue;
                }
                Detail.table(c, x, yg + 1, z, 2, Direction.EAST, true);
                Detail.chaise(c, x, yg + 1, z - 1, Direction.SOUTH);
                Detail.chaise(c, x + 1, yg + 1, z - 1, Direction.SOUTH);
                Detail.chaise(c, x, yg + 1, z + 1, Direction.NORTH);
                Detail.chaise(c, x + 1, yg + 1, z + 1, Direction.NORTH);
            }
        }
        // A little stage in the front corner: planks, a jukebox, note blocks, a stool for the bard
        c.fill(x0 + 1, yg + 1, zf - 4, x0 + 3, yg + 1, zf - 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
        c.set(x0 + 1, yg + 2, zf - 3, Blocks.JUKEBOX.defaultBlockState());
        c.set(x0 + 1, yg + 2, zf - 2, Blocks.NOTE_BLOCK.defaultBlockState());
        c.set(x0 + 1, yg + 2, zf - 1, Blocks.NOTE_BLOCK.defaultBlockState());
        Detail.tabouret(c, x0 + 3, yg + 2, zf - 2);
        Brush.hangingLantern(c, x0 + 2, floorY[1] - 1, zf - 3);
        Detail.accroche(c, x0, yg + 3, zf - 2, Direction.EAST, Detail.CIBLE);
        // Chandeliers, and a long table by the west wall under the stairs
        Detail.lustre(c, mid - 2, floorY[1], zm + 2, 2);
        Detail.lustre(c, mid + 5, floorY[1], zm + 3, 2);
        Detail.lustre(c, x0 + 9, floorY[1], zm + 3, 2);
        Detail.tapis(c, mid - 1, zm - 1, mid, zf - 1, yg + 1, Blocks.RED_CARPET);
        // Stairs up, west end
        final Mat stairs = Mat.of(Blocks.SPRUCE_STAIRS);
        Brush.flight(c, x0 + 1, zb + 2, floorY[0], floorY[1], Direction.SOUTH, stairs);
        // Banners and a dartboard-like target on the walls
        // (under a ceiling four rows up the cloth banner has no room: the big 2 × 3 one, else the small)
        for (final int bx : new int[] {x0 + 6, x1 - 6})
        {
            if (!Mats.grandeBanniere(c, bx, yg + 3, zf - 1, Direction.NORTH))
            {
                Detail.accroche(c, bx, yg + 3, zf, Direction.NORTH, Detail.BANNIERE);
            }
        }
    }

    /**
     * The kitchen wing: a hearth, a cauldron, a smoker, a table with a cutting board and food, hams and herbs hung from the ceiling.
     */
    private static void cuisine(final Canvas c, final Site site, final int bx0, final int bx1, final int bz0, final int zb, final int yg, final int mid, final long seed)
    {
        for (int x = bx0 + 1; x <= bx1 - 1; x++)
        {
            for (int z = bz0 + 1; z <= zb - 1; z++)
            {
                c.set(x, yg, z, Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        // Arch from the common room (the back wall of the inn)
        for (int x = bx1 - 3; x <= bx1 - 2; x++)
        {
            c.clear(x, yg + 1, zb, x, yg + 3, zb);
        }
        for (int x = bx1 - 3; x <= bx1 - 2; x++)
        {
            c.set(x, yg + 4, zb, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        final int z = bz0 + 1;
        c.set(bx0 + 2, yg + 1, z, Blocks.SMOKER.defaultBlockState().setValue(net.minecraft.world.level.block.SmokerBlock.FACING, Direction.SOUTH));
        c.set(bx0 + 3, yg + 1, z, Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.SOUTH));
        c.set(bx0 + 4, yg + 1, z, Blocks.CAULDRON.defaultBlockState());
        c.set(bx0 + 5, yg + 1, z, Blocks.BARREL.defaultBlockState());
        c.set(bx0 + 6, yg + 1, z, Blocks.CRAFTING_TABLE.defaultBlockState());
        for (int x = bx0 + 2; x <= bx0 + 8; x += 2)
        {
            c.set(x, yg + 4, z + 1, Blocks.CHAIN.defaultBlockState());
            c.set(x, yg + 3, z + 1, Blocks.HAY_BLOCK.defaultBlockState());
        }
        Detail.table(c, bx0 + 3, yg + 1, zb - 2, 4, Direction.EAST, true);
        Detail.chaise(c, bx0 + 3, yg + 1, zb - 3, Direction.SOUTH);
        Detail.chaise(c, bx0 + 5, yg + 1, zb - 3, Direction.SOUTH);
        c.set(bx0 + 4, yg + 2, zb - 2, Blocks.CAKE.defaultBlockState());
        c.set(bx0 + 6, yg + 2, zb - 2, Blocks.FLOWER_POT.defaultBlockState());
        Brush.hangingLantern(c, bx0 + 5, yg + 4, zb - 3);
        c.set(bx0 + 5, yg + 5, zb - 3, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        // The back door into the garden
        Brush.door(c, bx0 + 8, yg + 1, bz0, Direction.NORTH, Palettes.PORTE, false);
        // Kitchen garden behind: herb beds, pumpkins, a beehive, a hen
        for (int x = bx0; x <= bx1; x += 1)
        {
            if (bz0 >= 1 && x % 3 != 0)
            {
                c.setIfAir(x, yg + 1, 0, Brush.noise(seed, x, yg, 0) < 0.4 ? Blocks.PUMPKIN.defaultBlockState() : Blocks.SWEET_BERRY_BUSH.defaultBlockState());
            }
        }
        site.animal(bx1 + 2, yg + 1, 1, "minecraft:chicken", "poule-0");
        site.animal(bx0 - 2, yg + 1, 1, "minecraft:cat", "chat-0");
    }

    /**
     * The guest floors: a corridor along the inn, rooms either side with their door, a real bed, a chest and a lantern; the
     * stair of the common room goes on to the top floor.
     */
    private static void chambres(final Canvas c, final int x0, final int x1, final int zb, final int zf, final int ax, final int[] floorY, final Palette p,
      final long seed)
    {
        final int storeys = floorY.length - 1;
        final Mat stairs = Mat.of(Blocks.SPRUCE_STAIRS);
        final int cz0 = zb + 7;
        final int cz1 = zb + 8;
        final Block[] beds = {Blocks.RED_BED, Blocks.BLUE_BED, Blocks.GREEN_BED, Blocks.YELLOW_BED, Blocks.WHITE_BED, Blocks.ORANGE_BED};
        for (int i = 1; i < storeys; i++)
        {
            final int y = floorY[i];
            // Stairs to the next floor: up north from the landing, then back down south on the other side, so a landing never sits over a hole
            if (i == 1)
            {
                Brush.flight(c, x0 + 3, zb + 6, floorY[1], floorY[2], Direction.NORTH, stairs);
            }
            else if (i == 2)
            {
                Brush.flight(c, x0 + 1, zb + 3, floorY[2], floorY[3], Direction.SOUTH, stairs);
            }
            // Partitions along the corridor, with doors
            for (int x = x0 + 5; x <= x1 - 1; x++)
            {
                c.fill(x, y + 1, zb + 6, x, y + 3, zb + 6, Blocks.SPRUCE_PLANKS.defaultBlockState());
                c.fill(x, y + 1, zb + 9, x, y + 3, zb + 9, Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
            int room = 0;
            for (int rx = x0 + 6; rx + 3 <= x1 - 1; rx += 5)
            {
                final int rxe = rx + 3;
                // Walls between rooms
                if (rxe + 1 <= x1 - 1)
                {
                    c.fill(rxe + 1, y + 1, zb + 1, rxe + 1, y + 3, zb + 6, Blocks.SPRUCE_PLANKS.defaultBlockState());
                    c.fill(rxe + 1, y + 1, zb + 10, rxe + 1, y + 3, zf - 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
                }
                // Doors onto the corridor, back rooms and front rooms
                Brush.door(c, rx + 1, y + 1, zb + 6, Direction.NORTH, p.door(), false);
                Brush.door(c, rx + 2, y + 1, zb + 9, Direction.SOUTH, p.door(), true);
                // Back room: bed head to the back wall, chest, a lantern
                Detail.lit(c, rx, y + 1, zb + 3, Direction.NORTH, beds[(room + i) % beds.length]);
                c.set(rxe, y + 1, zb + 1, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
                c.set(rxe, y + 1, zb + 4, Blocks.DARK_OAK_SLAB.defaultBlockState());
                c.set(rxe, y + 2, zb + 4, Detail.candle(1));
                Brush.hangingLantern(c, rx + 1, y + 3, zb + 2);
                c.set(rx + 1, y + 4, zb + 2, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                // Front room, shallower: a bed along the wall, a barrel
                Detail.lit(c, rx, y + 1, zb + 10, Direction.SOUTH, beds[(room + i + 3) % beds.length]);
                c.set(rxe, y + 1, zf - 1, Blocks.BARREL.defaultBlockState());
                c.set(rxe, y + 1, zb + 11, Brush.pottedFlower(seed, rx, y, zb));
                room++;
            }
            // The wing above the entrance is a suite: an arch from the first front room, a bed, a table
            if (i <= 3)
            {
                c.clear(x0 + 7, y + 1, zf, x0 + 8, y + 3, zf);
                // The front wing is one room deep: a bed along it, a chair, a chest
                Detail.lit(c, ax + 2, y + 1, zf + 1, Direction.EAST, beds[(i + 2) % beds.length]);
                Detail.chaise(c, ax, y + 1, zf + 1, Direction.SOUTH);
                c.set(ax + 4, y + 1, zf + 1, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.WEST));
            }
            // Corridor: a carpet and lanterns
            Detail.tapis(c, x0 + 5, cz0, x1 - 1, cz1, y + 1, Blocks.RED_CARPET);
            for (int x = x0 + 7; x <= x1 - 2; x += 5)
            {
                Brush.hangingLantern(c, x, floorY[i + 1] - 1, cz0);
            }
        }
        // Attic: bales and barrels under the roof, a single lantern
        final int ya = floorY[storeys] + 1;
        for (int x = x0 + 2; x <= x1 - 2; x += 3)
        {
            c.setIfAir(x, ya, zb + 2, x % 2 == 0 ? Blocks.HAY_BLOCK.defaultBlockState() : Blocks.BARREL.defaultBlockState());
        }
    }
}
