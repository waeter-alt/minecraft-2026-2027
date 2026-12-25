package fr.kodistan.interregne.colony;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * The natural trees standing on a decoration's plan. A hut has them felled by its automatic ground; a decoration has none, and
 * its plan, laid over a wood, cut the trunks and left the tops in the air (a quarry's pit: a dozen floating trees).
 */
public final class ArbresEmprise
{
    /** A plan going down this much under its ground is a pit: the trees along its rim hang over it, they go too. */
    private static final int FOSSE = 4;

    private ArbresEmprise()
    {
    }

    /**
     * @param plan  turned as it will be placed
     * @param ancre where its anchor goes
     * @return a column to fell for each trunk, its ground unchanged
     */
    public static List<Sol.Cible> aAbattre(final ServerLevel level, final Blueprint plan, final BlockPos ancre)
    {
        final BlockPos origine = ancre.subtract(plan.getPrimaryBlockOffset());
        final int bord = BlueprintTagUtils.getGroundAnchorOffset(plan, 1) >= FOSSE ? Sol.ABATTAGE : 0;
        final boolean[][] pris = colonnes(plan);
        final List<Sol.Cible> cibles = new ArrayList<>();
        for (int x = -bord; x < plan.getSizeX() + bord; x++)
        {
            for (int z = -bord; z < plan.getSizeZ() + bord; z++)
            {
                if (!proche(pris, x, z, bord))
                {
                    continue;
                }
                final int pied = pied(level, origine.getX() + x, origine.getZ() + z, origine.getY());
                if (pied != Integer.MIN_VALUE)
                {
                    cibles.add(new Sol.Cible(origine.getX() + x, origine.getZ() + z, pied - 1, pied - 1, Sol.Nature.TALUS, true));
                }
            }
        }
        return cibles;
    }

    /** The columns where the plan writes something: its « leave what is there » blocks do not count. */
    private static boolean[][] colonnes(final Blueprint plan)
    {
        final BlockState[] palette = plan.getPalette();
        final boolean[] ecrit = new boolean[palette.length];
        for (int i = 0; i < palette.length; i++)
        {
            ecrit[i] = !BuiltInRegistries.BLOCK.getKey(palette[i].getBlock()).getNamespace().equals("structurize");
        }
        final boolean[][] pris = new boolean[plan.getSizeX()][plan.getSizeZ()];
        for (final short[][] couche : plan.getStructure())
        {
            for (int z = 0; z < couche.length; z++)
            {
                for (int x = 0; x < couche[z].length; x++)
                {
                    pris[x][z] |= ecrit[couche[z][x]];
                }
            }
        }
        return pris;
    }

    private static boolean proche(final boolean[][] pris, final int x, final int z, final int bord)
    {
        for (int i = Math.max(0, x - bord); i <= Math.min(pris.length - 1, x + bord); i++)
        {
            for (int j = Math.max(0, z - bord); j <= Math.min(pris[i].length - 1, z + bord); j++)
            {
                if (pris[i][j])
                {
                    return true;
                }
            }
        }
        return false;
    }

    /** The lowest log of the natural trunk of this column, from this height up, or {@code Integer.MIN_VALUE}. */
    private static int pied(final ServerLevel level, final int x, final int z, final int bas)
    {
        final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, 0, z);
        for (int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z); y >= bas; y--)
        {
            at.setY(y);
            if (!level.getBlockState(at).is(BlockTags.LOGS) || !Terrain.treeLog(level, at))
            {
                continue;
            }
            while (level.getBlockState(at.below()).is(BlockTags.LOGS))
            {
                at.move(0, -1, 0);
            }
            // A branch over a clear column belongs to a trunk found in its own column
            if (level.getBlockState(at.below()).is(BlockTags.DIRT))
            {
                return at.getY();
            }
            y = at.getY();
        }
        return Integer.MIN_VALUE;
    }
}
