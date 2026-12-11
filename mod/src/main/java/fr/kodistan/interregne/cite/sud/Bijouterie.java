package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palette;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.kit.FoyerBlock.Effet;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The jeweller's (n° 23, concept 12): a narrow tower-house of white plaster and quartz, four storeys high under a flat
 * roof edged in gold, which carries the giant cut gem, sparkling. The ground floor's front is all glass in a gilded frame:
 * the cases of gems are seen from the street, either side of the door of 3 × 5. Inside, a chequered floor, glass cases
 * of gems along a long counter, a chandelier of crystals; upstairs, the goldsmith's bench.
 * <p>
 * Plot frame: 15 × 15, the house x 2…12, z 2…12 (its front wall at z = 12), the door x 6…8.
 */
public final class Bijouterie implements CiteStructure
{
    public static final String ID = "sud_bijouterie";

    private static final int X0 = 2;
    private static final int X1 = 12;
    private static final int ZB = 2;
    private static final int ZF = 12;
    private static final int DOOR_X = 7;
    private static final int DOOR_H = 5;

    private static final Block[] GEMS = {Blocks.DIAMOND_BLOCK, Blocks.EMERALD_BLOCK, Blocks.LAPIS_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.GOLD_BLOCK, Blocks.REDSTONE_BLOCK};

    @Override
    public int clearHeight()
    {
        return 30;
    }

    @Override
    public Baie baie()
    {
        return new Baie(3, DOOR_H);
    }

