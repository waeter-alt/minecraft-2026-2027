package fr.kodistan.interregne.mixin.client;

import com.ldtteam.structurize.client.gui.AbstractBlueprintManipulationWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * What the build mode asks of MineColonies' unseen placement window of the starting camp or ship: the ground style (camp or
 * ship) and the confirmation, which checks the ground and sends the order.
 */
@Mixin(value = AbstractBlueprintManipulationWindow.class, remap = false)
public interface AbstractBlueprintManipulationWindowAccessor
{
    @Accessor("groundstyle")
    int interregne$groundstyle();

    @Invoker("confirmClicked")
    void interregne$confirm();
}
