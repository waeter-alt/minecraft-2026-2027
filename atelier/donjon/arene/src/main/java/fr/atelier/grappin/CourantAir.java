// [claude-build] Un courant d'air de la Tour des Souffles : un bloc INVISIBLE, sans collision ni contour, pose devant une bouche a vent. Il dit
// dans quel sens (`facing`) et a quelle force (`force`, 1 a 3) l'air pousse. La poussee est calculee chez le joueur, comme tout mouvement de
// joueur : dans le vol de la paravoile (ParavoileClient) et, a pied, pour les seuls courants de travers (CourantAirClient). Le bloc montre le
// courant par des filets de particules qui partent dans son sens (animateTick, cote client).
// Il n'est volontairement PAS de l'air (pas de .air()) : un serveur dont allow-flight vaut false ne compte pas comme « flottant » un joueur
// qui touche un bloc, donc une montee dans un courant ne l'expulse pas.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class CourantAir extends Block {
    public static final DirectionProperty SENS = BlockStateProperties.FACING;
    public static final IntegerProperty FORCE = IntegerProperty.create("force", 1, 3);

    public CourantAir(Properties proprietes) {
        super(proprietes);
        registerDefaultState(defaultBlockState().setValue(SENS, Direction.UP).setValue(FORCE, 2));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(SENS, FORCE);
    }

    @Override
    protected RenderShape getRenderShape(BlockState etat) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return Shapes.empty();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState etat, BlockGetter niveau, BlockPos pos) {
        return true;
    }

    /**
     * Le courant se voit : des rubans de particules filent dans son sens (client seulement), d'autant plus vite qu'il est fort. Seule une file
     * de blocs sur cinq en emet, toujours la meme d'un bout a l'autre du courant : on lit des rubans, et un grand courant ne bouche pas la vue.
     * Ils sont forces : seul repere d'un courant, ils restent quel que soit le reglage « Particules » du joueur.
     */
    @Override
    public void animateTick(BlockState etat, Level niveau, BlockPos pos, RandomSource alea) {
        Direction sens = etat.getValue(SENS);
        int travers1 = sens.getAxis() == Direction.Axis.X ? pos.getZ() : pos.getX();        // les deux coordonnees en travers du courant
        int travers2 = sens.getAxis() == Direction.Axis.Y ? pos.getZ() : pos.getY();
        if (Math.floorMod(travers1 + 2 * travers2, 5) != 0 || alea.nextInt(4) != 0) {
            return;
        }
        double v = 0.12 + 0.08 * etat.getValue(FORCE);
        double x = pos.getX() + filet(sens, Direction.Axis.X, alea);
        double y = pos.getY() + filet(sens, Direction.Axis.Y, alea);
        double z = pos.getZ() + filet(sens, Direction.Axis.Z, alea);
        for (int i = 0; i < 3; i++) {                                                       // trois a la file : un trait, qui montre le sens
            double d = i * 0.3;
            niveau.addAlwaysVisibleParticle(ParticleTypes.END_ROD, true, x + sens.getStepX() * d, y + sens.getStepY() * d, z + sens.getStepZ() * d,
                    sens.getStepX() * v, sens.getStepY() * v, sens.getStepZ() * v);
        }
    }

    /** Ou nait la particule sur un axe : n'importe ou le long du courant, pres du milieu du bloc en travers. */
    private static double filet(Direction sens, Direction.Axis axe, RandomSource alea) {
        return sens.getAxis() == axe ? alea.nextDouble() : 0.4 + 0.2 * alea.nextDouble();
    }
}
