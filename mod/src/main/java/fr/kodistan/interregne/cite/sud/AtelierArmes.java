package fr.kodistan.interregne.cite.sud;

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
import fr.kodistan.interregne.cite.build.Spots;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The weapons workshop (n° 17), the "tangible" shop of the physical classes: a long timber hall with its stone ground
 * floor (the armourer behind his counter, armour mannequins, racks, a little forge corner) behind a covered arcade of
 * mannequins and racks, and a walled courtyard: a smithing shed, hides stretched on frames, a sand ring with straw
 * dummies and targets, a gate arch with the armourer's sword sign.
 * <p>
 * Plot frame: 23 × 30, the hall at the back (z 3…13), the arcade in front of it, the courtyard to the gate at z = 29.
 */
public final class AtelierArmes implements CiteStructure
{
    public static final String ID = "sud_atelier_armes";

    private static final int X0 = 1;
    private static final int X1 = 21;
    private static final int ZB = 3;
    private static final int ZF = 13;
    private static final int GATE = 29;

    @Override
    public int clearHeight()
    {
        return 30;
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
        final int yg = site.ground(11, GATE);
        final int f1 = yg + 5;
        final int f2 = yg + 9;
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.TUILE_ROUGE).withTimber(Palettes.COLOMBAGE).withShutter(Palettes.VOLET_ROUGE);

        courtyard(c, site, yg, seed);

