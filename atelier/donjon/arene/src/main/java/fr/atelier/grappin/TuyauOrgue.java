// [claude-build] Les tuyaux d'orgue de la Tour des Souffles : trois tubes ; `sonne` allume le souffle qui sort de leurs bouches (les
// fonctions du donjon le changent et jouent les notes).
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

public class TuyauOrgue extends HorizontalDirectionalBlock {
    public static final BooleanProperty SONNE = BooleanProperty.create("sonne");
    public static final MapCodec<TuyauOrgue> CODEC = simpleCodec(TuyauOrgue::new);
    private static final VoxelShape FORME = Block.box(1, 0, 3, 15, 16, 13);
    private static final VoxelShape FORME_DE_COTE = Block.box(3, 0, 1, 13, 16, 15);

    public TuyauOrgue(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SONNE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, SONNE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        return defaultBlockState().setValue(FACING, contexte.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return etat.getValue(FACING).getAxis() == Direction.Axis.Z ? FORME : FORME_DE_COTE;
    }
}
