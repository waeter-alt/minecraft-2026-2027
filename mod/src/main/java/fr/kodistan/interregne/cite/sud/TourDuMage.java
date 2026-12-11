package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.kit.FoyerBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.inDisk;
import static fr.kodistan.interregne.cite.sud.Bati.onRing;
import static fr.kodistan.interregne.cite.sud.Bati.outward;
import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The mage's tower (n° 18, shop of the magic classes, concept 8): a violet round tower about 45 high in three drums,
 * the last one set off-centre so the tower seems to twist, each drum with a gallery all around, under a mage's hat: a wide
 * brim and a pointed violet cone with a gilded weathervane. Three crystals float round the last drum in enchantment
 * glyphs; a giant golden star and a glowing rune crown the pointed door, which faces the path. Ground floor: the shop (the mage behind a
 * counter, bolts of cloth, robe mannequins, floating books over a round rug); then the tailor's workshop, the library
 * with its enchanting tables, and the observatory under the stars. Tailor's-fantasy mood: cloth, wood, violet light.
 * <p>
 * Plot frame: 20 × 20, the tower on the cell (10, 10), its door toward +z.
 */
public final class TourDuMage implements CiteStructure
{
    public static final String ID = "sud_tour_mage";

    private static final int CX = 10;
    private static final int CZ = 10;
    /** Centre of the last drum, one block off the others' axis (concept 8: drums slightly shifted). */
    private static final int CXC = CX + 1;

    // Radii of the wall rings (the cells on the ring are the wall; the inside is the disk within r - 1)
    private static final double RA = 8.5;
    private static final double RB = 7.5;
    private static final double RC = 6.5;
    private static final double GALLERY_B = 9.3;
    private static final double GALLERY_C = 8.4;
    private static final double BRIM = 9.2;

    @Override
    public Baie baie()
    {
        // The pointed bay of 4 × 6: fixed leaves round a wicket of two leaves
        return new Baie(4, 6);
    }

    @Override
    public int clearHeight()
    {
        return 60;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("tour", 20, 20, 18));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(CX, CZ);
        final int f1 = yg + 8;
        final int f2 = yg + 16;
        final int f3 = yg + 24;
        final int f4 = yg + 31;
        final Palette p = Palettes.PIERRE_NOBLE.withRoof(Palettes.TUILE_VIOLETTE);
        final Mat violet = Mat.kit("crepi_violet", Blocks.PURPLE_TERRACOTTA);
        final Mat beam = Mat.of(Blocks.STRIPPED_DARK_OAK_WOOD);
        final Mat floorPlank = Mat.of(Blocks.DARK_OAK_PLANKS);

