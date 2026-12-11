package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Brush.RoofKind;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.Spots;
import fr.kodistan.interregne.cite.kit.FoyerBlock.Effet;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;

import java.util.List;

import static fr.kodistan.interregne.cite.sud.Bati.st;

/**
 * The forge (n° 14, concept 5): a low massive building of black stone under a slate roof, a great open bay on the street
 * where the lit hearth shows, and a square chimney of dark brick that rises 22 blocks, smoking and spitting sparks. The
 * giant anvil and its hammer stand on a console over the bay. One goes in through the bay, level with the street: the
 * smith behind his counter (paid repairs) and, all around the hearth, anvils, a grindstone, a smithing table and a quenching
 * trough free to use. Along the east flank, a wooden signboard on two posts reads « FORGE » to the alley beside the forge
 * (cite-retouches-2, turned in cite-retouches-3).
 * <p>
 * Plot frame: 19 × 25, the building x 1…17, z 7…20, the bay x 4…15 in its front wall, the signboard x 18, z 16…19 facing east, the
 * chimney x 12…16, z 4…8 through the back wall, the street at z = 24.
 */
public final class Forge implements CiteStructure
{
    public static final String ID = "sud_forge";

    private static final int X0 = 1;
    private static final int X1 = 17;
    private static final int ZB = 7;
    private static final int ZF = 20;
    /** The bay: 12 wide (x BX0…BX1), 6 high. */
    private static final int BX0 = 4;
    private static final int BX1 = 15;
    private static final int BAY_H = 6;
    private static final int WALL_H = 8;
    /** The chimney, 5 × 5, rising 22 blocks. */
    private static final int CX0 = 12;
    private static final int CZ0 = 4;
    private static final int CHIMNEY_H = 22;
    /** The signboard on the east flank, x 18, z SIGN_Z0 … SIGN_Z0 + 3. */
    private static final int SIGN_Z0 = 16;

    @Override
    public int clearHeight()
    {
        return 30;
    }

    @Override
    public boolean entreeOuverte()
    {
        return true;
    }

