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
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The forge (n° 14): a tall gabled house of stone and timber on the street, with the smith's shop on its ground floor
 * (the smith behind his counter: paid repairs), and beside it an open lean-to where anyone may work for free: anvils, a
 * smithing table, a grindstone, a blast furnace, a quenching trough, under a brick hood whose chimney smokes. A heavy
 * anvil sign hangs over the street; a woodpile, barrels, a trough and a watch cat fill the yard.
 * <p>
 * Plot frame: 19 × 25, the house on the left (x 1…10), the lean-to on the right (x 11…17), the street at z = 24.
 */
public final class Forge implements CiteStructure
{
    public static final String ID = "sud_forge";

    private static final int X0 = 1;
    private static final int X1 = 10;
    private static final int ZB = 4;
    private static final int ZF = 19;

    @Override
    public int clearHeight()
    {
        return 34;
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("forge", 19, 25, 14));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(6, ZF);
        final int f1 = yg + 5;
        final int f2 = yg + 9;
        final int f3 = yg + 13;
        final Palette p = Palettes.COLOMBAGES.withRoof(Palettes.TUILE_ROUGE).withTimber(Palettes.COLOMBAGE_BRUN);

        yard(c, site, yg, seed);

        // House: stone ground floor, two timber storeys
        c.fill(X0, yg, ZB, X1, yg, ZF, p.base().get());
        Brush.stoneWall(c, X0, ZF, X1, ZF, yg + 1, yg + 4, p, seed);
        Brush.stoneWall(c, X0, ZB, X1, ZB, yg + 1, yg + 4, p, seed);
        Brush.stoneWall(c, X0, ZB, X0, ZF, yg + 1, yg + 4, p, seed);
        Brush.stoneWall(c, X1, ZB, X1, ZF, yg + 1, yg + 4, p, seed);
        for (final int[] storey : new int[][] {{f1, f2}, {f2, f3}})
        {
            Brush.timberWall(c, X0, ZF, X1, ZF, storey[0], storey[1], Timber.CROIX, p);
            Brush.timberWall(c, X0, ZB, X1, ZB, storey[0], storey[1], Timber.CROIX, p);
            Brush.timberWall(c, X0, ZB, X0, ZF, storey[0], storey[1], Timber.CHEVRONS, p);
            Brush.timberWall(c, X1, ZB, X1, ZF, storey[0], storey[1], Timber.CHEVRONS, p);
        }
        for (final int y : new int[] {yg, f1, f2, f3})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, y == yg ? Bati.PAVE_PLACE.get() : p.floor().get());
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);
        c.clear(X0 + 1, f2 + 1, ZB + 1, X1 - 1, f3 - 1, ZF - 1);

        // Openings: door at the left of the front, a barred window for the shop, windows above, flower boxes
        Brush.door(c, 3, yg + 1, ZF, Direction.SOUTH, p.door(), false);
        Brush.window(c, 6, yg + 2, ZF, 3, 2, Direction.SOUTH, p, true, false);
        for (final int x : new int[] {6, 7, 8})
        {
            c.set(x, yg + 2, ZF, st(Blocks.IRON_BARS));
            c.set(x, yg + 3, ZF, st(Blocks.IRON_BARS));
        }
        for (final int y : new int[] {f1 + 1, f2 + 1})
        {
            Brush.window(c, 2, y, ZF, 2, 2, Direction.SOUTH, p, true, y == f1 + 1);
            Brush.window(c, 7, y, ZF, 2, 2, Direction.SOUTH, p, true, y == f1 + 1);
            for (final int z : new int[] {8, 13, 17})
            {
                Brush.window(c, X0, y, z, 1, 2, Direction.WEST, p, false, false);
            }
            Brush.window(c, 4, y, ZB, 2, 2, Direction.NORTH, p, true, false);
        }
        Brush.window(c, X0, yg + 2, 8, 1, 2, Direction.WEST, p, false, false);
        Brush.window(c, X0, yg + 2, 13, 1, 2, Direction.WEST, p, false, false);
        Brush.wallLantern(c, 5, yg + 3, ZF, Direction.SOUTH, p);

        // Roof, the gable on the street
        Brush.roof(c, X0, ZB, X1, ZF, f3, RoofKind.PIGNON_Z, 1, 1, p.roof(), p.plaster());
        gableTimber(c, f3, p);
        // A loading hatch under the ridge with a hoist beam, the smith's sign over the street
        c.set(5, f3 + 3, ZF, p.window().get());
        c.set(5, f3 + 4, ZF, p.window().get());
        Devanture.put(c, 5, f2 + 1, ZF + 1, Direction.SOUTH, "forgeron");
        // Chimney of the house, at the back
        for (int y = f3; y <= f3 + 8; y++)
        {
            c.set(X0 + 2, y, ZB + 1, Palettes.CHEMINEE.get());
        }
        c.set(X0 + 2, f3 + 9, ZB + 1, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                        .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));

        leanTo(c, site, yg, p, seed);
        interior(c, site, yg, f1, f2, f3, p, seed);
        Bati.ramp(c, site, 1, 8, yg, seed);
        Bati.ramp(c, site, 11, 17, yg, seed);
        // The plot's gate on its edge, where the logical plan declares the door (the building stands back behind its yard)
        if (Portail.declared(site))
        {
            Portail.gate(site, c, Portail.declaredX(site), 1, yg, p.door(), p.timber().axis(Direction.Axis.Y), Bati.PAVE_A.get(), st(Blocks.SPRUCE_FENCE));
        }
    }

    /** Posts and a collar beam over the plaster of the street gable. */
    private static void gableTimber(final Canvas c, final int yTop, final Palette p)
    {
        for (final int x : Brush.posts(X1 - X0 + 1))
        {
            for (int y = yTop + 1; y < yTop + 9; y++)
            {
                if (c.get(X0 + x, y, ZF).is(p.plaster().get().getBlock()))
                {
                    c.set(X0 + x, y, ZF, p.timber().axis(Direction.Axis.Y));
                }
            }
        }
        for (int x = X0; x <= X1; x++)
        {
            if (c.get(x, yTop + 2, ZF).is(p.plaster().get().getBlock()))
            {
                c.set(x, yTop + 2, ZF, p.timber().axis(Direction.Axis.X));
            }
        }
    }

    // ---------------------------------------------------------------- The open forge

    private static void leanTo(final Canvas c, final Site site, final int yg, final Palette p, final long seed)
    {
        final int xo = 17;
        final int xi = 11;
        final int z0 = 8;
        final int z1 = ZF;
        final int top = yg + 5;
        final Mat roof = Palettes.TUILE_BRUNE.stairs();
        final Mat stone = Palettes.PIERRE;
        // Floor of the yard under the lean-to
        c.fill(xi, yg, z0, xo, yg, z1, st(Blocks.STONE_BRICKS));
        for (int x = xi; x <= xo; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                if (Brush.noise(seed, x, yg, z) < 0.3)
                {
                    c.set(x, yg, z, st(Blocks.CRACKED_STONE_BRICKS));
                }
            }
        }
        // Back wall, up to the underside of the roof
        for (int x = xi; x <= xo; x++)
        {
            for (int y = yg + 1; y <= top + (xo - x) - 1; y++)
            {
                c.set(x, y, z0, Brush.noise(seed, x, y, z0) < 0.25 ? p.baseAlt().get() : p.base().get());
            }
        }
        // Posts along the open sides, beams between them
        for (final int[] post : new int[][] {{xo, z0 + 1}, {xo, 12}, {xo, 16}, {xo, z1}, {xi + 3, z1}})
        {
            final int h = top + (xo - post[0]);
            for (int y = yg + 1; y <= h - 1; y++)
            {
                c.set(post[0], y, post[1], Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.Y));
            }
        }
        // The shed roof climbs toward the house wall
        for (int x = xo; x >= xi; x--)
        {
            final int y = top + (xo - x);
            for (int z = z0 - 1; z <= z1; z++)
            {
                c.set(x, y, z, roof.stairs(Direction.WEST, false));
                c.roof(x, y, z);
                c.setIfAir(x, y - 1, z, roof.stairs(Direction.EAST, true));
                if (x == xo)
                {
                    c.setIfAir(x + 1, y - 1, z, roof.stairs(Direction.WEST, false));
                }
            }
            // The beam under the eave, over the posts
            for (int z = z0; z <= z1; z++)
            {
                c.setIfAir(x, y - 1, z, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.Z));
            }
        }
        for (final int z : new int[] {z0 - 1, z1})
        {
            c.set(xo, top - 1, z, st(Blocks.DARK_OAK_FENCE));
        }
        // The hearth: stone hood, embers, a chimney through the roof, smoking
        c.fill(13, yg + 1, z0 + 1, 15, yg + 1, z0 + 1, st(Blocks.STONE_BRICKS));
        c.set(14, yg + 2, z0 + 1, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                    .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));
        c.set(13, yg + 2, z0 + 1, st(Blocks.MAGMA_BLOCK));
        c.set(15, yg + 2, z0 + 1, st(Blocks.MAGMA_BLOCK));
        c.set(12, yg + 1, z0 + 1, Bati.face(Blocks.BLAST_FURNACE, Direction.SOUTH));
        c.set(16, yg + 1, z0 + 1, Bati.face(Blocks.FURNACE, Direction.SOUTH));
        c.set(12, yg + 1, z0 + 2, Bati.slab(Blocks.STONE_BRICK_SLAB, true));
        c.set(14, yg + 3, z0 + 1, Bati.stairs(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, true));
        c.set(13, yg + 3, z0 + 1, Bati.stairs(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, true));
        c.set(15, yg + 3, z0 + 1, Bati.stairs(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, true));
        for (int y = yg + 3; y <= yg + 12; y++)
        {
            c.set(14, y, z0, Palettes.CHEMINEE.get());
        }
        c.set(14, yg + 13, z0, st(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                                 .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, false));
        // Free-to-use workshop: anvils, smithing table, grindstone, crafting table, quenching cauldron, a coal bin
        c.set(13, yg + 1, 12, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.EAST));
        c.set(15, yg + 1, 12, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.EAST));
        c.set(14, yg + 1, 12, st(Blocks.IRON_BLOCK));
        c.set(14, yg + 2, 12, Bati.candle(Blocks.CANDLE, 2));
        c.set(16, yg + 1, 15, st(Blocks.SMITHING_TABLE));
        c.set(16, yg + 1, 16, st(Blocks.GRINDSTONE));
        c.set(16, yg + 1, 17, st(Blocks.CRAFTING_TABLE));
        c.set(12, yg + 1, 17, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        c.set(12, yg + 1, 16, Bati.face(Blocks.BARREL, Direction.UP));
        c.set(12, yg + 2, 16, st(Blocks.COAL_BLOCK));
        c.set(12, yg + 1, 9 + 4, st(Blocks.COAL_BLOCK));
        // Tools on the back wall: chains with iron bars for tongs and hammers
        for (final int x : new int[] {11, 12, 16, 17})
        {
            c.set(x, yg + 3, z0 + 1, st(Blocks.CHAIN).setValue(net.minecraft.world.level.block.ChainBlock.AXIS, Direction.Axis.Y));
            c.set(x, yg + 2, z0 + 1, st(Blocks.IRON_BARS));
        }
        Bati.hangLamp(c, 12, yg + 5, 14, 3, Blocks.LANTERN);
        Bati.hangLamp(c, 16, yg + 3, 11, 1, Blocks.LANTERN);
    }

    // ---------------------------------------------------------------- House interior

    private static void interior(final Canvas c, final Site site, final int yg, final int f1, final int f2, final int f3, final Palette p, final long seed)
    {
        final int y = yg + 1;
        // Shop: the smith behind a counter, a rack of wares on the back wall
        for (int x = 3; x <= 9; x++)
        {
            c.set(x, y, 12, st(Blocks.DARK_OAK_PLANKS));
            c.set(x, y + 1, 12, Bati.slab(Blocks.SMOOTH_STONE_SLAB, false));
        }
        c.set(4, y + 1, 12, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.SOUTH));
        c.set(8, y + 1, 12, Bati.candle(Blocks.CANDLE, 3));
        site.vendor(6, y, 11, Direction.SOUTH, "forgeron");
        Spots.figurant(site, 6, y, 14, Direction.NORTH, "ouvrier", "client-1");
        Spots.figurant(site, 6 + 2, y, 15, Direction.NORTH, "passant", "client-2");
        site.animal(9, y + 2, 12, "minecraft:cat", "chat");
        for (int x = 3; x <= 9; x += 2)
        {
            Bati.kit(c, x, y, ZB + 1, Direction.SOUTH, "mannequin_armure", Blocks.IRON_BARS);
        }
        for (int x = 4; x <= 8; x += 2)
        {
            c.set(x, y, ZB + 1, st(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,
              net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
            c.set(x, y + 1, ZB + 1, st(Blocks.IRON_BARS));
        }
        c.set(X0 + 1, y, 10, Bati.face(Blocks.BARREL, Direction.UP));
        c.set(X0 + 1, y, 9, Bati.face(Blocks.BARREL, Direction.UP));
        c.set(X1 - 1, y, 6, st(Blocks.CHEST).setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.WEST));
        Bati.hangLamp(c, 6, yg + 3, 14, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 5, yg + 3, 8, 1, Blocks.LANTERN);
        // Stairs, as in the town houses: alternate sides so a landing never sits over a hole
        final Mat stairs = Mat.of(Blocks.SPRUCE_STAIRS);
        Brush.flight(c, X0 + 1, ZB + 3, yg, f1, Direction.SOUTH, stairs);
        Brush.flight(c, X1 - 1, ZB + 3, f1, f2, Direction.SOUTH, stairs);
        // Upper floors: a bed, a table, books and a chest each
        for (final int fy : new int[] {f1 + 1, f2 + 1})
        {
            c.set(X1 - 1, fy, ZF - 1, st(Blocks.BOOKSHELF));
            c.set(X1 - 1, fy + 1, ZF - 1, st(Blocks.BOOKSHELF));
            Bati.table(c, 5, fy, 14);
            Bati.chair(c, 4, fy, 14, Direction.WEST);
            Bati.chair(c, 6, fy, 14, Direction.EAST);
            c.set(X0 + 1, fy, ZF - 2, st(Blocks.CHEST).setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.EAST));
            Bati.hangLamp(c, 6, fy + 2, 11, 1, Blocks.LANTERN);
        }
        c.set(8, f1 + 1, 8, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        c.set(8, f1 + 1, 7, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        c.set(5, f2 + 1, 8, st(Blocks.LOOM));
        c.set(6, f2 + 1, 8, st(Blocks.CRAFTING_TABLE));
            }

    // ---------------------------------------------------------------- Yard

    private static void yard(final Canvas c, final Site site, final int yg, final long seed)
    {
        Bati.yard(c, 0, 0, 18, 24, yg, seed);
        // Grass and flowers along the back and the west edge
        for (int x = 0; x < 19; x++)
        {
            for (int z = 0; z < 25; z++)
            {
                final boolean backYard = z < ZB - 0 && x < 19 || x == 0 && z < ZF || x == 18;
                if (backYard && Brush.noise(seed + 4, x, yg, z) < 0.55)
                {
                    Bati.flowerPatch(c, x, yg, z, seed);
                }
            }
        }
        // Front: a trough, a woodpile, barrels, a bench and two lamps
        for (int x = 13; x <= 16; x++)
        {
            c.set(x, yg + 1, 23, st(Blocks.SPRUCE_PLANKS));
            c.set(x, yg + 2, 23, st(Blocks.WATER_CAULDRON).setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        }
        for (int x = 1; x <= 4; x++)
        {
            for (int h = 0; h < 2; h++)
            {
                c.set(x, yg + 1 + h, 1, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
                c.set(x, yg + 1 + h, 2, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
            }
        }
        c.set(1, yg + 3, 1, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
        c.set(1, yg + 3, 2, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
        c.set(2, yg + 3, 1, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
        c.set(2, yg + 3, 2, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
        c.set(9, yg + 1, 22, Bati.TONNEAU.facing(Direction.EAST));
        c.set(10, yg + 1, 22, Bati.TONNEAU.facing(Direction.EAST));
        c.set(10, yg + 1, 21, Bati.face(Blocks.BARREL, Direction.UP));
        c.set(1, yg + 1, 21, Bati.BANC.stairs(Direction.NORTH, false));
        Bati.streetLamp(c, 0, yg + 1, 21);
        Bati.streetLamp(c, 11, yg + 1, 23);
        c.set(17, yg + 1, 22, st(Blocks.HAY_BLOCK));
    }
}
