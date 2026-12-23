package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * The street furniture and soft materials of the streets, squares and decorative corners: kit blocks (interregne:&lt;name&gt;)
 * with the vanilla stand-in the checks and the pictures see before the kit exists. Leaves are persistent: left alone they
 * would rot away.
 */
public final class Mats
{
    // Paving
    public static final Mat PAVE_B     = Mat.kit("pave_cite_b", Blocks.STONE_BRICKS);
    public static final Mat PAVE_PLACE = Mat.kit("pave_place", Blocks.SMOOTH_STONE);
    public static final Mat DALLE_QUAI = Mat.kit("dalle_quai", Blocks.POLISHED_ANDESITE);

    // Street furniture
    public static final Mat LANTERNE_RUE = Mat.kit("lanterne_rue", Blocks.LANTERN);
    public static final Mat BANC         = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
    public static final Mat JARDINIERE = Mat.kit("jardiniere", Blocks.FLOWERING_AZALEA);
    public static final Mat BORNE        = Mat.kit("borne", Blocks.STONE_BRICK_WALL);
    public static final Mat FONTAINE_BEC = Mat.kit("fontaine_bec", Blocks.STONE_BRICK_WALL);
    /** The same brass spout without its basin, a thread of water falling from it: for a spout that pours into a pool or a canal. */
    public static final Mat FONTAINE_BEC_SEUL = Mat.kit("fontaine_bec_seul", Blocks.STONE_BRICK_WALL);
    public static final Mat ETAL         = Mat.kit("etal_marche", Blocks.BARREL);
    public static final Mat TONNEAU      = Mat.kit("tonneau_couche", Blocks.BARREL);
    public static final Mat POT_GEANT    = Mat.kit("pot_geant", Blocks.FLOWER_POT);
    public static final Mat GIROUETTE    = Mat.kit("girouette", Blocks.LIGHTNING_ROD);
    public static final Mat MANNEQUIN    = Mat.kit("mannequin_armure", Blocks.IRON_BLOCK);
    public static final Mat BANNIERE     = Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
    /** The wall banner made big (2 blocks wide, 3 high), anchored on its middle cell: see {@link #grandeBanniere}. */
    public static final Mat BANNIERE_GRANDE = Mat.kit("banniere_imperiale_grande", Blocks.RED_WALL_BANNER);
    /** The cloth imperial banner, about 5 wide and 9 high under its block, waving (a block entity). */
    public static final Mat BANNIERE_TISSU  = Mat.kit("banniere_imperiale_tissu", Blocks.RED_WALL_BANNER);
    public static final Mat GEMME        = Mat.kit("gemme_geante", Blocks.AMETHYST_BLOCK);

    public static final Mat AUVENT_ROUGE = Mat.kit("auvent_raye_rouge", Blocks.RED_WOOL);
    public static final Mat AUVENT_BLEU  = Mat.kit("auvent_raye_bleu", Blocks.BLUE_WOOL);
    public static final Mat AUVENT_VERT  = Mat.kit("auvent_raye_vert", Blocks.GREEN_WOOL);

    public static final Mat CAISSE_POMMES   = Mat.kit("caisse_marchandises_pommes", Blocks.RED_TERRACOTTA);
    public static final Mat CAISSE_POISSONS = Mat.kit("caisse_marchandises_poissons", Blocks.LIGHT_BLUE_TERRACOTTA);
    public static final Mat CAISSE_TISSUS   = Mat.kit("caisse_marchandises_tissus", Blocks.MAGENTA_TERRACOTTA);
    public static final Mat CAISSE_LEGUMES  = Mat.kit("caisse_marchandises_legumes", Blocks.GREEN_TERRACOTTA);
    public static final Mat CAISSE_VIANDE   = Mat.kit("caisse_marchandises_viande", Blocks.PINK_TERRACOTTA);
    public static final Mat CAISSE_FROMAGES = Mat.kit("caisse_marchandises_fromages", Blocks.YELLOW_TERRACOTTA);
    public static final Mat CAISSE_PAINS    = Mat.kit("caisse_marchandises_pains", Blocks.ORANGE_TERRACOTTA);
    public static final Mat CAISSE_GRAIN    = Mat.kit("caisse_marchandises_grain", Blocks.HAY_BLOCK);
    public static final Mat CAISSE_OEUFS    = Mat.kit("caisse_marchandises_oeufs", Blocks.WHITE_TERRACOTTA);
    public static final Mat CAISSE_EPICES   = Mat.kit("caisse_marchandises_epices", Blocks.BROWN_TERRACOTTA);
    public static final Mat CAISSE_BAIES    = Mat.kit("caisse_marchandises_baies", Blocks.PURPLE_TERRACOTTA);

    // Soft materials
    public static final Mat FEUILLES_CHENE   = leaves(Blocks.OAK_LEAVES);
    public static final Mat FEUILLES_BOULEAU = leaves(Blocks.BIRCH_LEAVES);
    public static final Mat FEUILLES_SAULE   = leaves(Blocks.JUNGLE_LEAVES);
    public static final Mat FEUILLES_CERISIER = leaves(Blocks.CHERRY_LEAVES);
    public static final Mat FEUILLES_AZALEE  = leaves(Blocks.FLOWERING_AZALEA_LEAVES);
    public static final Mat HAIE             = leaves(Blocks.AZALEA_LEAVES);

    private Mats()
    {
    }

    /**
     * A brass spout turned toward {@code out}: without its basin where it pours into water (the cell under it), with it
     * elsewhere, where a basin is what catches the water (Duncan's point 18).
     */
    public static void bec(final Canvas c, final int x, final int y, final int z, final Direction out)
    {
        c.set(x, y, z, (versDansLEau(c, x, y, z) ? FONTAINE_BEC_SEUL : FONTAINE_BEC).facing(out));
    }

    public static boolean versDansLEau(final Canvas c, final int x, final int y, final int z)
    {
        // By the fluid itself, not its tag: tags are only bound once a world is loaded, and the checks build the city without one
        return c.get(x, y - 1, z).getFluidState().getType().isSame(Fluids.WATER);
    }

    /**
     * The big imperial banner with its middle cell at {@code (x, y, z)}, back to the wall, front toward {@code out}, when
     * there is room for it: a full wall behind its three rows, and the cells its model covers (a block above and below,
     * half a block on each side) still empty. Returns false and draws nothing otherwise: the caller then keeps its small
     * banner. The same rule is checked on the finished city by {@code CiteKitChecks.bannieresDegagees}.
     */
    public static boolean grandeBanniere(final Canvas c, final int x, final int y, final int z, final Direction out)
    {
        if (!placePourGrandeBanniere(c, x, y, z, out))
        {
            return false;
        }
        c.set(x, y, z, BANNIERE_GRANDE.facing(out));
        return true;
    }

    public static boolean placePourGrandeBanniere(final Canvas c, final int x, final int y, final int z, final Direction out)
    {
        final Direction side = out.getClockWise();
        for (int dy = -1; dy <= 1; dy++)
        {
            if (!c.get(x - out.getStepX(), y + dy, z - out.getStepZ()).canOcclude())
            {
                return false;
            }
            for (int dl = -1; dl <= 1; dl++)
            {
                if (!c.isAir(x + dl * side.getStepX(), y + dy, z + dl * side.getStepZ()))
                {
                    return false;
                }
            }
        }
        return true;
    }

    private static Mat leaves(final net.minecraft.world.level.block.Block block)
    {
        final BlockState s = block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        return Mat.of(s);
    }
}
