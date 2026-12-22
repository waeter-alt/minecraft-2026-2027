// [claude-build] Le rotor a vent de la chambre des rotors (Tour des Souffles) : un moulinet d'enfant, huit petales arc-en-ciel sur un baton
// (4.33.0). Le datapack passe `tourne` a vrai quand le souffle le traverse (il le laisse passer) ; l'helice tourne par RotorVentRendu.
// `phase` ne sert plus (les anciennes versions du datapack l'alternaient) : on la garde pour que leurs commandes restent valides.
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class RotorVent extends HorizontalDirectionalBlock implements EntityBlock {
    public static final BooleanProperty TOURNE = BooleanProperty.create("tourne");
    public static final IntegerProperty PHASE = IntegerProperty.create("phase", 0, 1);
    public static final MapCodec<RotorVent> CODEC = simpleCodec(RotorVent::new);
    private static final VoxelShape FORME = Block.box(0, 0, 4, 16, 16, 12);
    private static final VoxelShape FORME_DE_COTE = Block.box(4, 0, 0, 12, 16, 16);

    public RotorVent(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(TOURNE, false).setValue(PHASE, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, TOURNE, PHASE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState etat) {
        return new RotorVentEntite(pos, etat);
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