    @Override
    public Baie baie()
    {
        return new Baie(BX1 - BX0 + 1, BAY_H);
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
        final int yg = site.ground(9, ZF);
        final int top = yg + WALL_H;

        yard(c, yg, seed);

        // Low black-stone walls, a stone floor
        c.fill(X0, yg, ZB, X1, yg, ZF, Palettes.PIERRE.get());
        for (final int[] w : new int[][] {{X0, ZF, X1, ZF}, {X0, ZB, X1, ZB}, {X0, ZB, X0, ZF}, {X1, ZB, X1, ZF}})
        {
            Brush.wall(c, w[0], w[1], w[2], w[3], yg + 1, top, Bati.PIERRE_NOIRE.get());
        }
        c.clear(X0 + 1, yg + 1, ZB + 1, X1 - 1, top, ZF - 1);
        // The bay, open on the hearth
        c.clear(BX0, yg + 1, ZF, BX1, yg + BAY_H, ZF);
        // Small barred windows on the flanks
        for (final int z : new int[] {10, 15})
        {
            for (final int x : new int[] {X0, X1})
            {
                c.set(x, yg + 3, z, st(Blocks.IRON_BARS));
                c.set(x, yg + 4, z, st(Blocks.IRON_BARS));
            }
        }

        // Slate roof, ridge along the street, gables of the same black stone
        Brush.roof(c, X0, ZB, X1, ZF, top + 1, RoofKind.PIGNON_X, 0, 1, Palettes.ARDOISE, Bati.PIERRE_NOIRE);
        // Two tie beams across the hall, to hang the lamps from
        for (final int z : new int[] {12, 16})
        {
            for (int x = X0 + 1; x <= X1 - 1; x++)
            {
                c.set(x, top, z, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
            }
        }

        chimney(c, yg);
        console(c, yg, top);
        interior(c, site, yg, top);
        Bati.ramp(c, site, X0, X1, yg, seed);
    }

    /** The chimney through the back wall: dark brick, the hearth open at its foot inside, smoke and sparks at the top. */
    private static void chimney(final Canvas c, final int yg)
    {
        final int yTop = yg + CHIMNEY_H;
        c.fill(CX0, yg, CZ0, CX0 + 4, yg, CZ0 + 4, Bati.BRIQUE_SOMBRE.get());
        c.fill(CX0, yg + 1, CZ0, CX0 + 4, yTop, CZ0 + 4, Bati.BRIQUE_SOMBRE.get());
        // A cap of black stone
        for (int x = CX0; x <= CX0 + 4; x++)
        {
            for (int z = CZ0; z <= CZ0 + 4; z++)
            {
                if (x == CX0 || x == CX0 + 4 || z == CZ0 || z == CZ0 + 4)
                {
                    c.set(x, yTop, z, Bati.PIERRE_NOIRE.get());
                }
            }
        }
        // The hearth: a niche in the chimney's inner face, embers and fire
        final int zf = CZ0 + 4;
        c.clear(CX0 + 1, yg + 1, zf, CX0 + 3, yg + 3, zf);
        c.set(CX0 + 1, yg + 1, zf, st(Blocks.MAGMA_BLOCK));
        c.set(CX0 + 3, yg + 1, zf, st(Blocks.MAGMA_BLOCK));
        c.set(CX0 + 2, yg + 1, zf, st(Blocks.CAMPFIRE).setValue(CampfireBlock.LIT, true).setValue(CampfireBlock.SIGNAL_FIRE, false));
        Bati.foyer(c, CX0 + 2, yg + 2, zf + 1, Effet.ETINCELLES);
        // Smoke above the flue, sparks around it
        Bati.foyer(c, CX0 + 2, yTop + 1, CZ0 + 2, Effet.FUMEE);
        Bati.foyer(c, CX0 + 1, yTop + 1, CZ0 + 1, Effet.ETINCELLES);
        Bati.foyer(c, CX0 + 3, yTop + 1, CZ0 + 3, Effet.ETINCELLES);
    }

    /**
     * The console over the bay: a ledge of dark brick out from the eaves of the front wall, on three corbels, with the
     * giant anvil on it, its back on the eaves, and the hammer lying across the anvil, its head out over the street.
     * <p>
     * From the street right in front of the bay one looks up at the console's underside: the anvil and the hammer each
     * reach one row past what bears them, so that row is seen from below (CiteSignsTest, rule 3).
     */
    private static void console(final Canvas c, final int yg, final int top)
    {
        for (int x = BX0; x <= BX1 - 1; x++)
        {
            for (int z = ZF + 1; z <= ZF + 2; z++)
            {
                c.set(x, top + 1, z, Bati.BRIQUE_SOMBRE.get());
            }
        }
        for (final int x : new int[] {BX0, (BX0 + BX1 - 1) / 2, BX1 - 1})
        {
            c.set(x, top, ZF + 1, Palettes.ARDOISE.stairs().stairs(Direction.NORTH, true));
        }
        // The anvil: 11 × 4 × 4, centred on the bay, from the eaves (z = ZF) to one row past the console
        Geant.put(c, "enclume_geante", 9, top + 2, ZF + 1, Direction.SOUTH);
        // The hammer: 7 × 2 × 2, on the anvil's top, one row past its face
        Geant.put(c, "marteau_geant", 9, top + 6, ZF + 3, Direction.SOUTH);
        // The smith's own sign beside the bay
        Devanture.put(c, BX1 + 1, yg + BAY_H, ZF + 1, Direction.SOUTH, "forgeron");
        // The signboard on the ground along the east flank, its face toward the alley that comes up beside the forge
        // (cite-retouches-3, Duncan's capture 4). Turned on the spot it would press its painted face against the front
        // wall; here two free cells stand before its face and the street lamp at z 22 is two rows away
        Geant.put(c, "ecriteau_forge", X1 + 1, yg + 1, SIGN_Z0, Direction.EAST);
    }

    // ---------------------------------------------------------------- Inside

    private static void interior(final Canvas c, final Site site, final int yg, final int top)
    {
        final int y = yg + 1;
        // Free to use: three anvils round the hearth, a grindstone, a smithing table, a blast furnace, a quenching trough
        for (final int x : new int[] {7, 10, 13})
        {
            c.set(x, y, 13, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.EAST));
        }
        c.set(16, y, 11, st(Blocks.SMITHING_TABLE));
        c.set(16, y, 13, st(Blocks.GRINDSTONE).setValue(GrindstoneBlock.FACE, AttachFace.FLOOR));
        c.set(16, y, 15, st(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
        c.set(16, y, 16, st(Blocks.CRAFTING_TABLE));
        c.set(11, y, ZB + 1, Bati.face(Blocks.BLAST_FURNACE, Direction.SOUTH));
        c.set(10, y, ZB + 1, Bati.face(Blocks.FURNACE, Direction.SOUTH));
        c.set(9, y, ZB + 1, st(Blocks.COAL_BLOCK));
        c.set(9, y + 1, ZB + 1, Bati.face(Blocks.BARREL, Direction.UP));
        // Tongs and hammers hung on the back wall
        for (final int x : new int[] {3, 5, 7})
        {
            c.set(x, y + 2, ZB + 1, st(Blocks.CHAIN).setValue(net.minecraft.world.level.block.ChainBlock.AXIS, Direction.Axis.Y));
            c.set(x, y + 1, ZB + 1, st(Blocks.IRON_BARS));
        }
        // The shop: the smith behind his counter on the west side, his wares on mannequins
        for (int x = X0 + 1; x <= 6; x++)
        {
            c.set(x, y, 10, st(Blocks.DARK_OAK_PLANKS));
            c.set(x, y + 1, 10, Bati.slab(Blocks.SMOOTH_STONE_SLAB, false));
        }
        c.set(3, y + 1, 10, st(Blocks.ANVIL).setValue(AnvilBlock.FACING, Direction.SOUTH));
        c.set(6, y + 1, 10, Bati.candle(Blocks.CANDLE, 3));
        site.vendor(4, y, 9, Direction.SOUTH, "forgeron");
        Spots.figurant(site, 4, y, 12, Direction.NORTH, "ouvrier", "client-1");
        Spots.figurant(site, 6, y, 16, Direction.NORTH, "passant", "client-2");
        site.animal(2, y + 2, 10, "minecraft:cat", "chat");
        for (final int z : new int[] {14, 17})
        {
            Bati.kit(c, X0 + 1, y, z, Direction.EAST, "mannequin_armure", Blocks.IRON_BARS);
        }
        c.set(X0 + 1, y, 19, Bati.face(Blocks.BARREL, Direction.UP));
        // Lamps from the tie beams
        for (final int[] l : new int[][] {{5, 12}, {13, 12}, {5, 16}, {13, 16}})
        {
            Bati.hangLamp(c, l[0], top - 2, l[1], 1, Blocks.LANTERN);
        }
    }

    // ---------------------------------------------------------------- Yard

    private static void yard(final Canvas c, final int yg, final long seed)
    {
        Bati.yard(c, 0, 0, 18, 24, yg, seed);
        // Grass and flowers behind and on the west side
        for (int x = 0; x < 19; x++)
        {
            for (int z = 0; z < ZB; z++)
            {
                final boolean chimney = x >= CX0 && x <= CX0 + 4 && z >= CZ0;
                if (!chimney && Brush.noise(seed + 4, x, yg, z) < 0.55)
                {
                    Bati.flowerPatch(c, x, yg, z, seed);
                }
            }
        }
        // A woodpile at the back
        for (int x = 1; x <= 4; x++)
        {
            for (int h = 0; h < 2; h++)
            {
                c.set(x, yg + 1 + h, 1, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
                c.set(x, yg + 1 + h, 2, Palettes.COLOMBAGE_BRUN.axis(Direction.Axis.X));
            }
        }
        // Coal and iron by the side door of the yard, two lamps by the street
        c.set(X1 + 1, yg + 1, 9, st(Blocks.COAL_BLOCK));
        c.set(X1 + 1, yg + 1, 10, Bati.face(Blocks.BARREL, Direction.UP));
        c.set(X1 + 1, yg + 1, 11, st(Blocks.HAY_BLOCK));
        Bati.streetLamp(c, 0, yg + 1, 22);
        Bati.streetLamp(c, 18, yg + 1, 22);
    }
}
