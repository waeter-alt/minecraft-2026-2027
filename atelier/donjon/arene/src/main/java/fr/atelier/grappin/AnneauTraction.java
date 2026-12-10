// [claude-build] L'anneau de traction de la Tour des Souffles : un ancrage (tag donjon:ancrages) qui sert aussi d'interrupteur. Quand le crochet
// s'y prend (Crochet, des deux facons dont il s'accroche), la chaine sort et l'anneau passe a `tire` ; il le reste. Le datapack lit l'etat
// (la grille de la salle des Deux Souffles se leve). `facing` = le cote ou pend l'anneau ; la chaine est scellee au mur, derriere.
package fr.atelier.grappin;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class AnneauTraction extends HorizontalDirectionalBlock {
    public static final BooleanProperty TIRE = BooleanProperty.create("tire");
    public static final MapCodec<AnneauTraction> CODEC = simpleCodec(AnneauTraction::new);
    /** La plaque de scellement (au sud du bloc quand l'anneau regarde le nord) : c'est elle que le crochet touche s'il n'est pas aimante. */
    private static final VoxelShape PLAQUE_NORD = Block.box(1, 0, 11, 15, 16, 16);
    private static final VoxelShape PLAQUE_SUD = Block.box(1, 0, 0, 15, 16, 5);
    private static final VoxelShape PLAQUE_EST = Block.box(0, 0, 1, 5, 16, 15);
    private static final VoxelShape PLAQUE_OUEST = Block.box(11, 0, 1, 16, 16, 15);

    public AnneauTraction(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(TIRE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, TIRE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        return defaultBlockState().setValue(FACING, contexte.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return switch (etat.getValue(FACING)) {
            case NORTH -> PLAQUE_NORD;
            case SOUTH -> PLAQUE_SUD;
            case EAST -> PLAQUE_EST;
            default -> PLAQUE_OUEST;
        };
    }

    /** Le crochet vient de s'y prendre : l'anneau est tire (une seule fois). A appeler cote serveur. */
    static void accroche(Level niveau, BlockPos pos) {
        BlockState etat = niveau.getBlockState(pos);
        if (niveau.isClientSide || !(etat.getBlock() instanceof AnneauTraction) || etat.getValue(TIRE)) {
            return;
        }
        niveau.setBlock(pos, etat.setValue(TIRE, true), Block.UPDATE_ALL);
        niveau.playSound(null, pos, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1.0F, 0.7F);
        niveau.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5F, 1.6F);
    }
}
