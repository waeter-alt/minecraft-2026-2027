// [claude-build] La cloche de racine du Donjon Suspendu : un bouton de Minecraft (memes etats, meme signal, reste enfonce 1,5 s) dessine
// par le code (ClocheRendu, depuis atelier/modeles/donjon/cloche_racine.bbmodel) : on la sonne, elle se balance et son battant d'ambre
// s'allume. Elle ramene devant les trois portes : c'est le datapack du donjon qui agit, comme pour les cloches de la Tour des Souffles.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ClocheRacine extends ButtonBlock implements EntityBlock {
    private static final VoxelShape SOL = Block.box(1, 0, 2, 15, 15, 14);
    private static final VoxelShape PLAFOND = Block.box(1, 1, 2, 15, 16, 14);
    private static final VoxelShape VERS_NORD = Block.box(1, 2, 1, 15, 14, 16);
    private static final VoxelShape VERS_SUD = Block.box(1, 2, 0, 15, 14, 15);
    private static final VoxelShape VERS_OUEST = Block.box(1, 2, 1, 16, 14, 15);
    private static final VoxelShape VERS_EST = Block.box(0, 2, 1, 15, 14, 15);

    public ClocheRacine(Properties proprietes) {
        super(BlockSetType.IRON, 30, proprietes);
    }

    @Override
    protected SoundEvent getSound(boolean appuye) {
        return appuye ? SoundEvents.BELL_BLOCK : SoundEvents.BELL_RESONATE;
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

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState etat) {
        return new ClocheEntite(pos, etat);
    }

    @Override
    protected RenderShape getRenderShape(BlockState etat) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }
}
