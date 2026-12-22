// [claude-build] Le coffre des racines du Donjon Suspendu (modele atelier/modeles/donjon/coffre_racines.bbmodel, dessine par CoffreRacinesRendu) :
// un coffre simple de 27 cases qui remplace le coffre de Minecraft dans le donjon. Il se pose et se remplit comme lui, par une commande :
//   setblock ~ ~ ~ donjon:coffre_racines[facing=south]{Items:[{Slot:13b,id:"donjon:cle_verte",count:1}]}  (ou {LootTable:"..."})
// Clic droit : le couvercle s'ouvre et l'inventaire aussi ; il se referme quand plus personne ne regarde dedans.
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class CoffreRacinesBloc extends Block implements EntityBlock {
    public static final MapCodec<CoffreRacinesBloc> CODEC = simpleCodec(CoffreRacinesBloc::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final VoxelShape FORME = Block.box(0.5, 0, 0.5, 15.5, 15, 15.5);

    public CoffreRacinesBloc(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        return defaultBlockState().setValue(FACING, contexte.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return FORME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState etat, Level niveau, BlockPos pos, Player joueur, BlockHitResult coup) {
        if (niveau.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (niveau.getBlockEntity(pos) instanceof CoffreRacinesEntite coffre) {
            joueur.openMenu(coffre);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState etat, Level niveau, BlockPos pos, BlockState nouveau, boolean deplace) {
        Containers.dropContentsOnDestroy(etat, nouveau, niveau, pos);
        super.onRemove(etat, niveau, pos, nouveau, deplace);
    }

    /** Relance de ContainerOpenersCounter (comme le tonneau) : referme le couvercle si plus personne ne regarde dedans. */
    @Override
    protected void tick(BlockState etat, ServerLevel niveau, BlockPos pos, RandomSource alea) {
        if (niveau.getBlockEntity(pos) instanceof CoffreRacinesEntite coffre) {
            coffre.verifierOuverture();
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState etat) {
        return new CoffreRacinesEntite(pos, etat);
    }

    @Override
    protected RenderShape getRenderShape(BlockState etat) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState etat) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState etat, Level niveau, BlockPos pos) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(niveau.getBlockEntity(pos));
    }

    @Override
    protected BlockState rotate(BlockState etat, Rotation rotation) {
        return etat.setValue(FACING, rotation.rotate(etat.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState etat, Mirror miroir) {
        return etat.rotate(miroir.getRotation(etat.getValue(FACING)));
    }

    @Override
    protected boolean isPathfindable(BlockState etat, PathComputationType type) {
        return false;
    }
}
