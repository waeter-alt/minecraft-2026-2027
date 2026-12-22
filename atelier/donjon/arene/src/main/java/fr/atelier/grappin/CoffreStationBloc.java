// [claude-build] Le coffre du Donjon de la Station (Luca, 16/12 : un coffre dans la direction artistique de chaque donjon) : une caisse de
// materiel de la station de pompage (atelier/modeles/station/coffre_station.bbmodel, atelier/scripts/coffre_station_3d.py), un seul bloc.
// Il se comporte comme un coffre simple : 27 cases (CoffreStationEntite, NBT Items ou LootTable, posables par commande), clic droit pour
// l'ouvrir, le couvercle se leve tant qu'on regarde dedans ; il peut etre noye (waterlogged), comme les coffres des salles inondees.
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
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class CoffreStationBloc extends Block implements EntityBlock, SimpleWaterloggedBlock {
    public static final MapCodec<CoffreStationBloc> CODEC = simpleCodec(CoffreStationBloc::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    /** La caisse et son couvercle (sans le petit volant), comme la boite d'un coffre de Minecraft. */
    private static final VoxelShape FORME = Block.box(0.5, 0, 0.5, 15.5, 14.5, 15.5);

    public CoffreStationBloc(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(WATERLOGGED, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, OPEN, WATERLOGGED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        boolean eau = contexte.getLevel().getFluidState(contexte.getClickedPos()).getType() == Fluids.WATER;
        return defaultBlockState().setValue(FACING, contexte.getHorizontalDirection().getOpposite()).setValue(WATERLOGGED, eau);
    }

    @Override
    protected FluidState getFluidState(BlockState etat) {
        return etat.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(etat);
    }

    @Override
    protected BlockState updateShape(BlockState etat, Direction cote, BlockState voisin, LevelAccessor niveau, BlockPos pos, BlockPos posVoisin) {
        if (etat.getValue(WATERLOGGED)) {
            niveau.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(niveau));
        }
        return super.updateShape(etat, cote, voisin, niveau, pos, posVoisin);
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return FORME;
    }

    @Override
    protected void onRemove(BlockState etat, Level niveau, BlockPos pos, BlockState nouveau, boolean deplace) {
        Containers.dropContentsOnDestroy(etat, nouveau, niveau, pos);
        super.onRemove(etat, niveau, pos, nouveau, deplace);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState etat, Level niveau, BlockPos pos, Player joueur, BlockHitResult coup) {
        if (niveau.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (niveau.getBlockEntity(pos) instanceof CoffreStationEntite coffre) {
            joueur.openMenu(coffre);
        }
        return InteractionResult.CONSUME;
    }

    /** Relance de ContainerOpenersCounter (comme le tonneau) : referme le couvercle si plus personne ne regarde dedans. */
    @Override
    protected void tick(BlockState etat, ServerLevel niveau, BlockPos pos, RandomSource alea) {
        if (niveau.getBlockEntity(pos) instanceof CoffreStationEntite coffre) {
            coffre.verifierOuverture();
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState etat) {
        return new CoffreStationEntite(pos, etat);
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
