package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.Mat;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The materials of the church, each the custom block (interregne:&lt;name&gt;) when the registry has it and a vanilla
 * stand-in otherwise, like {@code Palettes}: the checks and previews run without the game.
 */
public final class EgliseMats
{
    public static final Mat RUNIQUE     = Mat.kit("pierre_runique", Blocks.CHISELED_STONE_BRICKS);
    public static final Mat VITRAIL_BLEU   = Mat.kit("vitrail_bleu", Blocks.BLUE_STAINED_GLASS);
    public static final Mat VITRAIL_ROUGE  = Mat.kit("vitrail_rouge", Blocks.RED_STAINED_GLASS);
    public static final Mat VITRAIL_OR     = Mat.kit("vitrail_or", Blocks.YELLOW_STAINED_GLASS);
    public static final Mat VITRAIL_VERT   = Mat.kit("vitrail_vert", Blocks.LIME_STAINED_GLASS);
    public static final Mat VITRAIL_VIOLET = Mat.kit("vitrail_violet", Blocks.PURPLE_STAINED_GLASS);
    public static final Mat CADRAN      = Mat.kit("cadran_horloge", Blocks.SMOOTH_QUARTZ);
    public static final Mat TABLEAU     = Mat.kit("tableau_groupes", Blocks.SPRUCE_PLANKS);

    private EgliseMats()
    {
    }

    /**
     * The surface of portal {@code index} (see {@link PortalDefs}) in a frame whose opening runs along {@code axis}.
     */
    public static BlockState portal(final int index, final Direction.Axis axis)
    {
        final Block block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("interregne", "portail_surface")).orElse(null);
        if (block instanceof PortalBlock portal)
        {
            return portal.of(index, axis);
        }
        return Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis);
    }
}
