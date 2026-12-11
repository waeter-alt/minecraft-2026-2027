// [claude-build] Une moitie d'arc en ogive : la retombee d'un cote (`cote`), la courbe qui monte vers l'autre. Deux moities face a face
// font une arche. `facing` : le cote que regarde sa face (le dos de qui la pose).
package fr.atelier.grappin;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ArcBlond extends Block {
    public enum Cote implements StringRepresentable {
        GAUCHE, DROITE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final DirectionProperty FACADE = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Cote> COTE = EnumProperty.create("cote", Cote.class);
    private static final Map<String, VoxelShape> FORMES = new HashMap<>();

    static {
        for (Cote cote : Cote.values()) {
            for (Direction facade : Direction.Plane.HORIZONTAL) {
                VoxelShape forme = Shapes.empty();
                for (double[] b : new double[][] {{0, 0, 4, 4, 16, 12}, {0, 10, 4, 16, 16, 12}}) {      // la retombee, puis le haut de la courbe
                    double[] c = cote == Cote.GAUCHE ? b : new double[] {16 - b[3], b[1], b[2], 16 - b[0], b[4], b[5]};
                    double[] t = StationLogique.tourner(c, (int) (facade.toYRot() / 90 + 2));
                    forme = Shapes.or(forme, Block.box(t[0], t[1], t[2], t[3], t[4], t[5]));
                }
                FORMES.put(cote + "/" + facade, forme);
            }
        }
    }

    public ArcBlond(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACADE, Direction.NORTH).setValue(COTE, Cote.GAUCHE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACADE, COTE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        Direction regard = contexte.getHorizontalDirection();
        // la moitie visee decide de la retombee : a gauche de qui pose, on pose la retombee gauche
        double dx = contexte.getClickLocation().x - contexte.getClickedPos().getX() - 0.5;
        double dz = contexte.getClickLocation().z - contexte.getClickedPos().getZ() - 0.5;
        Direction droite = regard.getClockWise();
        boolean aDroite = dx * droite.getStepX() + dz * droite.getStepZ() > 0;
        return defaultBlockState().setValue(FACADE, regard.getOpposite()).setValue(COTE, aDroite ? Cote.GAUCHE : Cote.DROITE);
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return FORMES.get(etat.getValue(COTE) + "/" + etat.getValue(FACADE));
    }
}
