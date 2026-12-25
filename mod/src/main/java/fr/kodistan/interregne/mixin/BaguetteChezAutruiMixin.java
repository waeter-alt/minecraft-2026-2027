package fr.kodistan.interregne.mixin;

import com.ldtteam.structurize.items.ItemBuildTool;
import com.minecolonies.core.colony.permissions.ColonyPermissionEventHandler;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The build wand used in the air of another town: it changes nothing in the world, and client/build/BaguettePortee says itself
 * why it stays closed. MineColonies refused the click with a second message, then with levitation when it was repeated.
 * What the wand places is still checked on its own.
 */
@Mixin(value = ColonyPermissionEventHandler.class, remap = false)
public abstract class BaguetteChezAutruiMixin
{
    @Inject(method = "onRightClickItem", at = @At("HEAD"), cancellable = true)
    private void interregne$laisserLaBaguette(final PlayerInteractEvent.RightClickItem event, final CallbackInfo ci)
    {
        if (event.getItemStack().getItem() instanceof ItemBuildTool)
        {
            ci.cancel();
        }
    }
}
