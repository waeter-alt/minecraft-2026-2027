// [claude-build] La colonne cannelee de pierre blonde : un pilier de 12 pixels, couche selon l'axe comme une buche.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ColonneBlonde extends RotatedPillarBlock {
    private static final VoxelShape EN_X = box(0, 2, 2, 16, 14, 14), EN_Y = box(2, 0, 2, 14, 16, 14), EN_Z = box(2, 2, 0, 14, 14, 16);

    public ColonneBlonde(Properties proprietes) {
        super(proprietes);
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return switch (etat.getValue(AXIS)) {
            case X -> EN_X;
            case Y -> EN_Y;
            case Z -> EN_Z;
        };
    }
}
