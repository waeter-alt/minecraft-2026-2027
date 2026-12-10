// [claude-build] Le grand soufflet de la Tour des Souffles : decor qui s'anime. Les fonctions du donjon alternent `pompe` (gonfle /
// comprime) quand la Tour reprend son souffle. `facing` = le cote ou part la buse.
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class Soufflet extends HorizontalDirectionalBlock {
    public static final BooleanProperty POMPE = BooleanProperty.create("pompe");
    public static final MapCodec<Soufflet> CODEC = simpleCodec(Soufflet::new);
    private static final VoxelShape GONFLE = Block.box(0, 0, 0, 16, 16, 16);
    private static final VoxelShape COMPRIME = Block.box(0, 0, 0, 16, 11, 16);

    public Soufflet(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POMPE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, POMPE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        return defaultBlockState().setValue(FACING, contexte.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return etat.getValue(POMPE) ? COMPRIME : GONFLE;
    }
}
