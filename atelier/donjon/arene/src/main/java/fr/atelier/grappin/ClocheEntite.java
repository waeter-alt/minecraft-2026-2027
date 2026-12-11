// [claude-build] Donnees d'affichage de la cloche de racine, cote client : depuis quand elle sonne. Rien n'est sauvegarde : au
// chargement elle est dessinee immobile, meme si elle est encore enfoncee.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class ClocheEntite extends BlockEntity {
    final AnimationState sonner = new AnimationState();
    private Boolean dernier;                   // dernier etat vu (null : jamais dessinee)

    public ClocheEntite(BlockPos pos, BlockState etat) {
        super(DonjonBlocs.CLOCHE_ENTITE.get(), pos, etat);
    }

    /** Appele a chaque image : la cloche se balance quand on vient de la sonner. */
    void suivre(boolean sonnee, int tick) {
        if (dernier != null && dernier == sonnee) {
            return;
        }
        if (sonnee) {
            sonner.start(DonjonLogique.depart(dernier == null, tick));
        }
        dernier = sonnee;
    }
}
