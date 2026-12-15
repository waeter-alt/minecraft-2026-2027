package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Mat;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/**
 * Small pieces the casino and the archery range share: kit blocks with a vanilla stand-in, trees, hedges, lamp posts,
 * flower beds. Everything is drawn on a canvas in the building's own frame.
 */
final class Deco
{
    static final Mat BANC          = Mat.kit("banc", Blocks.SPRUCE_STAIRS);
    static final Mat CIBLE         = Mat.kit("cible_tir", Blocks.TARGET);
    static final Mat MANNEQUIN     = Mat.kit("mannequin_armure", Blocks.IRON_BARS);
    static final Mat ENSEIGNE_CIBLE = Mat.kit("enseigne_cible", Blocks.OAK_WALL_SIGN);
    static final Mat ENSEIGNE_DE   = Mat.kit("enseigne_de", Blocks.OAK_WALL_SIGN);
    static final Mat ENSEIGNE_PIECE = Mat.kit("enseigne_piece", Blocks.OAK_WALL_SIGN);
    static final Mat BANNIERE      = Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
    static final Mat LANTERNE_RUE  = Mat.kit("lanterne_rue", Blocks.LANTERN);
    static final Mat GEMME_GEANTE  = Mat.kit("gemme_geante", Blocks.AMETHYST_BLOCK);
    static final Mat POT_GEANT     = Mat.kit("pot_geant", Blocks.DECORATED_POT);
    static final Mat TONNEAU       = Mat.kit("tonneau_couche", Blocks.BARREL);
    static final Mat PAVE_PLACE    = Mat.kit("pave_place", Blocks.STONE_BRICKS);
    static final Mat PAVE_B        = Mat.kit("pave_cite_b", Blocks.COBBLESTONE);
    static final Mat LUSTRE        = Mat.kit("lustre_dore", Blocks.LANTERN);
    // Kirri's Casino, with the city's own pieces as stand-ins
    static final Mat LUSTRE_CRISTAL = Mat.kit("kirriscasino:crystal_chandelier", LUSTRE);
    static final Mat LUSTRE_OR     = Mat.kit("kirriscasino:gold_chandelier", LUSTRE);
    static final Mat MARBRE_NOIR   = Mat.kit("kirriscasino:polished_black_marble", Blocks.POLISHED_BLACKSTONE);
    static final Mat JETONS        = Mat.kit("kirriscasino:chip_stack", Blocks.GOLD_BLOCK);
    static final Mat LION          = Mat.kit("kirriscasino:golden_lion_statue", GEMME_GEANTE);
    static final Mat FONTAINE_OR   = Mat.kit("kirriscasino:coin_fountain", GEMME_GEANTE);
    static final Mat NEON_CASINO   = Mat.kit("kirriscasino:neon_sign_casino", ENSEIGNE_DE);
    static final Mat NEON_777      = Mat.kit("kirriscasino:neon_sign_777", ENSEIGNE_DE);
    static final Mat PAS_DE_TIR    = Mat.kit("pas_de_tir", Blocks.OAK_PLANKS);
    static final Mat TABLEAU       = Mat.kit("tableau_scores", Blocks.OAK_PLANKS);
    static final Mat JARDINIERE    = Mat.kit("jardiniere", Blocks.FLOWERING_AZALEA_LEAVES);
    // B2b (conception §7, §7.1): the casino's envelope, its panel of bulbs and the big wall banner
    static final Mat CREPI_NOIR    = Mat.kit("crepi_noir", Blocks.BLACK_CONCRETE);
    static final Mat CREPI_VIOLET  = Mat.kit("crepi_violet", Blocks.PURPLE_TERRACOTTA);
    static final Mat NEON_CYAN     = Mat.kit("neon_cyan", Blocks.LIGHT_BLUE_CONCRETE);
    static final Mat CADRE_DORE    = Mat.kit("cadre_dore", Blocks.GOLD_BLOCK);
    static final Mat AMPOULE       = Mat.kit("ampoule_casino", Blocks.REDSTONE_LAMP);
    static final Mat BANNIERE_GRANDE = Mat.kit("banniere_imperiale_grande", Blocks.RED_WALL_BANNER);

