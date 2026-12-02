// [claude-build] Une bouche a vent murale (vers la droite ou vers la gauche de qui la regarde) : son dos contre le mur, `facing` = le cote ou
// regarde sa facade. Comme BoucheAir, elle ne pousse rien elle-meme (blocs CourantAir poses devant) et ses etats `actif` et `force` servent au
// donjon et au dessin.
package fr.atelier.grappin;

import java.util.EnumMap;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BoucheMurale extends HorizontalDirectionalBlock {
    public static final BooleanProperty ACTIF = BoucheAir.ACTIF;
    public static final IntegerProperty FORCE = CourantAir.FORCE;
    public static final MapCodec<BoucheMurale> CODEC = simpleCodec(BoucheMurale::new);

    /** Le caisson de la bouche, facade au nord : le quart du bloc adosse au mur sud. */
    private static final double[] CAISSON = {0, 0, 11, 16, 16, 16};
    private static final Map<Direction, VoxelShape> FORMES = new EnumMap<>(Direction.class);

    static {
        for (Direction cote : Direction.Plane.HORIZONTAL) {
            double[] t = StationLogique.tourner(CAISSON, (int) (cote.toYRot() / 90 + 2));    // toYRot : sud 0, ouest 90, nord 180, est 270
            FORMES.put(cote, Block.box(t[0], t[1], t[2], t[3], t[4], t[5]));
        }
    }

    public BoucheMurale(Properties proprietes) {
        super(proprietes);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ACTIF, false).setValue(FORCE, 2));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(FACING, ACTIF, FORCE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext contexte) {
        Direction face = contexte.getClickedFace();
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : contexte.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return FORMES.get(etat.getValue(FACING));
    }
}
