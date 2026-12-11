// [claude-build] Le deflecteur de la chambre des rotors (Tour des Souffles) : un panneau de cuivre sur pivot. Un clic droit lui fait faire un
// quart de tour (dans le sens des aiguilles d'une montre) ; `facing` = le sens que sa fleche lumineuse donne au souffle. Le datapack lit l'etat
// et calcule le chemin du souffle. Le clic reussit toujours : avec le grappin en main, il ne lance donc pas le crochet.
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class Deflecteur extends HorizontalDirectionalBlock {
    public static final MapCodec<Deflecteur> CODEC = simpleCodec(Deflecteur::new);
    private static final VoxelShape FORME = Block.box(1, 0, 1, 15, 20, 15);

    public Deflecteur(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        return defaultBlockState().setValue(FACING, contexte.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return FORME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState etat, Level niveau, BlockPos pos, Player joueur, BlockHitResult visee) {
        if (!niveau.isClientSide) {
            niveau.setBlock(pos, etat.setValue(FACING, etat.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            niveau.playSound(null, pos, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 1.0F, 1.2F);
            niveau.playSound(null, pos, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.8F, 0.8F);
        }
        return InteractionResult.sidedSuccess(niveau.isClientSide);
    }
}