        // The hall: stone ground floor, one timber storey, plaster gables
        c.fill(X0, yg, ZB, X1, yg, ZF, p.base().get());
        Brush.stoneWall(c, X0, ZF, X1, ZF, yg + 1, yg + 4, p, seed);
        Brush.stoneWall(c, X0, ZB, X1, ZB, yg + 1, yg + 4, p, seed);
        Brush.stoneWall(c, X0, ZB, X0, ZF, yg + 1, yg + 4, p, seed);
        Brush.stoneWall(c, X1, ZB, X1, ZF, yg + 1, yg + 4, p, seed);
        Brush.timberWall(c, X0, ZF, X1, ZF, f1, f2, Timber.CROIX, p);
        Brush.timberWall(c, X0, ZB, X1, ZB, f1, f2, Timber.CROIX, p);
        Brush.timberWall(c, X0, ZB, X0, ZF, f1, f2, Timber.CHEVRONS, p);
        Brush.timberWall(c, X1, ZB, X1, ZF, f1, f2, Timber.CHEVRONS, p);
        for (final int y : new int[] {yg, f1, f2})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, y == yg ? Bati.PAVE_PLACE.get() : p.floor().get());
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);

        // Openings: a double door in the middle, tall shutters either side, windows above under a row of flower boxes
        Brush.door(c, 10, yg + 1, ZF, Direction.SOUTH, p.door(), true);
        Brush.door(c, 11, yg + 1, ZF, Direction.SOUTH, p.door(), false);
        c.set(10, yg + 3, ZF, st(Blocks.STONE_BRICKS));
        c.set(11, yg + 3, ZF, st(Blocks.STONE_BRICKS));
        // The armourer's shield and crossed swords over the door, under the arcade
        Devanture.put(c, 11, yg + 3, ZF + 1, Direction.SOUTH, "armurier");
        for (final int x : new int[] {4, 7, 14, 17})
        {
            Brush.window(c, x, yg + 2, ZF, 2, 2, Direction.SOUTH, p, true, false);
        }
        for (final int x : new int[] {3, 8, 13, 18})
        {
            Brush.window(c, x, f1 + 2, ZF, 2, 2, Direction.SOUTH, p, true, false);
        }
        for (final int x : new int[] {4, 10, 16})
        {
            Brush.window(c, x, f1 + 1, ZB, 2, 2, Direction.NORTH, p, true, false);
        }
        for (final int z : new int[] {6, 10})
        {
            Brush.window(c, X0, yg + 2, z, 1, 2, Direction.WEST, p, false, false);
            Brush.window(c, X1, yg + 2, z, 1, 2, Direction.EAST, p, false, false);
            Brush.window(c, X0, f1 + 1, z, 1, 2, Direction.WEST, p, true, false);
            Brush.window(c, X1, f1 + 1, z, 1, 2, Direction.EAST, p, true, false);
        }
        // The roof: ridge along the hall, gables on the sides
        Brush.roof(c, X0, ZB, X1, ZF, f2, RoofKind.PIGNON_X, 1, 1, p.roof(), p.plaster());
        for (final int gx : new int[] {X0, X1})
        {
            for (int y = f2 + 1; y < f2 + 6; y++)
            {
                if (c.get(gx, y, 8).is(p.plaster().get().getBlock()))
                {
                    c.set(gx, y, 8, y == f2 + 3 ? p.timber().axis(Direction.Axis.Z) : p.timber().axis(Direction.Axis.Y));
                }
            }
            c.set(gx, f2 + 2, 8, p.window().get());
        }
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

        arcade(c, yg, p, seed);
        interior(c, site, yg, f1, f2, p, seed);
        smithShed(c, yg, p, seed);
        sandRing(c, yg, seed);
        gate(c, site, yg, p, seed);
    }

    // ---------------------------------------------------------------- Arcade

    /** A covered walk along the hall's front: posts, a shed roof, mannequins and racks between them. */
    private static void arcade(final Canvas c, final int yg, final Palette p, final long seed)
    {
        final int zFront = ZF + 2;
        final Mat roof = Palettes.TUILE_ROUGE.stairs();
        final int[] posts = {1, 5, 9, 13, 17, 21};
        for (final int x : posts)
        {
            for (int y = yg + 1; y <= yg + 4; y++)
            {
                c.set(x, y, zFront, p.timber().axis(Direction.Axis.Y));
            }
        }
        for (int z = zFront; z >= ZF + 1; z--)
        {
            final int y = yg + 5 + (zFront - z);
            for (int x = X0; x <= X1; x++)
            {
                c.set(x, y, z, roof.stairs(Direction.NORTH, false));
                c.roof(x, y, z);
                c.setIfAir(x, y - 1, z, roof.stairs(Direction.SOUTH, true));
            }
        }
        for (int x = X0; x <= X1; x++)
        {
            c.set(x, yg + 4, zFront, p.timber().axis(Direction.Axis.X));
        }
        for (int i = 0; i + 1 < posts.length; i++)
        {
            final int mid = (posts[i] + posts[i + 1]) / 2;
            if (mid >= 9 && mid <= 13)
            {
                continue;
            }
            // Between two posts: a mannequin under the lantern, or a rack of weapons
            if (i % 2 == 0)
            {
                Bati.kit(c, mid, yg + 1, zFront - 1, Direction.SOUTH, "mannequin_armure", Blocks.IRON_BARS);
            }
            else
            {
                rack(c, mid, yg + 1, zFront - 1);
            }
            c.set(mid, yg + 3, zFront, Bati.lantern(Blocks.LANTERN, true));
        }
        for (final int x : new int[] {3, 7, 15, 19})
        {
            c.set(x, yg + 1, ZF + 1, st(Blocks.BARREL).setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
        }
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
        // The counter in the middle, the armourer behind it
        for (int x = 8; x <= 14; x++)
        {
            c.set(x, y, 9, st(Blocks.DARK_OAK_PLANKS));
            c.set(x, y + 1, 9, Bati.slab(Blocks.SMOOTH_STONE_SLAB, false));
        }
        c.set(8, y + 1, 9, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.SOUTH));
        c.set(14, y + 1, 9, Bati.candle(Blocks.CANDLE, 3));
        c.set(11, y + 1, 9, Bati.face(Blocks.LECTERN, Direction.SOUTH));
        site.vendor(11, y, 8, Direction.SOUTH, "armurier");
        Spots.figurant(site, 11, y, 11, Direction.NORTH, "passant", "client-1");
        Spots.figurant(site, 11 + 2, y, 12, Direction.NORTH, "ouvrier", "client-2");
        site.animal(13, y + 2, 9, "minecraft:cat", "chat");
        // Mannequins along both side walls, racks and shields on the back wall
        for (int z = 5; z <= 11; z += 3)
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
            Bati.hangLamp(c, l[0], yg + 3, l[1], 1, Blocks.LANTERN);
        }
        // Loft: beds and chests for the apprentices, a table
        final int fy = f1 + 1;
        for (int x = 8; x <= 20; x += 3)
        {
            c.set(x, fy, ZB + 1, Bati.face(Blocks.RED_BED, Direction.EAST).setValue(net.minecraft.world.level.block.BedBlock.PART,
              net.minecraft.world.level.block.state.properties.BedPart.FOOT));
            c.set(x + 1, fy, ZB + 1, Bati.face(Blocks.RED_BED, Direction.EAST).setValue(net.minecraft.world.level.block.BedBlock.PART,
              net.minecraft.world.level.block.state.properties.BedPart.HEAD));
            c.set(x, fy, ZB + 2, st(Blocks.CHEST).setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        }
        Bati.table(c, 12, fy, 9);
        Bati.chair(c, 11, fy, 9, Direction.WEST);
        Bati.chair(c, 13, fy, 9, Direction.EAST);
        for (final int z : new int[] {6, 11})
        {
            Bati.kit(c, X1 - 1, fy, z, Direction.WEST, "mannequin_armure", Blocks.IRON_BARS);
        }
        Bati.hangLamp(c, 8, f2 - 1, 8, 0, Blocks.LANTERN);
    }

    // ---------------------------------------------------------------- Courtyard

    private static void courtyard(final Canvas c, final Site site, final int yg, final long seed)
    {
        Bati.yard(c, 0, 0, 22, 29, yg, seed);
        for (int x = 0; x < 23; x++)
        {
            for (int z = 0; z < 30; z++)
            {
                final boolean edge = z < ZB || x == 0 || x == 22;
                if (edge && z < GATE - 4 && Brush.noise(seed + 4, x, yg, z) < 0.45)
                {
                    Bati.flowerPatch(c, x, yg, z, seed);
                }
            }
        }
        // Low wall along the street and the two sides of the court, with the gate in the middle of the street one
        for (int x = 0; x <= 22; x++)
        {
            if (x >= 9 && x <= 13)
            {
                continue;
            }
            c.set(x, yg + 1, GATE, Brush.noise(seed, x, yg, GATE) < 0.25 ? st(Blocks.MOSSY_STONE_BRICKS) : st(Blocks.STONE_BRICKS));
            c.set(x, yg + 2, GATE, Bati.slab(Blocks.STONE_BRICK_SLAB, false));
            if (x % 4 == 2)
            {
                c.set(x, yg + 3, GATE, Bati.lantern(Blocks.LANTERN, false));
            }
        }
        for (int z = ZF + 3; z < GATE; z++)
        {
            for (final int x : new int[] {0, 22})
            {
                c.set(x, yg + 1, z, st(Blocks.STONE_BRICKS));
                c.set(x, yg + 2, z, Bati.slab(Blocks.STONE_BRICK_SLAB, false));
            }
        }
        // A well-trodden path from the gate to the hall door
        for (int z = ZF + 1; z <= GATE; z++)
        {
            for (int x = 10; x <= 12; x++)
            {
                c.set(x, yg, z, (z + x) % 2 == 0 ? Bati.PAVE_PLACE.get() : Bati.PAVE_B.get());
            }
        }
    }

    /** The smith's shed in the west corner of the courtyard: three walls, a roof, forge and anvils; hides on frames beside it. */
    private static void smithShed(final Canvas c, final int yg, final Palette p, final long seed)
    {
        final int x0 = 2;
        final int x1 = 8;
        final int z0 = 19;
        final int z1 = 26;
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
            final int hz = 16;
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
        final int z0 = 19;
        final int z1 = 26;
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
        c.set(x0, yg + 1, 23, st(Blocks.AIR));
        c.set(x0, yg + 1, 22, st(Blocks.AIR));
        c.set(x0, yg, 22, st(Blocks.SAND));
        c.set(x0, yg, 23, st(Blocks.SAND));
        // Straw dummies: hay on a post, a pumpkin for a head, a banner rag
        for (final int[] d : new int[][] {{17, 22}, {19, 24}, {17, 25}})
        {
            c.set(d[0], yg + 1, d[1], st(Blocks.SPRUCE_FENCE));
            c.set(d[0], yg + 2, d[1], st(Blocks.HAY_BLOCK));
            c.set(d[0], yg + 3, d[1], st(Blocks.CARVED_PUMPKIN));
        }
        Bati.kit(c, 20, yg + 1, 21, Direction.SOUTH, "cible_tir", Blocks.TARGET);
        Bati.kit(c, 20, yg + 1, 23, Direction.WEST, "cible_tir", Blocks.TARGET);
        c.set(15, yg + 1, 20, st(Blocks.HAY_BLOCK));
        c.set(15, yg + 1, 25, st(Blocks.HAY_BLOCK));
        c.set(21, yg + 2, 26, Bati.lantern(Blocks.LANTERN, false));
    }

    /** The gate in the street wall: two stone pillars, a beam with the armourer's sword sign. */
    private static void gate(final Canvas c, final Site site, final int yg, final Palette p, final long seed)
    {
        for (final int x : new int[] {8, 14})
        {
            for (int y = yg + 1; y <= yg + 5; y++)
            {
                c.set(x, y, GATE, y == yg + 5 ? st(Blocks.STONE_BRICK_SLAB) : st(Blocks.STONE_BRICKS));
            }
            c.set(x, yg + 6, GATE, Bati.lantern(Blocks.LANTERN, false));
            c.set(x, yg + 4, GATE - 1, st(Blocks.CHISELED_STONE_BRICKS));
        }
        for (int x = 9; x <= 13; x++)
        {
            c.set(x, yg + 5, GATE, p.timber().axis(Direction.Axis.X));
        }
        // The sword sign hangs on a chain from the beam, and a second on the pillar
        c.set(11, yg + 4, GATE, st(Blocks.CHAIN).setValue(net.minecraft.world.level.block.ChainBlock.AXIS, Direction.Axis.Y));
        Bati.sign(c, 11, yg + 3, GATE, Direction.SOUTH, "enseigne_epee", Blocks.SPRUCE_WALL_SIGN);
        Bati.sign(c, 9, yg + 3, GATE, Direction.EAST, "banniere_imperiale", Blocks.RED_WALL_BANNER);
        Bati.sign(c, 13, yg + 3, GATE, Direction.WEST, "banniere_imperiale", Blocks.RED_WALL_BANNER);
        Bati.ramp(c, site, 9, 13, yg, seed);
        if (Portail.declared(site))
        {
            // The logical plan declares the door here, on the plot's edge: wooden leaves across the gateway
            for (int x = 9; x <= 13; x++)
            {
                c.set(x, yg, GATE, Bati.PAVE_A.get());
                Brush.door(c, x, yg + 1, GATE, Direction.SOUTH, p.door(), x % 2 == 1);
            }
        }
    }
}