    private Deco()
    {
    }

    /** A casino bulb on a wall facing {@code out}, in one of the two phases that blink in turn. */
    static BlockState ampoule(final Direction out, final boolean phase)
    {
        final BlockState s = AMPOULE.facing(out);
        return s.hasProperty(AmpouleBlock.PHASE) ? s.setValue(AmpouleBlock.PHASE, phase) : s;
    }

    static BlockState leaves(final Block leaf)
    {
        return leaf.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    /**
     * A small round tree: a trunk and a ball of leaves, oak or cherry.
     */
    static void tree(final Canvas c, final int x, final int y, final int z, final long seed, final boolean cherry)
    {
        final Random r = new Random(seed + x * 31L + z * 17L);
        final int h = 4 + r.nextInt(2);
        final BlockState log = (cherry ? Blocks.CHERRY_LOG : Blocks.OAK_LOG).defaultBlockState();
        final BlockState leaf = leaves(cherry ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES);
        for (int i = 1; i <= h; i++)
        {
            c.set(x, y + i, z, log);
        }
        final int cy = y + h;
        for (int dy = -1; dy <= 2; dy++)
        {
            final int rad = dy <= 0 ? 2 : dy == 1 ? 1 : 0;
            for (int dx = -rad; dx <= rad; dx++)
            {
                for (int dz = -rad; dz <= rad; dz++)
                {
                    if (Math.abs(dx) + Math.abs(dz) <= rad + (rad == 2 ? 1 : 0))
                    {
                        c.setIfAir(x + dx, cy + dy, z + dz, leaf);
                    }
                }
            }
        }
    }

    /**
     * A lamp post: a fence post and a lantern on top, {@code height} blocks tall.
     */
    static void lamp(final Canvas c, final int x, final int y, final int z, final int height)
    {
        for (int i = 1; i <= height; i++)
        {
            c.set(x, y + i, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
        }
        final BlockState l = Blocks.LANTERN.defaultBlockState();
        c.set(x, y + height + 1, z, l.hasProperty(LanternBlock.HANGING) ? l.setValue(LanternBlock.HANGING, false) : l);
    }

    /**
     * A hedge along a straight line, {@code height} blocks tall on top of {@code y}.
     */
    static void hedge(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y, final int height)
    {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
        {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
            {
                for (int i = 1; i <= height; i++)
                {
                    c.setIfAir(x, y + i, z, leaves(i == height && Brush.noise(7, x, y, z) < 0.3 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
                }
            }
        }
    }

    /**
     * Grass with wild flowers on the ground of this box (the ground block is set, the flowers on top).
     */
    static void meadow(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y, final long seed, final double flowers)
    {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
        {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
            {
                c.set(x, y, z, Blocks.GRASS_BLOCK.defaultBlockState());
                final double n = Brush.noise(seed, x, y, z);
                if (n < flowers)
                {
                    c.set(x, y + 1, z, Brush.flower(seed, x, y, z));
                }
                else if (n < flowers + 0.25)
                {
                    c.set(x, y + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                }
                else
                {
                    c.set(x, y + 1, z, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    /**
     * A standing banner pole: a post {@code height} tall with a banner of the given colour hanging at the top, facing
     * {@code out}.
     */
    static void flag(final Canvas c, final int x, final int y, final int z, final int height, final Block banner)
    {
        for (int i = 1; i <= height; i++)
        {
            c.set(x, y + i, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
        }
        c.set(x, y + height + 1, z, banner.defaultBlockState());
    }

    static BlockState facing(final Mat mat, final Direction d)
    {
        return mat.facing(d);
    }
}
