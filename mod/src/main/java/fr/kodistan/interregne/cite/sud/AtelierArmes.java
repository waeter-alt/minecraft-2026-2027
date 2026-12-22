package fr.kodistan.interregne.cite.sud;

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
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The weapons workshop (n° 17, concept 7), the "tangible" shop of the physical classes: a two-storey hall with its high,
 * pointed gable on the street, a stone ground floor with a long shop window either side of the door (Q14 of the logical
 * plan: the door in the middle), an upper storey of stretched hides between timbers, a steel-grey slate roof, and on the
 * gable the giant trophy of two crossed blades on a shield. Two armed mannequins stand outside, one at each end of the
 * window. Inside, the armourer behind his counter, mannequins, racks and a little forge corner; behind the hall, a walled
 * courtyard with the smithing shed, hides on frames and a sand ring with straw dummies.
 * <p>
 * Plot frame: 23 × 30, the hall x 1…21, z 14…24 (its door five blocks behind the plot's front, where the plan declares
 * the building's door), the courtyard behind it, a paved forecourt in front.
 */
public final class AtelierArmes implements CiteStructure
{
    public static final String ID = "sud_atelier_armes";

    private static final int X0 = 1;
    private static final int X1 = 21;
    private static final int ZB = 14;
    private static final int ZF = 24;
    /** The door's wicket: two leaves at x 11 and 12, in a bay of 4 × 5 (x 10…13), in the middle of the hall's front. */
    private static final int DOOR_X = 11;
    /** How far the courtyard's sheds moved back when the hall came forward to the declared door. */
    private static final int YARD = -17;

    @Override
    public int clearHeight()
    {
        return 34;
    }

    @Override
    public Baie baie()
    {
        return new Baie(4, 5);
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("atelier", 23, 30, 17));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(11, site.depth() - 1);
        final int f1 = yg + 6;
        final int f2 = yg + 11;
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.ARDOISE).withTimber(Palettes.COLOMBAGE).withShutter(Palettes.VOLET)
          .withPlaster(Mat.kit("peau_tendue", Blocks.BROWN_TERRACOTTA));

        courtyard(c, yg, seed);
        forecourt(c, site, yg, seed);

        // The hall: stone ground floor, an upper storey of stretched hides between timbers, its gable on the street
        c.fill(X0, yg, ZB, X1, yg, ZF, p.base().get());
        Brush.stoneWall(c, X0, ZF, X1, ZF, yg + 1, f1 - 1, p, seed);
        Brush.stoneWall(c, X0, ZB, X1, ZB, yg + 1, f1 - 1, p, seed);
        Brush.stoneWall(c, X0, ZB, X0, ZF, yg + 1, f1 - 1, p, seed);
        Brush.stoneWall(c, X1, ZB, X1, ZF, yg + 1, f1 - 1, p, seed);
        Brush.timberWall(c, X0, ZF, X1, ZF, f1, f2 - 1, Timber.CROIX, p);
        Brush.timberWall(c, X0, ZB, X1, ZB, f1, f2 - 1, Timber.CROIX, p);
        Brush.timberWall(c, X0, ZB, X0, ZF, f1, f2 - 1, Timber.CHEVRONS, p);
        Brush.timberWall(c, X1, ZB, X1, ZF, f1, f2 - 1, Timber.CHEVRONS, p);
        for (final int y : new int[] {yg, f1, f2})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, y == yg ? Bati.PAVE_PLACE.get() : p.floor().get());
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);

        // The long shop window either side of the door, windows on the flanks and the back
        Brush.window(c, 4, yg + 2, ZF, 5, 3, Direction.SOUTH, p, false, false);
        Brush.window(c, 15, yg + 2, ZF, 5, 3, Direction.SOUTH, p, false, false);
        for (final int x : new int[] {2, 19})
        {
            Brush.window(c, x, f1 + 1, ZF, 2, 2, Direction.SOUTH, p, false, false);
        }
        for (final int x : new int[] {4, 10, 16})
        {
            Brush.window(c, x, f1 + 1, ZB, 2, 2, Direction.NORTH, p, true, false);
        }
        for (final int z : new int[] {17, 21})
        {
            Brush.window(c, X0, yg + 2, z, 1, 2, Direction.WEST, p, false, false);
            Brush.window(c, X1, yg + 2, z, 1, 2, Direction.EAST, p, false, false);
            Brush.window(c, X0, f1 + 1, z, 1, 2, Direction.WEST, p, true, false);
            Brush.window(c, X1, f1 + 1, z, 1, 2, Direction.EAST, p, true, false);
        }
        // The roof: steel-grey slate, the ridge running back from the street so the gable faces it, high and pointed; no
        // overhang at the gable ends, where the trophy stands against the front
        Brush.roof(c, X0, ZB, X1, ZF, f2, RoofKind.PIGNON_Z, 0, 1, p.roof(), p.plaster());
        // Two chimneys: the hall's, and the little forge's
        for (int y = f2; y <= f2 + 7; y++)
        {
            c.set(X1 - 2, y, ZB + 1, Palettes.CHEMINEE.get());
            c.set(X0 + 3, y, ZB + 1, Palettes.CHEMINEE.get());
        }
        for (final int cx : new int[] {X1 - 2, X0 + 3})
        {
            c.set(cx, f2 + 8, ZB + 1, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                        .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));
        }

        interior(c, site, yg, f1, f2, p, seed);
        smithShed(c, yg, p, seed);
        sandRing(c, yg, seed);
        front(c, p, yg);
    }

    /**
     * The front (concept 7): the building's only door in the middle, a bay of 4 × 5 (fixed leaves round a wicket of two
     * leaves), the name sign just over it and the armourer's emblem beside it, then the trophy of crossed blades on its
     * shield over the gable; two armed mannequins outside at the ends of the window.
     */
    private static void front(final Canvas c, final Palette p, final int yg)
    {
        c.clear(DOOR_X - 1, yg + 1, ZF, DOOR_X + 2, yg + 5, ZF);
        Geant.put(c, "vantail_bois_4x5", DOOR_X, yg + 1, ZF, Direction.SOUTH);
        Brush.doubleDoor(c, DOOR_X, yg + 1, ZF, Direction.SOUTH, p.door());
        // The name sign centred on the bay (x 9…14); the emblem beside it at x 16, one empty column between them so that
        // none of its eight neighbours belongs to the sign, and still within 3 of the bay
        Geant.put(c, "enseigne_armurerie", DOOR_X, yg + 6, ZF + 1, Direction.SOUTH);
        Devanture.put(c, DOOR_X + 5, yg + 7, ZF + 1, Direction.SOUTH, "armurier");
        // The east shop window may hang a lamp from a beam at x 17 (Brush.window, by noise, so not on every terrain): its
        // beam would sit right beside the emblem and cut through the model
        c.clear(DOOR_X + 6, yg + 5, ZF + 1, DOOR_X + 6, yg + 6, ZF + 1);
        Geant.put(c, "trophee_armes", DOOR_X, yg + 9, ZF + 1, Direction.SOUTH);
        for (final int x : new int[] {X0 + 1, X1 - 1})
        {
            Bati.kit(c, x, yg + 1, ZF + 2, Direction.SOUTH, "mannequin_armure", Blocks.IRON_BARS);
        }
    }

    /** The paved forecourt between the street and the door, a lamp at each corner. */
    private static void forecourt(final Canvas c, final Site site, final int yg, final long seed)
    {
        Bati.yard(c, 0, ZF + 1, 22, site.depth() - 1, yg, seed);
        for (int z = ZF + 1; z < site.depth(); z++)
        {
            for (int x = DOOR_X - 1; x <= DOOR_X + 2; x++)
            {
                c.set(x, yg, z, (z + x) % 2 == 0 ? Bati.PAVE_PLACE.get() : Bati.PAVE_B.get());
            }
        }
        for (final int x : new int[] {0, 22})
        {
            c.set(x, yg + 1, site.depth() - 1, st(Blocks.SPRUCE_FENCE));
            c.set(x, yg + 2, site.depth() - 1, Bati.lantern(Blocks.LANTERN, false));
        }
        Bati.ramp(c, site, DOOR_X - 2, DOOR_X + 3, yg, seed);
    }

    /** A weapon rack: two posts and spears (lightning rods) stood on a bench. */
    private static void rack(final Canvas c, final int x, final int y, final int z)
    {
        c.set(x - 1, y, z, st(Blocks.SPRUCE_FENCE));
        c.set(x + 1, y, z, st(Blocks.SPRUCE_FENCE));
        c.set(x - 1, y + 1, z, st(Blocks.SPRUCE_FENCE));
        c.set(x + 1, y + 1, z, st(Blocks.SPRUCE_FENCE));
        c.set(x, y + 1, z, Bati.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.SOUTH, true, false));
        c.set(x, y, z, st(Blocks.LIGHTNING_ROD).setValue(net.minecraft.world.level.block.LightningRodBlock.FACING, Direction.UP));
        c.set(x - 1, y + 2, z, st(Blocks.LIGHTNING_ROD).setValue(net.minecraft.world.level.block.LightningRodBlock.FACING, Direction.UP));
        c.set(x + 1, y + 2, z, st(Blocks.LIGHTNING_ROD).setValue(net.minecraft.world.level.block.LightningRodBlock.FACING, Direction.UP));
    }

    // ---------------------------------------------------------------- Hall interior

    private static void interior(final Canvas c, final Site site, final int yg, final int f1, final int f2, final Palette p, final long seed)
    {
        final int y = yg + 1;
        // The hall was drawn with its back wall at z 3; it now stands at ZB
        final int o = ZB - 3;
        // The counter in the middle, the armourer behind it
        for (int x = 8; x <= 14; x++)
        {
            c.set(x, y, 9 + o, st(Blocks.DARK_OAK_PLANKS));
            c.set(x, y + 1, 9 + o, Bati.slab(Blocks.SMOOTH_STONE_SLAB, false));
        }
        c.set(8, y + 1, 9 + o, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.SOUTH));
        c.set(14, y + 1, 9 + o, Bati.candle(Blocks.CANDLE, 3));
        c.set(11, y + 1, 9 + o, Bati.face(Blocks.LECTERN, Direction.SOUTH));
        site.vendor(11, y, 8 + o, Direction.SOUTH, "armurier");
        Spots.figurant(site, 9, y, 11 + o, Direction.NORTH, "passant", "client-1");
        Spots.figurant(site, 11 + 3, y, 12 + o, Direction.NORTH, "ouvrier", "client-2");
        site.animal(13, y + 2, 9 + o, "minecraft:cat", "chat");
        // Mannequins along both side walls, racks and shields on the back wall
        for (int z = 5 + o; z <= 11 + o; z += 3)
        {
            Bati.kit(c, X0 + 1, y, z, Direction.EAST, "mannequin_armure", Blocks.IRON_BARS);
            Bati.kit(c, X1 - 1, y, z, Direction.WEST, "mannequin_armure", Blocks.IRON_BARS);
        }
        for (int x = 4; x <= 18; x += 2)
        {
            if (x >= 8 && x <= 14)
            {
                c.set(x, y + 1, ZB + 1, Bati.face(Blocks.RED_WALL_BANNER, Direction.SOUTH));
                c.set(x, y + 2, ZB + 1, Bati.face(Blocks.RED_WALL_BANNER, Direction.SOUTH));
                continue;
            }
            rack(c, x, y, ZB + 1);
        }
        // A small forge corner, anvil and grindstone free to use, in the east end
        c.set(X1 - 2, y, ZB + 2, st(Blocks.BLAST_FURNACE).setValue(net.minecraft.world.level.block.BlastFurnaceBlock.FACING, Direction.SOUTH));
        c.set(X1 - 3, y, ZB + 2, st(Blocks.SMITHING_TABLE));
        c.set(X1 - 2, y, ZB + 4, st(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,
          net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        c.set(X0 + 3, y, ZB + 2, st(Blocks.FURNACE).setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.SOUTH));
        // Stairs up to the loft, along the west wall
        Brush.flight(c, X0 + 1, ZB + 1, yg, f1, Direction.SOUTH, Mat.of(Blocks.SPRUCE_STAIRS));
        for (final int[] l : new int[][] {{6, 6}, {16, 6}, {11, 12}, {6, 11}, {16, 11}})
        {
            Bati.hangLamp(c, l[0], yg + 4, l[1] + o, 1, Blocks.LANTERN);
        }
        // Loft: beds and chests for the apprentices, a table
        final int fy = f1 + 1;
        for (int x = 8; x <= X1 - 3; x += 3)
        {
            c.set(x, fy, ZB + 1, Bati.face(Blocks.RED_BED, Direction.EAST).setValue(net.minecraft.world.level.block.BedBlock.PART,
              net.minecraft.world.level.block.state.properties.BedPart.FOOT));
            c.set(x + 1, fy, ZB + 1, Bati.face(Blocks.RED_BED, Direction.EAST).setValue(net.minecraft.world.level.block.BedBlock.PART,
              net.minecraft.world.level.block.state.properties.BedPart.HEAD));
            c.set(x, fy, ZB + 2, st(Blocks.CHEST).setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        }
        Bati.table(c, 12, fy, 9 + o);
        Bati.chair(c, 11, fy, 9 + o, Direction.WEST);
        Bati.chair(c, 13, fy, 9 + o, Direction.EAST);
        for (final int z : new int[] {6 + o, 11 + o})
        {
            Bati.kit(c, X1 - 1, fy, z, Direction.WEST, "mannequin_armure", Blocks.IRON_BARS);
        }
        Bati.hangLamp(c, 8, f2 - 1, 8 + o, 0, Blocks.LANTERN);
    }

    // ---------------------------------------------------------------- Courtyard

    private static void courtyard(final Canvas c, final int yg, final long seed)
    {
        Bati.yard(c, 0, 0, 22, ZB - 1, yg, seed);
        for (int x = 0; x < 23; x++)
        {
            for (int z = 0; z < ZB; z++)
            {
                final boolean edge = z == 0 || x == 0 || x == 22;
                if (edge && Brush.noise(seed + 4, x, yg, z) < 0.45)
                {
                    Bati.flowerPatch(c, x, yg, z, seed);
                }
            }
        }
        // Low wall round the courtyard's back and sides, up to the hall
        for (int z = 0; z < ZB; z++)
        {
            for (final int x : new int[] {0, 22})
            {
                c.set(x, yg + 1, z, st(Blocks.STONE_BRICKS));
                c.set(x, yg + 2, z, Bati.slab(Blocks.STONE_BRICK_SLAB, false));
            }
        }
        for (int x = 1; x < 22; x++)
        {
            c.set(x, yg + 1, 0, Brush.noise(seed, x, yg, 0) < 0.25 ? st(Blocks.MOSSY_STONE_BRICKS) : st(Blocks.STONE_BRICKS));
            c.set(x, yg + 2, 0, Bati.slab(Blocks.STONE_BRICK_SLAB, false));
        }
    }

    /** The smith's shed in the west corner of the courtyard: three walls, a roof, forge and anvils; hides on frames beside it. */
    private static void smithShed(final Canvas c, final int yg, final Palette p, final long seed)
    {
        final int x0 = 2;
        final int x1 = 8;
        final int z0 = 19 + YARD;
        final int z1 = 26 + YARD;
        final Mat roof = Palettes.TUILE_BRUNE.stairs();
        // Back (west) wall and north wall of stone, posts on the open sides
        for (int z = z0; z <= z1; z++)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x0, y, z, Brush.noise(seed, x0, y, z) < 0.25 ? p.baseAlt().get() : p.base().get());
            }
        }
        for (int x = x0; x <= x1; x++)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x, y, z0, p.base().get());
            }
        }
        for (final int[] post : new int[][] {{x1, z0 + 1}, {x1, z1}, {x0 + 3, z1}})
        {
            for (int y = yg + 1; y <= yg + 3; y++)
            {
                c.set(post[0], y, post[1], p.timber().axis(Direction.Axis.Y));
            }
        }
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                                c.set(x, yg + 4, z, x == x0 || z == z0 || x == x1 || z == z1 ? p.timber().axis(x == x0 || x == x1 ? Direction.Axis.Z : Direction.Axis.X) : p.floor().get());
            }
        }
        // Flat roof of slabs with a small ridge of tile, keeps it simple and watertight
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                c.set(x, yg + 5, z, roof.slab(false));
            }
        }
        // Forge bench: furnace, anvil, trough and a rack of tools
        c.set(x0 + 1, yg + 1, z0 + 1, Bati.face(Blocks.BLAST_FURNACE, Direction.EAST));
        c.set(x0 + 1, yg + 1, z0 + 2, Bati.face(Blocks.FURNACE, Direction.EAST));
        c.set(x0 + 1, yg + 1, z0 + 3, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.SOUTH));
        c.set(x0 + 1, yg + 1, z0 + 5, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        c.set(x0 + 4, yg + 1, z0 + 1, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.EAST));
        c.set(x0 + 4, yg + 1, z0 + 5, st(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,
          net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        c.set(x0 + 2, yg + 1, z0 + 6, Bati.face(Blocks.BARREL, Direction.UP));
        c.set(x0 + 2, yg + 2, z0 + 6, st(Blocks.COAL_BLOCK));
        Bati.hangLamp(c, x0 + 3, yg + 3, z0 + 3, 1, Blocks.LANTERN);
        // Hides drying on frames along the north edge of the court: a frame of fences and a stretched skin
        final Block[] skins = {Blocks.BROWN_WOOL, Blocks.ORANGE_TERRACOTTA, Blocks.WHITE_WOOL, Blocks.BROWN_TERRACOTTA};
        for (int i = 0; i < 4; i++)
        {
            final int hx = 3 + i * 2;
            final int hz = 11;
            if (hx >= 9)
            {
                break;
            }
            c.set(hx, yg + 1, hz, st(Blocks.SPRUCE_FENCE));
            c.set(hx, yg + 2, hz, st(Blocks.SPRUCE_FENCE));
            c.set(hx, yg + 3, hz, st(Blocks.SPRUCE_FENCE));
            c.set(hx + 1, yg + 1, hz, st(Blocks.SPRUCE_FENCE));
            c.set(hx + 1, yg + 2, hz, st(Blocks.SPRUCE_FENCE));
            c.set(hx + 1, yg + 3, hz, st(Blocks.SPRUCE_FENCE));
            c.set(hx, yg + 4, hz, p.timber().axis(Direction.Axis.X));
            c.set(hx + 1, yg + 4, hz, p.timber().axis(Direction.Axis.X));
            // The skin hangs between the posts, a hand lower than the bar
            if (i % 2 == 0)
            {
                c.set(hx, yg + 2, hz, st(skins[i]));
                c.set(hx + 1, yg + 2, hz, st(skins[i]));
                c.set(hx, yg + 3, hz, st(skins[i]));
                c.set(hx + 1, yg + 3, hz, st(skins[i]));
            }
        }
    }

    /** A ring of red sand with straw dummies and targets: where the apprentices test their work. */
    private static void sandRing(final Canvas c, final int yg, final long seed)
    {
        final int x0 = 14;
        final int x1 = 21;
        final int z0 = 19 + YARD;
        final int z1 = 26 + YARD;
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
                c.set(x, yg, z, st(edge ? Blocks.SPRUCE_PLANKS : Brush.noise(seed, x, yg, z) < 0.3 ? Blocks.SAND : Blocks.RED_SAND));
                if (edge && (x + z) % 2 == 0)
                {
                    c.set(x, yg + 1, z, st(Blocks.SPRUCE_FENCE));
                }
            }
        }
        // Gap in the fence at the west side toward the path
        c.set(x0, yg + 1, z0 + 4, st(Blocks.AIR));
        c.set(x0, yg + 1, z0 + 3, st(Blocks.AIR));
        c.set(x0, yg, z0 + 3, st(Blocks.SAND));
        c.set(x0, yg, z0 + 4, st(Blocks.SAND));
        // Straw dummies: hay on a post, a pumpkin for a head, a banner rag
        for (final int[] d : new int[][] {{17, 22}, {19, 24}, {17, 25}})
        {
            c.set(d[0], yg + 1, d[1] + YARD, st(Blocks.SPRUCE_FENCE));
            c.set(d[0], yg + 2, d[1] + YARD, st(Blocks.HAY_BLOCK));
            c.set(d[0], yg + 3, d[1] + YARD, st(Blocks.CARVED_PUMPKIN));
        }
        Bati.kit(c, 20, yg + 1, 21 + YARD, Direction.SOUTH, "cible_tir", Blocks.TARGET);
        Bati.kit(c, 20, yg + 1, 23 + YARD, Direction.WEST, "cible_tir", Blocks.TARGET);
        c.set(15, yg + 1, 20 + YARD, st(Blocks.HAY_BLOCK));
        c.set(15, yg + 1, 25 + YARD, st(Blocks.HAY_BLOCK));
        c.set(21, yg + 2, 26 + YARD, Bati.lantern(Blocks.LANTERN, false));
    }

}