        // Forecourt: the plot's own paving, a step ring round the foot
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (site.inside(x, z) && inDisk(x, z, CX, CZ, GALLERY_B))
                {
                    final double n = Brush.noise(seed, x, yg, z);
                    c.set(x, yg, z, onRing(x, z, CX, CZ, 9.3) ? Bati.PAVE_PLACE.get() : n < 0.5 ? Bati.PAVE_A.get() : Bati.PAVE_B.get());
                    c.clear(x, yg + 1, z, x, yg + 3, z);
                }
            }
        }

        // Walls of the three stages
        wallRing(c, CX, CZ, RA, yg + 1, f2, violet, p, beam, seed, true);
        wallRing(c, CX, CZ, RB, f2 + 1, f3, violet, p, beam, seed + 1, false);
        wallRing(c, CXC, CZ, RC, f3 + 1, f4, violet, p, beam, seed + 2, false);

        // Floors: the shop's paving, then planks; the galleries are the floors of stage B and C, wider than the wall below
        fillDisk(c, CX, RA - 1, yg, Bati.PAVE_PLACE.get());
        fillDisk(c, CX, RA - 1, f1, floorPlank.get());
        fillDisk(c, CX, GALLERY_B, f2, floorPlank.get());
        fillDisk(c, CX, GALLERY_C, f3, floorPlank.get());
        fillDisk(c, CXC, RC - 1, f4, floorPlank.get());
        // Beams ringing each floor, inside and out
        ringOf(c, CX, RA - 1.5, f1, beam.get());
        ringOf(c, CX, RA, f2, beam.get());
        ringOf(c, CX, RB, f3, beam.get());
        ringOf(c, CXC, RC, f4, beam.get());
        corbels(c, RA, GALLERY_B, f2 - 1);
        corbels(c, RB, GALLERY_C, f3 - 1);
        railing(c, GALLERY_B, f2 + 1);
        railing(c, GALLERY_C, f3 + 1);

        // The mage's hat: a wide brim of violet tiles round the top of the last drum, then the pointed cone, about 15 high with its spire (a steeper slope leaves the courses unjoined)
        brim(c, f4);
        final int top = Brush.cone(c, CXC, CZ, RC, f4 + 1, 1.8, Palettes.TUILE_VIOLETTE);
        // The spire: the cone leaves its last tile loose when the slope is steep, so it is tied down by a short king post
        for (int y = top - 4; y <= top - 1; y++)
        {
            c.set(CXC, y, CZ, Palettes.TUILE_VIOLETTE.full().get());
        }
        c.set(CXC, top, CZ, st(Blocks.GOLD_BLOCK));
        c.set(CXC, top + 1, CZ, Bati.GIROUETTE.get());
        dormers(c, f4 + 1);
        crystals(c, site, f3);

        interiorShop(c, site, yg, f1);
        interiorTailor(c, f1, f2, seed);
        interiorLibrary(c, f2, f3, seed);
        interiorObservatory(c, f3, f4, seed);
        stairs(c, yg, f1, f2, f3);

        windows(c, yg, f1, f2, f3, f4, p);
        entrance(c, site, p, yg, seed);
        outside(c, yg, f2, f3, seed);
    }

    /** The hat's brim: a ring of tile slabs on the top of the last drum, out over its gallery, within the plot. */
    private static void brim(final Canvas c, final int y)
    {
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (inDisk(x, z, CXC, CZ, BRIM) && inDisk(x, z, CX, CZ, 9.4) && !inDisk(x, z, CXC, CZ, RC))
                {
                    c.set(x, y, z, Palettes.TUILE_VIOLETTE.slab().slab(false));
                }
            }
        }
    }

    /**
     * Three crystals floating round the last drum, under the brim and clear of the gallery's railing, each wrapped in
     * enchantment glyphs (concept 8). They float on purpose: the checks exempt {@code cristal_flottant} by name.
     */
    private static void crystals(final Canvas c, final Site site, final int f3)
    {
        final Mat crystal = Mat.kit("cristal_flottant", Blocks.AMETHYST_CLUSTER);
        final double[][] at = {{200, 3}, {335, 5}, {55, 4}};
        for (final double[] a : at)
        {
            final int[] cell = Bati.polar(CX, CZ, a[0], 9.0);
            if (!site.inside(cell[0], cell[1]) || inDisk(cell[0], cell[1], CX, CZ, GALLERY_C))
            {
                continue;
            }
            final int y = f3 + (int) a[1];
            c.set(cell[0], y, cell[1], crystal.get());
            foyer(c, cell[0], y + 1, cell[1], FoyerBlock.Effet.ENCHANTEMENT);
        }
    }

    /** An invisible source of particles ({@code foyer_effets}), nothing where the kit is absent. */
    private static void foyer(final Canvas c, final int x, final int y, final int z, final FoyerBlock.Effet effet)
    {
        final BlockState s = Mat.kit(FoyerBlock.ID, Blocks.AIR).get();
        c.set(x, y, z, s.getBlock() instanceof FoyerBlock ? s.setValue(FoyerBlock.EFFET, effet) : s);
    }

    /** A round wall of ring radius r from y0 to y1: stone foot (stage A), plaster, ribs and beam rings. */
    private static void wallRing(final Canvas c, final int cx, final int cz, final double r, final int y0, final int y1, final Mat plaster, final Palette p, final Mat beam,
      final long seed, final boolean stoneFoot)
    {
        final int ribs = 16;
        final int mid = (y0 + y1) / 2;
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (!onRing(x, z, cx, cz, r))
                {
                    continue;
                }
                final double angle = Math.atan2(z - cz, x - cx);
                final double slot = (angle + Math.PI) / (2 * Math.PI) * ribs;
                final boolean rib = Math.abs(slot - Math.round(slot)) * (2 * Math.PI * r / ribs) < 0.62;
                for (int y = y0; y <= y1; y++)
                {
                    final BlockState s;
                    if (stoneFoot && y <= y0 + 2)
                    {
                        s = Brush.noise(seed, x, y, z) < 0.25 ? p.baseAlt().get() : p.base().get();
                    }
                    else if (y == y1 || y == mid && !stoneFoot)
                    {
                        s = beam.get();
                    }
                    else if (rib)
                    {
                        s = beam.get();
                    }
                    else
                    {
                        s = plaster.get();
                    }
                    c.set(x, y, z, s);
                }
            }
        }
    }

    private static void fillDisk(final Canvas c, final int cx, final double r, final int y, final BlockState s)
    {
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (inDisk(x, z, cx, CZ, r))
                {
                    c.set(x, y, z, s);
                }
            }
        }
    }

    private static void ringOf(final Canvas c, final int cx, final double r, final int y, final BlockState s)
    {
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (onRing(x, z, cx, CZ, r))
                {
                    c.set(x, y, z, s);
                }
            }
        }
    }

    /** Upside-down stairs under the gallery's overhang, their backs against the wall. */
    private static void corbels(final Canvas c, final double rWall, final double rGallery, final int y)
    {
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (inDisk(x, z, CX, CZ, rGallery) && !inDisk(x, z, CX, CZ, rWall))
                {
                    c.set(x, y, z, Bati.stairs(Blocks.DARK_OAK_STAIRS, outward(x, z, CX, CZ).getOpposite(), true));
                }
            }
        }
    }

    /** A railing along the gallery's rim: dark fences, a violet lantern here and there. */
    private static void railing(final Canvas c, final double rGallery, final int y)
    {
        int n = 0;
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (onRing(x, z, CX, CZ, rGallery))
                {
                    c.set(x, y, z, st(Blocks.DARK_OAK_FENCE));
                    if ((x * 7 + z * 3) % 11 == 0 && (n++ & 1) == 0)
                    {
                        c.set(x, y + 1, z, Bati.lantern(Blocks.SOUL_LANTERN, false));
                    }
                }
            }
        }
    }

    /** Four little windows in the cone's skin, so the attic looks out. */
    private static void dormers(final Canvas c, final int yBase)
    {
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            for (int k = 3; k <= 8; k++)
            {
                final int x = CXC + d.getStepX() * k;
                final int z = CZ + d.getStepZ() * k;
                for (int y = yBase; y < yBase + 8; y++)
                {
                    if (!c.get(x, y, z).isAir() && c.get(x, y + 1, z).isAir() && k == 5)
                    {
                        c.set(x, y, z, st(Blocks.PURPLE_STAINED_GLASS));
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- Ground floor: the shop

    private static void interiorShop(final Canvas c, final Site site, final int yg, final int f1)
    {
        final int y = yg + 1;
        // Round rug: three rings of carpet, a floating book on a lectern at its heart
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (z < 12 || !inDisk(x, z, CX, CZ + 3, 3.6))
                {
                    continue;
                }
                final double d = Math.hypot(x - CX, z - (CZ + 3));
                c.set(x, y, z, st(d < 1.2 ? Blocks.WHITE_CARPET : d < 2.4 ? Blocks.MAGENTA_CARPET : Blocks.PURPLE_CARPET));
            }
        }
        // The counter across the middle, the mage behind it
        for (int x = 6; x <= 14; x++)
        {
            c.set(x, y, 11, Bati.slab(Blocks.DARK_OAK_SLAB, false));
            c.set(x, y + 1, 11, x % 2 == 0 ? st(Blocks.PURPLE_CARPET) : st(Blocks.MAGENTA_CARPET));
            c.set(x, y, 12, Bati.stairs(Blocks.DARK_OAK_STAIRS, Direction.NORTH, false));
        }
        c.set(6, y + 1, 11, Bati.candle(Blocks.PURPLE_CANDLE, 3));
        c.set(14, y + 1, 11, Bati.candle(Blocks.PURPLE_CANDLE, 3));
        Bati.kit(c, 9, y + 1, 11, Direction.SOUTH, "livre_flottant", Blocks.CHISELED_BOOKSHELF);
        Bati.kit(c, 11, y + 1, 11, Direction.SOUTH, "livre_flottant", Blocks.CHISELED_BOOKSHELF);
        c.set(10, y + 1, 11, st(Blocks.AMETHYST_CLUSTER));
        site.vendor(CX, y, 10, Direction.SOUTH, "mage");
        Spots.figurant(site, CX, y, 13, Direction.NORTH, "courtisan", "client-1");
        site.animal(CX + 3, y + 2, 11, "minecraft:cat", "chat");
        // The mage's stool and the back shelves: bolts of cloth in every colour, between the stairs and the counter
        c.set(7, y, 9, st(Blocks.CAULDRON));
        c.set(13, y, 9, st(Blocks.CAULDRON));

        // Bolts of cloth: columns of coloured wool against the walls, topped with trapdoors like shelf boards
        final double[] angles = {200, 215, 230, 245, 295, 310, 325, 340, 160, 145, 20, 35};
        int i = 0;
        for (final double deg : angles)
        {
            final int[] cell = inwardCell(deg, RA - 1.0);
            final int x = cell[0];
            final int z = cell[1];
            if (z > 14 || !c.isAir(x, y, z))
            {
                continue;
            }
            final Block wool = WOOLS[i++ % WOOLS.length];
            c.set(x, y, z, st(wool));
            c.set(x, y + 1, z, st(wool));
            c.set(x, y + 2, z, Bati.trapdoor(Blocks.DARK_OAK_TRAPDOOR, Direction.NORTH, false, false));
            c.setIfAir(x, y + 3, z, st(wool));
            c.setIfAir(x, y + 4, z, Bati.trapdoor(Blocks.DARK_OAK_TRAPDOOR, Direction.NORTH, false, false));
        }
        // Robe mannequins either side of the door
        for (final int mx : new int[] {5, 15})
        {
            Bati.kit(c, mx, y, 15, Direction.SOUTH, "mannequin_armure", Blocks.IRON_BARS);
            c.set(mx, y + 1, 15, st(Blocks.PURPLE_WOOL));
            c.set(mx, y + 2, 15, st(Blocks.PURPLE_STAINED_GLASS));
        }
        // Wall hangings
        for (final double deg : new double[] {180, 0, 215, 325, 135, 45})
        {
            hanging(c, deg, RA - 1.0, y + 2, Blocks.PURPLE_WALL_BANNER);
        }
        // Chandelier: a ring of soul lanterns hanging from the floor above
        for (final int[] o : new int[][] {{0, 0}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}})
        {
            Bati.hangLamp(c, CX + o[0], yg + 5, CZ + 4 + o[1], 2, Blocks.SOUL_LANTERN);
        }
        c.set(CX, yg + 6, CZ + 4, st(Blocks.DARK_OAK_FENCE));
        c.set(CX, yg + 7, CZ + 4, st(Blocks.STRIPPED_DARK_OAK_WOOD));
        // A potted plant by the stairs, a crystal on a pedestal
        c.set(3 + 6, y, 3, st(Blocks.POTTED_BAMBOO));
        c.set(CX + 5, y, CZ + 3, st(Blocks.DARK_OAK_FENCE));
        c.set(CX + 5, y + 1, CZ + 3, st(Blocks.AMETHYST_BLOCK));
        c.set(CX - 5, y, CZ + 3, st(Blocks.DARK_OAK_FENCE));
        c.set(CX - 5, y + 1, CZ + 3, st(Blocks.AMETHYST_BLOCK));
    }

    private static final Block[] WOOLS = {Blocks.PURPLE_WOOL, Blocks.MAGENTA_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.WHITE_WOOL, Blocks.CYAN_WOOL, Blocks.PINK_WOOL,
      Blocks.BLUE_WOOL, Blocks.LIGHT_GRAY_WOOL};

    /** The interior cell closest to the wall at this angle (degrees, 0 = east, 90 = south), at radius r from the centre. */
    private static int[] inwardCell(final double deg, final double r)
    {
        final double a = Math.toRadians(deg);
        return new int[] {CX + (int) Math.round(r * Math.cos(a)), CZ + (int) Math.round(r * Math.sin(a))};
    }

    /** A wall banner on the inside of the ring at this angle. */
    private static void hanging(final Canvas c, final double deg, final double r, final int y, final Block banner)
    {
        final int[] cell = inwardCell(deg, r);
        final Direction out = outward(cell[0], cell[1], CX, CZ);
        if (c.isAir(cell[0], y, cell[1]) && !c.isAir(cell[0] + out.getStepX(), y, cell[1] + out.getStepZ()))
        {
            c.set(cell[0], y, cell[1], Bati.face(banner, out.getOpposite()));
        }
    }

    // ---------------------------------------------------------------- First floor: the tailor's workshop

    private static void interiorTailor(final Canvas c, final int f1, final int f2, final long seed)
    {
        final int y = f1 + 1;
        // The big cutting table, loose cloth on it
        for (int x = CX - 2; x <= CX + 2; x++)
        {
            for (int z = CZ + 1; z <= CZ + 2; z++)
            {
                c.set(x, y, z, Bati.slab(Blocks.SPRUCE_SLAB, true));
                c.set(x, y + 1, z, st(Blocks.WHITE_CARPET));
            }
        }
        c.set(CX, y + 1, CZ + 1, Bati.candle(Blocks.PURPLE_CANDLE, 2));
        c.set(CX - 2, y + 1, CZ + 2, st(Blocks.PURPLE_CARPET));
        // Looms, a cartography table for patterns, a grindstone for the shears, dye cauldrons
        c.set(CX - 5, y, CZ - 2, Bati.face(Blocks.LOOM, Direction.EAST));
        c.set(CX - 5, y, CZ + 0, Bati.face(Blocks.LOOM, Direction.EAST));
        c.set(CX + 5, y, CZ - 2, Bati.face(Blocks.LOOM, Direction.WEST));
        c.set(CX + 5, y, CZ + 0, Bati.face(Blocks.LOOM, Direction.WEST));
        c.set(CX - 4, y, CZ + 4, st(Blocks.CARTOGRAPHY_TABLE));
        c.set(CX + 4, y, CZ + 4, st(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        c.set(CX - 5, y, CZ + 2, st(Blocks.CAULDRON));
        c.set(CX + 5, y, CZ + 2, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        // Dress forms in a row against the south side
        for (int i = -1; i <= 1; i++)
        {
            Bati.kit(c, CX + i * 3, y, CZ + 6, Direction.NORTH, "mannequin_armure", Blocks.IRON_BARS);
            c.set(CX + i * 3, y + 1, CZ + 6, st(i == 0 ? Blocks.MAGENTA_WOOL : Blocks.PURPLE_WOOL));
        }
        // Racks of folded cloth
        for (final double deg : new double[] {200, 230, 260, 280, 310, 340, 20, 50, 130, 160})
        {
            final int[] cell = inwardCell(deg, RA - 1.0);
            if (c.isAir(cell[0], y, cell[1]) && cell[1] < f1 + 99)
            {
                c.set(cell[0], y, cell[1], st(Blocks.CHISELED_BOOKSHELF));
                c.set(cell[0], y + 1, cell[1], st(Blocks.BOOKSHELF));
                c.set(cell[0], y + 2, cell[1], st((cell[0] + cell[1]) % 2 == 0 ? Blocks.PINK_WOOL : Blocks.LIGHT_BLUE_WOOL));
            }
        }
        hanging(c, 180, RA - 1.0, y + 3, Blocks.MAGENTA_WALL_BANNER);
        hanging(c, 0, RA - 1.0, y + 3, Blocks.MAGENTA_WALL_BANNER);
        for (final int[] o : new int[][] {{-3, 0}, {3, 0}})
        {
            Bati.hangLamp(c, CX + o[0], f2 - 3, CZ + 1 + o[1], 2, Blocks.SOUL_LANTERN);
        }
    }

    // ---------------------------------------------------------------- Second floor: the library

    private static void interiorLibrary(final Canvas c, final int f2, final int f3, final long seed)
    {
        final int y = f2 + 1;
        // Shelves lining the wall in two rows of bookcases
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (!onRing(x, z, CX, CZ, RB - 1))
                {
                    continue;
                }
                final Direction out = outward(x, z, CX, CZ);
                final int rx = x + out.getStepX();
                final int rz = z + out.getStepZ();
                // Not in front of a window, the door or a stair: those keep their cells free
                if (!c.isAir(x, y, z) || (z > CZ + 5 && Math.abs(x - CX) < 3) || (z < CZ - 3 && x > CX - 6 && x < CX + 7) || c.isAir(rx, y, rz))
                {
                    continue;
                }
                for (int h = 0; h < 3; h++)
                {
                    c.set(x, y + h, z, h == 1 && (x + z) % 3 == 0 ? st(Blocks.CHISELED_BOOKSHELF) : st(Blocks.BOOKSHELF));
                }
            }
        }
        // Two enchanting tables, each ringed by bookcases at the vanilla distance so they reach full power
        enchantingNook(c, CX - 2, y, CZ + 3);
        // The reading table with its lectern and floating books
        Bati.table(c, CX + 3, y, CZ + 1);
        Bati.chair(c, CX + 4, y, CZ + 1, Direction.EAST);
        c.set(CX + 3, y, CZ + 3, st(Blocks.LECTERN));
        Bati.kit(c, CX + 3, y + 1, CZ + 3, Direction.NORTH, "livre_flottant", Blocks.CHISELED_BOOKSHELF);
        c.set(CX + 3, y, CZ - 1, st(Blocks.LECTERN));
        Bati.kit(c, CX + 3, y + 1, CZ - 1, Direction.SOUTH, "livre_flottant", Blocks.CHISELED_BOOKSHELF);
        c.set(CX, y, CZ - 3, st(Blocks.BREWING_STAND));
        Bati.hangLamp(c, CX, f3 - 3, CZ + 1, 2, Blocks.SOUL_LANTERN);
        Bati.hangLamp(c, CX - 4, f3 - 3, CZ, 2, Blocks.SOUL_LANTERN);
        Bati.hangLamp(c, CX + 4, f3 - 3, CZ + 3, 2, Blocks.SOUL_LANTERN);
    }

    /** An enchanting table with a ring of bookcases two cells away (one air cell between, at its level and the next). */
    private static void enchantingNook(final Canvas c, final int x, final int y, final int z)
    {
        c.set(x, y, z, st(Blocks.ENCHANTING_TABLE));
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != 2 || (Math.abs(dx) == 2 && Math.abs(dz) == 2))
                {
                    continue;
                }
                // The cells in the ring that are walkable stay open: only a short run of shelves, the others are the tower's walls
                if (dz == 2 && Math.abs(dx) <= 1)
                {
                    continue;
                }
                if (!inDisk(x + dx, z + dz, CX, CZ, RB - 1.6))
                {
                    continue;
                }
                c.setIfAir(x + dx, y, z + dz, st(Blocks.BOOKSHELF));
                c.setIfAir(x + dx, y + 1, z + dz, st(Blocks.BOOKSHELF));
            }
        }
    }

    // ---------------------------------------------------------------- Third floor: the observatory

    private static void interiorObservatory(final Canvas c, final int f3, final int f4, final long seed)
    {
        final int y = f3 + 1;
        // The floor is the night sky: deep blue stone dotted with golden stars
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (inDisk(x, z, CXC, CZ, RC - 1))
                {
                    c.set(x, f3, z, st(Brush.noise(seed, x, f3, z) < 0.10 ? Blocks.GLOWSTONE : Brush.noise(seed + 3, x, f3, z) < 0.35 ? Blocks.BLUE_TERRACOTTA : Blocks.BLACK_TERRACOTTA));
                }
            }
        }
        // The orrery: a ring of end rods round a crystal ball on a tripod
        c.set(CX, y, CZ, st(Blocks.DARK_OAK_FENCE));
        c.set(CX, y + 1, CZ, st(Blocks.PURPLE_STAINED_GLASS));
        c.set(CX, y + 2, CZ, st(Blocks.END_ROD));
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            c.set(CX + d.getStepX() * 2, y, CZ + d.getStepZ() * 2, Bati.candle(Blocks.PURPLE_CANDLE, 2));
        }
        // A telescope on the south side: copper tube on a tripod, aimed out through the window
        c.set(CX, y, CZ + 4, st(Blocks.DARK_OAK_FENCE));
        c.set(CX, y + 1, CZ + 4, Bati.stairs(Blocks.CUT_COPPER_STAIRS, Direction.SOUTH, false));
        // Star charts, a map table and a chest of instruments
        c.set(CX - 3, y, CZ - 1, st(Blocks.CARTOGRAPHY_TABLE));
        c.set(CX + 3, y, CZ - 1, st(Blocks.LECTERN));
        Bati.kit(c, CX + 3, y + 1, CZ - 1, Direction.WEST, "livre_flottant", Blocks.CHISELED_BOOKSHELF);
        c.set(CX - 3, y, CZ + 2, Bati.face(Blocks.BARREL, Direction.UP));
        for (final double deg : new double[] {200, 240, 300, 340, 20, 140})
        {
            hanging(c, deg, RC - 1.0, y + 2, Blocks.BLUE_WALL_BANNER);
        }
        Bati.hangLamp(c, CX - 3, f4 - 1, CZ + 3, 1, Blocks.SOUL_LANTERN);
        Bati.hangLamp(c, CX + 3, f4 - 1, CZ + 3, 1, Blocks.SOUL_LANTERN);
        // Attic under the cone: a crystal that glows through the dormers
        c.set(CX, f4 + 1, CZ, st(Blocks.DARK_OAK_FENCE));
        c.set(CX, f4 + 2, CZ, st(Blocks.AMETHYST_BLOCK));
        c.set(CX, f4 + 3, CZ, st(Blocks.AMETHYST_CLUSTER));
    }

    // ---------------------------------------------------------------- Stairs

    private static void stairs(final Canvas c, final int yg, final int f1, final int f2, final int f3)
    {
        final Mat s = Mat.of(Blocks.DARK_OAK_STAIRS);
        // Ground to first floor: along the back of the shop, climbing east
        Brush.flight(c, CX - 4, CZ - 6, yg, f1, Direction.EAST, s);
        // First to second: a row in front of it, climbing west
        Brush.flight(c, CX + 4, CZ - 5, f1, f2, Direction.WEST, s);
        // Second to third: back to the east
        Brush.flight(c, CX - 4, CZ - 4, f2, f3, Direction.EAST, s);
        // Rails along the open side of each flight's hole are left to the walls: the holes lie against the back of the tower
    }

    // ---------------------------------------------------------------- Windows and door

    private static void windows(final Canvas c, final int yg, final int f1, final int f2, final int f3, final int f4, final Palette p)
    {
        final BlockState glass = st(Blocks.PURPLE_STAINED_GLASS_PANE);
        final int[] floors = {yg, f1, f2, f3};
        final double[] radii = {RA, RA, RB, RC};
        final int[] centres = {CX, CX, CX, CXC};
        final int[] tops = {f1, f2, f3, f4};
        for (int level = 0; level < 4; level++)
        {
            final double r = radii[level];
            final int cx = centres[level];
            final int base = floors[level] + 3;
            final int count = level == 3 ? 12 : 10;
            for (int k = 0; k < count; k++)
            {
                final double deg = 360.0 * (k + 0.5) / count + (level % 2 == 0 ? 0 : 360.0 / count / 2);
                // The front door and the gallery doors keep their sectors
                final double fromSouth = Math.abs(((deg - 90 + 540) % 360) - 180);
                if (level != 3 && fromSouth < 28 && (level == 0 || level == 2))
                {
                    continue;
                }
                if (level == 3 && fromSouth < 20)
                {
                    continue;
                }
                final double a = Math.toRadians(deg);
                for (int x = 0; x < 20; x++)
                {
                    for (int z = 0; z < 20; z++)
                    {
                        if (!onRing(x, z, cx, CZ, r))
                        {
                            continue;
                        }
                        final double cellAngle = Math.atan2(z - CZ, x - cx);
                        final double diff = Math.abs(Math.atan2(Math.sin(cellAngle - a), Math.cos(cellAngle - a)));
                        if (diff * r > 0.5)
                        {
                            continue;
                        }
                        final int h = level == 3 ? 3 : 4;
                        final int top = Math.min(base + h, tops[level] - 1);
                        for (int y = base; y < top; y++)
                        {
                            c.set(x, y, z, glass);
                        }
                        final Direction out = outward(x, z, cx, CZ);
                        // Arched head and a stone sill
                        c.set(x, top, z, st(Blocks.PURPLE_GLAZED_TERRACOTTA));
                        c.setIfAir(x + out.getStepX(), base - 1, z + out.getStepZ(), Bati.stairs(Blocks.STONE_BRICK_STAIRS, out.getOpposite(), true));
                    }
                }
            }
        }
        // Doors to the galleries
        Brush.door(c, CX, f2 + 1, CZ + 7, Direction.SOUTH, p.door(), false);
        Brush.door(c, CX, f3 + 1, CZ + 6, Direction.SOUTH, p.door(), false);
    }

    private static void entrance(final Canvas c, final Site site, final Palette p, final int yg, final long seed)
    {
        final int z = CZ + 8;
        // The pointed bay of 4 × 6 facing the path, the building's only door (no gate before it): fixed leaves of wood
        // round a wicket of two leaves, a glowing rune over it, the shop's sign, then the giant golden star (concept 8)
        c.clear(CX - 2, yg + 1, z, CX + 1, yg + 6, z);
        Geant.put(c, "vantail_bois_4x6", CX - 1, yg + 1, z, Direction.SOUTH);
        Brush.doubleDoor(c, CX - 1, yg + 1, z, Direction.SOUTH, p.door());
        for (final int x : new int[] {CX - 1, CX})
        {
            c.set(x, yg, z + 1, Bati.PAVE_PLACE.get());
            Bati.kit(c, x, yg + 7, z + 1, Direction.SOUTH, "rune_lumineuse", Blocks.SEA_LANTERN);
        }
        // No name sign yet (cite-retouches-2, decision left to Duncan): the flat of the drum between the dark ribs at x 7 and
        // 13 is only x 8…12 at z 18, so a sign of 7 hung at z 19 would have air behind its two end cells
        Devanture.put(c, CX, yg + 9, z + 1, Direction.SOUTH, "mage");
        Geant.put(c, "etoile_geante", CX, yg + 11, z + 1, Direction.SOUTH);
        Bati.ramp(c, site, CX - 3, CX + 3, yg, seed);
        c.set(CX - 3, yg + 1, z + 1, st(Blocks.DARK_OAK_FENCE));
        c.set(CX - 3, yg + 2, z + 1, Bati.lantern(Blocks.SOUL_LANTERN, false));
        c.set(CX + 2, yg + 1, z + 1, st(Blocks.DARK_OAK_FENCE));
        c.set(CX + 2, yg + 2, z + 1, Bati.lantern(Blocks.SOUL_LANTERN, false));
    }

    /** Foot of the tower: flower beds on the forecourt, a bench, a street lamp, and wall banners. */
    private static void outside(final Canvas c, final int yg, final int f2, final int f3, final long seed)
    {
        int i = 0;
        for (int x = 0; x < 20; x++)
        {
            for (int z = 0; z < 20; z++)
            {
                if (!inDisk(x, z, CX, CZ, GALLERY_B) || inDisk(x, z, CX, CZ, RA) || z > CZ + 6 && Math.abs(x - CX) < 4)
                {
                    continue;
                }
                if (Brush.noise(seed + 9, x, yg, z) < 0.34)
                {
                    c.set(x, yg, z, st(Blocks.GRASS_BLOCK));
                    c.set(x, yg + 1, z, i++ % 3 == 0 ? st(Blocks.SHORT_GRASS) : Brush.noise(seed, x, yg, z) < 0.5 ? st(Blocks.ALLIUM) : st(Blocks.AZURE_BLUET));
                }
            }
        }
        // Long violet banners hung down the wall of the first stage, between the ribs
        for (final double deg : new double[] {20, 160, 200, 340, 250, 290})
        {
            int bx = -1;
            int bz = -1;
            double best = 1e9;
            for (int x = 0; x < 20; x++)
            {
                for (int z = 0; z < 20; z++)
                {
                    if (onRing(x, z, CX, CZ, RA))
                    {
                        final double diff = Math.abs(((Bati.angleOf(x, z, CX, CZ) - deg) + 540) % 360 - 180);
                        if (diff < best)
                        {
                            best = diff;
                            bx = x;
                            bz = z;
                        }
                    }
                }
            }
            final Direction out = outward(bx, bz, CX, CZ);
            for (int y = yg + 5; y <= yg + 8; y++)
            {
                c.setIfAir(bx + out.getStepX(), y, bz + out.getStepZ(), Bati.face(y == yg + 8 ? Blocks.MAGENTA_WALL_BANNER : Blocks.PURPLE_WALL_BANNER, out));
            }
        }
        c.set(CX - 5, yg + 1, CZ + 7, Bati.BANC.stairs(Direction.SOUTH, false));
        c.set(CX + 6, yg + 1, CZ + 6, Bati.BANC.stairs(Direction.SOUTH, false));
    }
}
