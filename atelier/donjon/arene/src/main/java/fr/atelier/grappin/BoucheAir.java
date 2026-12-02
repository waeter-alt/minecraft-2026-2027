// [claude-build] Une bouche a vent posee au sol (ascendante) ou au plafond (descendante) de la Tour des Souffles. Elle ne pousse rien
// elle-meme : ce sont les blocs CourantAir poses devant elle. `actif` change son modele (rubans lumineux) et sa lumiere ; `force` (1 a 3)
// repete celle du courant, pour que le donjon la lise sur la bouche. Modeles : atelier/modeles/souffles/ (atelier/scripts/souffles_modeles.sh) ;
// ils debordent du bloc (les rubans), la forme reste celle de la grille ou de la hotte.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BoucheAir extends Block {
    public static final BooleanProperty ACTIF = BooleanProperty.create("actif");
    public static final IntegerProperty FORCE = CourantAir.FORCE;

    private final VoxelShape forme;

    public BoucheAir(Properties proprietes, VoxelShape forme) {
        super(proprietes);
        this.forme = forme;
        registerDefaultState(defaultBlockState().setValue(ACTIF, false).setValue(FORCE, 2));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> constructeur) {
        constructeur.add(ACTIF, FORCE);
    }

    @Override
    protected VoxelShape getShape(BlockState etat, BlockGetter niveau, BlockPos pos, CollisionContext contexte) {
        return forme;
    }
}
