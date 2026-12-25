package fr.kodistan.interregne.mixin;

import com.ldtteam.structurize.items.ItemBuildTool;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.permissions.ColonyPermissionEventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * The build wand in another town: client/build/BaguettePortee says itself why it stays closed. MineColonies refused the click
 * with a second message, then with levitation when it was repeated. In the air the wand changes nothing, so it passes; on a
 * block the click stays refused (a chest, a door), only without the message. What the wand places is still checked on its own.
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

    @Inject(method = "cancelEvent(Lnet/neoforged/bus/api/Event;Lnet/minecraft/world/entity/Entity;Lcom/minecolonies/core/colony/Colony;Lcom/minecolonies/api/colony/permissions/Action;Lnet/minecraft/core/BlockPos;Ljava/util/function/Consumer;)V",
      at = @At("HEAD"), cancellable = true)
    private void interregne$refuserSansMessage(final Event event, final Entity entity, final Colony colony, final Action action, final BlockPos pos,
      final Consumer<?> suite, final CallbackInfo ci)
    {
        if (event instanceof final PlayerInteractEvent.RightClickBlock clic && clic.getItemStack().getItem() instanceof ItemBuildTool)
        {
            clic.setCanceled(true);
            ci.cancel();
        }
    }
}