    @Override
    public List<Sample> samples()
    {
        return List.of(new Sample("bijouterie", 15, 15, 23));
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.canvas();
        final long seed = site.seed();
        final int yg = site.ground(7, ZF);
        final int f1 = yg + 6;
        final int f2 = yg + 10;
        final Palette p = Palettes.PIERRE_NOBLE.withPlaster(Palettes.CREPI_BLANC).withRoof(Palettes.ARDOISE).withTimber(Palettes.COLOMBAGE)
                            .withDoor(Palettes.PORTE_SOMBRE).withShutter(Palettes.VOLET_BLEU);

        Bati.yard(c, 0, 0, 14, 14, yg, seed);
        for (int x = 0; x < 15; x++)
        {
            for (int z = 0; z < ZB; z++)
            {
                if (Brush.noise(seed + 4, x, yg, z) < 0.6)
                {
                    Bati.flowerPatch(c, x, yg, z, seed);
                }
            }
        }

        // Walls: plaster over a quartz plinth, gold bands at each floor, quartz pilasters at the corners
        final int roof = f2 + 4;
        c.fill(X0, yg, ZB, X1, yg, ZF, Bati.PAVE_PLACE.get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, roof - 1, p.plaster().get());
            for (final int y : new int[] {f1, f2})
            {
                Brush.wall(c, w[0], w[1], w[2], w[3], y, y, Bati.CADRE_DORE.get());
            }
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, yg + 1, st(Blocks.QUARTZ_BRICKS));
        }
        for (final int x : new int[] {X0, X1})
        {
            for (final int z : new int[] {ZB, ZF})
            {
                for (int y = yg + 1; y < roof; y++)
                {
                    c.set(x, y, z, st(Blocks.QUARTZ_PILLAR));
                }
            }
        }
        for (final int y : new int[] {f1, f2})
        {
            c.fill(X0 + 1, y, ZB + 1, X1 - 1, y, ZF - 1, p.floor().get());
        }
        for (int x = X0 + 1; x < X1; x++)
        {
            for (int z = ZB + 1; z < ZF; z++)
            {
                c.set(x, yg, z, (x + z) % 2 == 0 ? st(Blocks.QUARTZ_BLOCK) : st(Blocks.POLISHED_BLACKSTONE));
            }
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, f1 - 1, ZF - 1);
        c.clear(X0 + 1, f1 + 1, ZB + 1, X1 - 1, f2 - 1, ZF - 1);
        c.clear(X0 + 1, f2 + 1, ZB + 1, X1 - 1, roof - 1, ZF - 1);
        // The flat roof, edged in gold
        c.fill(X0, roof, ZB, X1, roof, ZF, st(Blocks.SMOOTH_QUARTZ));
        Brush.wall(c, X0, ZB, X1, ZB, roof, roof, Bati.CADRE_DORE.get());
        Brush.wall(c, X0, ZF, X1, ZF, roof, roof, Bati.CADRE_DORE.get());
        Brush.wall(c, X0, ZB, X0, ZF, roof, roof, Bati.CADRE_DORE.get());
        Brush.wall(c, X1, ZB, X1, ZF, roof, roof, Bati.CADRE_DORE.get());

        // The glazed front: leaded glass in a gilded frame, the door of 3 × 5 in the middle
        for (int x = X0 + 1; x <= X1 - 1; x++)
        {
            final boolean door = Math.abs(x - DOOR_X) <= 1;
            for (int y = yg + 1; y <= yg + DOOR_H; y++)
            {
                c.set(x, y, ZF, door ? st(Blocks.AIR) : x == DOOR_X - 2 || x == DOOR_X + 2 ? Bati.CADRE_DORE.get() : Palettes.VITRE.get());
            }
        }
        Geant.put(c, "vantail_bois_3x5", DOOR_X, yg + 1, ZF, Direction.SOUTH);
        Brush.door(c, DOOR_X, yg + 1, ZF, Direction.SOUTH, p.door(), false);
        // Behind the glass, the cases of gems
        for (final int x : new int[] {3, 4, 10, 11})
        {
            vitrine(c, x, yg);
        }
        // Upper storeys: tall windows, away from the sign
        for (final int x : new int[] {3, 10})
        {
            Brush.window(c, x, f1 + 1, ZF, 2, 2, Direction.SOUTH, p, true, true);
            Brush.window(c, x, f2 + 1, ZF, 2, 2, Direction.SOUTH, p, true, false);
        }
        for (final int z : new int[] {4, 8})
        {
            Brush.window(c, X0, f1 + 1, z, 2, 2, Direction.WEST, p, true, false);
            Brush.window(c, X1, f1 + 1, z, 2, 2, Direction.EAST, p, true, false);
            Brush.window(c, X0, yg + 2, z, 2, 2, Direction.WEST, p, false, false);
            Brush.window(c, X1, yg + 2, z, 2, 2, Direction.EAST, p, false, false);
            Brush.window(c, X0, f2 + 1, z, 1, 2, Direction.WEST, p, false, false);
            Brush.window(c, X1, f2 + 1, z, 1, 2, Direction.EAST, p, false, false);
        }

        // The jeweller's sign over the door; the giant cut gem on the roof, sparkling
        Devanture.put(c, DOOR_X, yg + DOOR_H + 2, ZF + 1, Direction.SOUTH, "joaillier");
        // The name board just above the ring: x 5…9 of row yg + 9 is the only free run between the shutters and the upper windows
        Geant.put(c, "enseigne_bijouterie", DOOR_X, yg + DOOR_H + 4, ZF + 1, Direction.SOUTH);
        Geant.put(c, "gemme_taillee_geante", DOOR_X, roof + 1, 7, Direction.SOUTH);
        Bati.foyer(c, X0 - 1, roof + 6, 7, Effet.SCINTILLEMENT);
        Bati.foyer(c, X1 + 1, roof + 6, 7, Effet.SCINTILLEMENT);
        Bati.foyer(c, DOOR_X, roof + 12, 7, Effet.SCINTILLEMENT);

        // The yard: flowers in pots, two lamps on the street
        for (final int[] pot : new int[][] {{4, ZF + 1}, {10, ZF + 1}, {3, ZF + 1}, {11, ZF + 1}})
        {
            Bati.pot(c, pot[0], yg + 1, pot[1], seed);
        }
        Bati.streetLamp(c, 1, yg + 1, ZF + 2);
        Bati.streetLamp(c, 13, yg + 1, ZF + 2);

        interior(c, site, yg, f1, f2, seed);
        Bati.retain(c, site, yg, seed);
        Bati.ramp(c, site, DOOR_X - 1, DOOR_X + 1, yg, seed);
    }

    /** A case behind the glazed front: a velvet plinth, a gem, and a small giant gem on the two outer ones. */
    private static void vitrine(final Canvas c, final int x, final int yg)
    {
        c.set(x, yg + 1, ZF - 1, st(Blocks.RED_WOOL));
        c.set(x, yg + 2, ZF - 1, GEMS[x % GEMS.length].defaultBlockState());
        if (x == 3 || x == 11)
        {
            Bati.kit(c, x, yg + 3, ZF - 1, Direction.SOUTH, "gemme_geante", Blocks.AMETHYST_BLOCK);
        }
    }

    // ---------------------------------------------------------------- Interior

    private static void interior(final Canvas c, final Site site, final int yg, final int f1, final int f2, final long seed)
    {
        final int y = yg + 1;
        // The long glass counter: a case of gems under glass, the jeweller behind
        for (int x = 4; x <= 10; x++)
        {
            c.set(x, y, 6, st(Blocks.QUARTZ_BLOCK));
            // The jeweller's window stays open: a case two blocks high would hide him from every customer
            if (x < 6 || x > 8)
            {
                c.set(x, y + 1, 6, GEMS[x % GEMS.length].defaultBlockState());
                c.set(x, y + 2, 6, st(Blocks.GLASS));
            }
        }
        c.set(4, y + 1, 7, st(Blocks.RED_CARPET));
        site.vendor(7, y, 5, Direction.SOUTH, "joaillier");
        Spots.figurant(site, 7, y, 8, Direction.NORTH, "courtisan", "client-1");
        site.animal(9, y + 3, 6, "minecraft:cat", "chat");
        // The back wall: shelves of treasures in niches, a safe of iron
        for (int x = 5; x <= 11; x += 2)
        {
            c.set(x, y, ZB + 1, st(Blocks.QUARTZ_PILLAR));
            c.set(x, y + 1, ZB + 1, st(Blocks.SMOOTH_QUARTZ));
            c.set(x, y + 2, ZB + 1, GEMS[(x / 2) % GEMS.length].defaultBlockState());
            c.set(x, y + 3, ZB + 1, st(Blocks.GLASS));
        }
        c.set(X1 - 1, y, 4, st(Blocks.IRON_BLOCK));
        c.set(X1 - 1, y + 1, 4, st(Blocks.IRON_BLOCK));
        c.set(X1 - 1, y, 5, st(Blocks.IRON_BLOCK));
        c.set(X1 - 1, y + 1, 5, st(Blocks.IRON_BARS));
        // A red velvet carpet from the door to the counter and two armchairs
        for (int z = 7; z <= ZF - 1; z++)
        {
            if (z == ZF - 1)
            {
                continue;
            }
            for (int x = 6; x <= 8; x++)
            {
                c.set(x, y, z, st(Blocks.RED_CARPET));
            }
        }
        c.set(4, y, 10, Bati.stairs(Blocks.QUARTZ_STAIRS, Direction.WEST, false));
        c.set(10, y, 10, Bati.stairs(Blocks.QUARTZ_STAIRS, Direction.EAST, false));
        c.set(10, y, 9, st(Blocks.POTTED_BLUE_ORCHID));
        // Chandelier of crystals: amethyst on chains, candles
        Bati.hangLamp(c, 7, y + 3, 8, 1, Blocks.SOUL_LANTERN);
        c.set(7, y + 4, 8, st(Blocks.AMETHYST_BLOCK));
        for (final int x : new int[] {5, 9})
        {
            Bati.hangLamp(c, x, y + 3, 8, 1, Blocks.LANTERN);
        }
        // Stairs up along the west wall
        Brush.flight(c, X0 + 1, ZB + 1, yg, f1, Direction.SOUTH, Mat.of(Blocks.QUARTZ_STAIRS));
        // Upstairs: the goldsmith's bench, a table of tools, a bed
        final int u = f1 + 1;
        for (int x = 5; x <= 9; x++)
        {
            c.set(x, u, ZB + 1, st(Blocks.SPRUCE_PLANKS));
        }
        c.set(5, u + 1, ZB + 1, st(Blocks.ANVIL).setValue(net.minecraft.world.level.block.AnvilBlock.FACING, Direction.SOUTH));
        c.set(6, u + 1, ZB + 1, Bati.candle(Blocks.CANDLE, 2));
        c.set(7, u + 1, ZB + 1, st(Blocks.GOLD_BLOCK));
        c.set(8, u + 1, ZB + 1, st(Blocks.DIAMOND_BLOCK));
        c.set(9, u + 1, ZB + 1, st(Blocks.GRINDSTONE).setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,
          net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        c.set(11, u, 4, st(Blocks.SMITHING_TABLE));
        c.set(11, u, 5, st(Blocks.FURNACE).setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.WEST));
        Bati.table(c, 6, u, 8);
        Bati.chair(c, 5, u, 8, Direction.WEST);
        Bati.chair(c, 7, u, 8, Direction.EAST);
        c.set(11, u, 9, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        c.set(11, u, 8, Bati.face(Blocks.RED_BED, Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART,
          net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        Bati.hangLamp(c, 7, f2 - 3, 6, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 7, f2 - 3, 9, 1, Blocks.LANTERN);
        Bati.hangLamp(c, 7, f2 + 2, 7, 1, Blocks.LANTERN);
    }
}
