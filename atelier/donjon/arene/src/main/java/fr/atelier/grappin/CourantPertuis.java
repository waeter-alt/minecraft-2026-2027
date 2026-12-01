// [claude-build] Le courant du pertuis de la Tour des Souffles : comme un courant de la Station (invisible, des bulles dans son sens), mais
// il pousse tout le monde sauf qui est leste, meme en rasant le fond, et aucune nage ne le remonte (CourantClient). La Station ne change pas.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class CourantPertuis extends CourantStation {
    public CourantPertuis(Properties proprietes) {
        super(proprietes);
    }

    /** Trois fois moins de bulles qu'a la Station : le pertuis est long et droit, elles bouchaient la vue. */
    @Override
    public void animateTick(BlockState etat, Level niveau, BlockPos pos, RandomSource alea) {
        if (alea.nextInt(3) == 0) {
            super.animateTick(etat, niveau, pos, alea);
        }
    }
}
