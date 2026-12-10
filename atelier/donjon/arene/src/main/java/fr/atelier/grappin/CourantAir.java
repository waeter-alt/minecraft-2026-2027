// [claude-build] Un courant d'air de la Tour des Souffles : un bloc INVISIBLE, sans collision ni contour, pose devant une bouche a vent. Il dit
// dans quel sens (`facing`) et a quelle force (`force`, 1 a 3) l'air pousse. La poussee est calculee chez le joueur, comme tout mouvement de
// joueur : dans le vol de la paravoile (ParavoileClient) et, a pied, pour les seuls courants de travers (CourantAirClient). Le bloc montre le
// courant par des filets de vent et de la poussiere aspiree (animateTick, FiletVent, PoussiereVent : cote client).
// Il n'est volontairement PAS de l'air (pas de .air()) : un serveur dont allow-flight vaut false ne compte pas comme « flottant » un joueur
// qui touche un bloc, donc une montee dans un courant ne l'expulse pas.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
     * Le courant se voit (client seulement) : des filets de vent (FiletVent) filent dans son sens, d'autant plus nombreux, rapides et longs qu'il
     * est fort ; une file de blocs sur deux en emet (en damier), pour qu'un grand courant se lise sans boucher la vue. A son entree (le bloc
     * dont le voisin d'amont n'est pas du courant), des grains de poussiere sont aspires. Tout est force : seul repere d'un courant, ces
     * particules restent quel que soit le reglage « Particules » du joueur.
     */
    @Override
    public void animateTick(BlockState etat, Level niveau, BlockPos pos, RandomSource alea) {
        Direction sens = etat.getValue(SENS);
        int force = etat.getValue(FORCE);
        double v = FiletVentCalcul.vitesse(force);
        int travers1 = sens.getAxis() == Direction.Axis.X ? pos.getZ() : pos.getX();        // les deux coordonnees en travers du courant
        int travers2 = sens.getAxis() == Direction.Axis.Y ? pos.getZ() : pos.getY();
        if (Math.floorMod(travers1 + travers2, 2) == 0 && alea.nextDouble() < FiletVentCalcul.chance(force)) {
            niveau.addAlwaysVisibleParticle(Grappin.FILET_VENT.get(), true, pos.getX() + alea.nextDouble(), pos.getY() + alea.nextDouble(),
                    pos.getZ() + alea.nextDouble(), sens.getStepX() * v, sens.getStepY() * v, sens.getStepZ() * v);
        }
        if (alea.nextInt(3) != 0 || niveau.getBlockState(pos.relative(sens.getOpposite())).getBlock() instanceof CourantAir) {
            return;
        }
        for (int n = 1 + alea.nextInt(2); n > 0; n--) {
            double r = 0.6 * v;
            niveau.addAlwaysVisibleParticle(Grappin.POUSSIERE_VENT.get(), true, pos.getX() + entree(sens, Direction.Axis.X, alea),
                    pos.getY() + entree(sens, Direction.Axis.Y, alea), pos.getZ() + entree(sens, Direction.Axis.Z, alea),
                    sens.getStepX() * r, sens.getStepY() * r, sens.getStepZ() * r);
        }
    }

    /** Ou nait un grain sur un axe : contre la face d'amont du bloc le long du courant, n'importe ou en travers. */
    private static double entree(Direction sens, Direction.Axis axe, RandomSource alea) {
        if (sens.getAxis() != axe) {
            return alea.nextDouble();
        }
        double d = 0.25 * alea.nextDouble();
        return sens.getAxisDirection() == Direction.AxisDirection.POSITIVE ? d : 1 - d;
    }
}
