// [claude-build] Entite du moulinet de la chambre des rotors, utile au rendu seulement : son mouvement (MoulinetCalcul), rien n'est sauvegarde.
// Le datapack ne change que `tourne` (meme bloc) : l'entite reste, et le moulinet garde son elan d'un reglage a l'autre.
package fr.atelier.grappin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class RotorVentEntite extends BlockEntity {
    final MoulinetCalcul mouvement;

    public RotorVentEntite(BlockPos pos, BlockState etat) {
        super(IlesBlocs.ROTOR_VENT_ENTITE.get(), pos, etat);
        mouvement = new MoulinetCalcul(pos.asLong());
    }
}
