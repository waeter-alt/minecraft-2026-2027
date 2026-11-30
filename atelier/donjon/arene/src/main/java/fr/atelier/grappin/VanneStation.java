// [claude-build] La vanne de la Station : un barrage mince (voir BarrageStation) qui fait l'angle. La ou la porte tourne (mur courbe, coin d'une cage), le datapack pose la case avec
// un « bras » vers chaque case voisine de la porte (north, east, south, west) : un montant d'angle au centre et une demi-grille par bras (modeles vanne_station_poteau et
// vanne_station_bras). Sans bras, c'est la grille plate dans le plan de la propriete axis.
package fr.atelier.grappin;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class VanneStation extends BarrageStation {
    private static final Map<Direction, BooleanProperty> BRAS = Map.of(Direction.NORTH, BlockStateProperties.NORTH, Direction.EAST, BlockStateProperties.EAST,
            Direction.SOUTH, BlockStateProperties.SOUTH, Direction.WEST, BlockStateProperties.WEST);
    private static final VoxelShape MONTANT = Block.box(5.5, 0, 5.5, 10.5, 16, 10.5);
    private static final Map<Direction, VoxelShape> FORMES = Map.of(Direction.NORTH, Block.box(5.5, 0, 0, 10.5, 16, 5.5), Direction.EAST, Block.box(10.5, 0, 5.5, 16, 16, 10.5),
            Direction.SOUTH, Block.box(5.5, 0, 10.5, 10.5, 16, 16), Direction.WEST, Block.box(0, 0, 5.5, 5.5, 16, 10.5));

    public VanneStation(Properties proprietes) {
        super(proprietes);
        BlockState etat = defaultBlockState();                          // un booleen vaut « vrai » par defaut : les bras partent tous replies
        for (BooleanProperty bras : BRAS.values()) {
            etat = etat.setValue(bras, false);
        }
        registerDefaultState(etat);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        super.createBlockStateDefinition(constructeur);
        constructeur.add(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST);
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        VoxelShape angle = Shapes.empty();
        for (Map.Entry<Direction, BooleanProperty> bras : BRAS.entrySet()) {
            if (etat.getValue(bras.getValue())) {
                angle = Shapes.or(angle, FORMES.get(bras.getKey()));
            }
        }
        return angle.isEmpty() ? super.getShape(etat, niveau, pos, contexte) : Shapes.or(angle, MONTANT);
    }
}
