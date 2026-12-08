package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.build.Mat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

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
    public static final Mat ETAL         = Mat.kit("etal_marche", Blocks.BARREL);
    public static final Mat TONNEAU      = Mat.kit("tonneau_couche", Blocks.BARREL);
    public static final Mat POT_GEANT    = Mat.kit("pot_geant", Blocks.FLOWER_POT);
    public static final Mat GIROUETTE    = Mat.kit("girouette", Blocks.LIGHTNING_ROD);
    public static final Mat MANNEQUIN    = Mat.kit("mannequin_armure", Blocks.IRON_BLOCK);
    public static final Mat BANNIERE     = Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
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

    private static Mat leaves(final net.minecraft.world.level.block.Block block)
    {
        final BlockState s = block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        return Mat.of(s);
    }
}
