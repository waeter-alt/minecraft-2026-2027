// [claude-build] L'echelle de service de la Station (modele atelier/modeles/station/echelle_station.bbmodel) : une echelle de Minecraft (on y grimpe grace au tag minecraft:climbable,
// elle garde l'eau : le datapack la mouille et la seche avec les niveaux de la Grande Cuve), incassable.
package fr.atelier.grappin;

import net.minecraft.world.level.block.LadderBlock;

public class EchelleStation extends LadderBlock {
    public EchelleStation(Properties proprietes) {
        super(proprietes);
    }
}
