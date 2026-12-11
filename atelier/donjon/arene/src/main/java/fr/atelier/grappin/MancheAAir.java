// [claude-build] La manche a air, temoin d'un courant : `facing` = le cote ou part sa toile, `force` 0 molle (le vent dort), 1 a demi,
// 2 tendue (il souffle). Les fonctions du donjon changent `force` en meme temps qu'elles posent ou retirent le courant.
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class MancheAAir extends HorizontalDirectionalBlock {
    public static final IntegerProperty FORCE = IntegerProperty.create("force", 0, 2);
    public static final MapCodec<MancheAAir> CODEC = simpleCodec(MancheAAir::new);
    private static final VoxelShape MAT = Block.box(6, 0, 6, 10, 16, 10);

    public MancheAAir(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.EAST).setValue(FORCE, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, FORCE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        return defaultBlockState().setValue(FACING, contexte.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return MAT;
    }
}
