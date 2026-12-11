// [claude-build] Le bouton-carillon de la Tour des Souffles : un bouton de Minecraft (memes etats, meme signal) en forme de cloche, qui
// tinte. `rappel` : la cloche de rappel, nouee d'un ruban bleu, qui ramene au Fond du Puits (c'est le datapack qui agit).
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BoutonCarillon extends ButtonBlock {
    public static final BooleanProperty RAPPEL = BooleanProperty.create("rappel");
    private static final VoxelShape SOL = Block.box(2, 0, 2, 14, 12, 14);
    private static final VoxelShape PLAFOND = Block.box(2, 4, 2, 14, 16, 14);
    private static final VoxelShape VERS_NORD = Block.box(2, 2, 4, 14, 14, 16);
    private static final VoxelShape VERS_SUD = Block.box(2, 2, 0, 14, 14, 12);
    private static final VoxelShape VERS_OUEST = Block.box(4, 2, 2, 16, 14, 14);
    private static final VoxelShape VERS_EST = Block.box(0, 2, 2, 12, 14, 14);

    public BoutonCarillon(Properties proprietes) {
        super(BlockSetType.COPPER, 30, proprietes);
        registerDefaultState(defaultBlockState().setValue(RAPPEL, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        super.createBlockStateDefinition(constructeur);
        constructeur.add(RAPPEL);
    }

    @Override
    protected SoundEvent getSound(boolean appuye) {
        return appuye ? SoundEvents.BELL_BLOCK : SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return switch (etat.getValue(FACE)) {
            case FLOOR -> SOL;
            case CEILING -> PLAFOND;
            case WALL -> switch (etat.getValue(FACING)) {
                case NORTH -> VERS_NORD;
                case SOUTH -> VERS_SUD;
                case WEST -> VERS_OUEST;
                default -> VERS_EST;
            };
        };
    }
}
