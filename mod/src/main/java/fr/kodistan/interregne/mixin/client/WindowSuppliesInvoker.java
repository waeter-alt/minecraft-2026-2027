package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.client.gui.WindowSupplies;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * The style choice of MineColonies' starting camp placement, opened from the build mode.
 */
@Mixin(value = WindowSupplies.class, remap = false)
public interface WindowSuppliesInvoker
{
    /** « supplycamp », « supplyship » or « nethership »: what the window being opened places. */
    @Accessor("type")
    static String interregne$type()
    {
        throw new AssertionError();
    }

    @Invoker("switchPackClicked")
    void interregne$switchPack();
}
