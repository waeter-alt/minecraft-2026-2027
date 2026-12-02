package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.build.Palette.Roof;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

import java.util.List;

/**
 * The city's named materials. Each kit block is asked for by its id (interregne:&lt;name&gt;) with a vanilla stand-in, so the
 * city builds before the kit exists and switches to it by itself once it does. A kit block under another name: change
 * the name here, nowhere else.
 */
public final class Palettes
{
    // Roofs: red dominates, slate and brown for variety, violet for the mage's tower
    public static final Roof TUILE_ROUGE   = new Roof(Mat.kit("tuile_rouge_escalier", Blocks.BRICK_STAIRS), Mat.kit("tuile_rouge_dalle", Blocks.BRICK_SLAB),
      Mat.kit("tuile_rouge", Blocks.BRICKS));
    public static final Roof TUILE_SOMBRE  = new Roof(Mat.kit("tuile_rouge_sombre_escalier", Blocks.RED_NETHER_BRICK_STAIRS),
      Mat.kit("tuile_rouge_sombre_dalle", Blocks.RED_NETHER_BRICK_SLAB), Mat.kit("tuile_rouge_sombre", Blocks.RED_NETHER_BRICKS));
    public static final Roof ARDOISE       = new Roof(Mat.kit("tuile_ardoise_escalier", Blocks.DEEPSLATE_TILE_STAIRS), Mat.kit("tuile_ardoise_dalle", Blocks.DEEPSLATE_TILE_SLAB),
      Mat.kit("tuile_ardoise", Blocks.DEEPSLATE_TILES));
    public static final Roof TUILE_BRUNE   = new Roof(Mat.kit("tuile_brune_escalier", Blocks.SPRUCE_STAIRS), Mat.kit("tuile_brune_dalle", Blocks.SPRUCE_SLAB),
      Mat.kit("tuile_brune", Blocks.SPRUCE_PLANKS));
    public static final Roof TUILE_VIOLETTE = new Roof(Mat.kit("tuile_violette_escalier", Blocks.PURPUR_STAIRS), Mat.kit("tuile_violette_dalle", Blocks.PURPUR_SLAB),
      Mat.kit("tuile_violette", Blocks.PURPUR_BLOCK));

    // Plasters
    public static final Mat CREPI_CREME = Mat.kit("crepi_creme", Blocks.WHITE_TERRACOTTA);
    public static final Mat CREPI_BLANC = Mat.kit("crepi_blanc", Blocks.CALCITE);
    public static final Mat CREPI_OCRE  = Mat.kit("crepi_ocre", Blocks.SMOOTH_SANDSTONE);

    // Wood
    public static final Mat COLOMBAGE       = Mat.kit("colombage_droit", Blocks.STRIPPED_DARK_OAK_LOG);
    public static final Mat COLOMBAGE_BRUN  = Mat.kit("colombage_brun", Blocks.STRIPPED_SPRUCE_LOG);
    public static final Mat PLANCHER        = Mat.kit("plancher", Blocks.SPRUCE_PLANKS);

    // Stone
    public static final Mat PIERRE        = Mat.kit("pierre_taillee", Blocks.STONE_BRICKS);
    public static final Mat PIERRE_USEE   = Mat.kit("soubassement_pierre_moussue", Blocks.MOSSY_STONE_BRICKS);
    public static final Mat PIERRE_CHAINE = Mat.kit("pierre_chainage", Blocks.POLISHED_ANDESITE);
    public static final Mat PAVE          = Mat.kit("pave_cite_a", Blocks.COBBLESTONE);

    // Openings
    public static final Mat VITRE        = Mat.kit("vitre_plombee", Blocks.GLASS_PANE);
    public static final Mat PORTE        = Mat.kit("porte_cloutee", Blocks.SPRUCE_DOOR);
    public static final Mat PORTE_SOMBRE = Mat.kit("porte_sombre", Blocks.DARK_OAK_DOOR);
    public static final Mat VOLET        = Mat.kit("volet", Blocks.SPRUCE_TRAPDOOR);
    public static final Mat VOLET_VERT   = Mat.kit("volet_vert", Blocks.WARPED_TRAPDOOR);
    public static final Mat VOLET_ROUGE  = Mat.kit("volet_rouge", Blocks.MANGROVE_TRAPDOOR);
    public static final Mat VOLET_BLEU   = Mat.kit("volet_bleu", Blocks.OAK_TRAPDOOR);

    // Small things
    public static final Mat RAMBARDE   = Mat.kit("rambarde", Blocks.DARK_OAK_FENCE);
    public static final Mat CHEMINEE   = Mat.kit("brique_cheminee", Blocks.BRICKS);
    public static final Mat LANTERNE   = Mat.kit("lanterne", Blocks.LANTERN);
    // The kit lantern hangs on its chain: for under a beam or a ceiling; standing ones stay the vanilla lantern
    public static final Mat LANTERNE_SUSPENDUE = Mat.kit("lanterne_suspendue", Blocks.LANTERN);
    // Leaves left to themselves would rot away: persistent ones stay
    public static final Mat JARDINIERE = Mat.kit("jardiniere", Mat.of(Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)));
    public static final Mat HAIE       = Mat.kit("haie", Mat.of(Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)));

    /**
     * The timber-framed house of the plan's south and west quarters: cream plaster, dark timbers, stone ground floor, red
     * tiles.
     */
    public static final Palette COLOMBAGES = new Palette(CREPI_CREME, COLOMBAGE, PIERRE, PIERRE_USEE, PIERRE_CHAINE, PLANCHER, VITRE, PORTE, VOLET, RAMBARDE,
      CHEMINEE, TUILE_ROUGE);

    /**
     * A sturdier stone building (bank, guild hall): stone walls with timber upper floors, slate roof.
     */
    public static final Palette PIERRE_NOBLE = new Palette(CREPI_BLANC, COLOMBAGE, PIERRE, PIERRE_USEE, PIERRE_CHAINE, PLANCHER, VITRE, PORTE_SOMBRE, VOLET,
      RAMBARDE, PIERRE, ARDOISE);

    /** Roofs, from the most common: red three times out of five. */
    public static final List<Roof> TOITS_MAISONS = List.of(TUILE_ROUGE, TUILE_ROUGE, TUILE_SOMBRE, TUILE_ROUGE, ARDOISE, TUILE_BRUNE, TUILE_ROUGE);
    public static final List<Mat>  CREPIS        = List.of(CREPI_CREME, CREPI_CREME, CREPI_BLANC, CREPI_OCRE, CREPI_CREME, CREPI_BLANC);
    public static final List<Mat>  VOLETS        = List.of(VOLET, VOLET_VERT, VOLET_ROUGE, VOLET, VOLET_BLEU);

    private Palettes()
    {
    }
}
