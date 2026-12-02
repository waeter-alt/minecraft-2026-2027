// [claude-build] La plaque lestee de la Station (secteur B, la Chaufferie) : une seule plaque en tronc de pyramide (modeles atelier/modeles/station/plaque_station*.bbmodel). Seul un joueur
// LESTE (Cape lestee, les « bottes lourdes », touche V) debout dessus l'enfonce (CapeEvenements) : elle passe a `active`, s'abaisse et son embleme s'allume ; le datapack du donjon
// lit cet etat et la remet a sa remise a zero. Elle est noyee (waterlogged) dans la salle des chaudieres.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class PlaqueStation extends Block implements SimpleWaterloggedBlock {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final BooleanProperty EAU = BlockStateProperties.WATERLOGGED;
    private static final VoxelShape RELEVEE = Block.box(0, 0, 0, 16, 7, 16);
    private static final VoxelShape ENFONCEE = Block.box(0, 0, 0, 16, 3, 16);

    public PlaqueStation(Properties proprietes) {
        super(proprietes);
        registerDefaultState(defaultBlockState().setValue(ACTIVE, false).setValue(EAU, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(ACTIVE, EAU);
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return etat.getValue(ACTIVE) ? ENFONCEE : RELEVEE;
    }

    @Override
    protected FluidState getFluidState(BlockState etat) {
        return etat.getValue(EAU) ? Fluids.WATER.getSource(false) : super.getFluidState(etat);
    }

    @Override
    protected BlockState updateShape(BlockState etat, Direction direction, BlockState voisin, LevelAccessor niveau, BlockPos pos, BlockPos posVoisin) {
        if (etat.getValue(EAU)) {
            niveau.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(niveau));
        }
        return super.updateShape(etat, direction, voisin, niveau, pos, posVoisin);
    }
}
