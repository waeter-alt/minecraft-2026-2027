package fr.kodistan.interregne.mixin.client;

import com.ldtteam.blockui.BOScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * {@code JoueurDirect}'s referee journal: which BlockUI pane lies under the cursor, in the window's own coordinates.
 */
@Mixin(value = BOScreen.class, remap = false)
public interface BOScreenJoueurAccess
{
    @Invoker("calcRelativeX")
    double interregne$relX(double x);

    @Invoker("calcRelativeY")
    double interregne$relY(double y);
}
