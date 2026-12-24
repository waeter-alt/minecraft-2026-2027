package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.minecolonies.core.event.EventHandler;
import net.minecraft.world.item.UseAnim;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * MineColonies refuses a stranger's click on a hut block a second time, out of the town's permissions
 * ({@link ProtectionEnGuerreMixin}): the hut stays shut, but what he holds is eaten.
 */
@Mixin(value = EventHandler.class, remap = false)
public abstract class MangerFaceAUneHutteMixin
{
    @WrapWithCondition(method = "onPlayerInteract(Lnet/neoforged/neoforge/event/entity/player/PlayerInteractEvent$RightClickBlock;)V",
      at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/event/entity/player/PlayerInteractEvent$RightClickBlock;setCanceled(Z)V", ordinal = 0))
    private static boolean interregne$mangerQuandMeme(final PlayerInteractEvent.RightClickBlock event, final boolean refus)
    {
        final UseAnim usage = event.getItemStack().getUseAnimation();
        if (usage != UseAnim.EAT && usage != UseAnim.DRINK)
        {
            return true;
        }
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
        return false;
    }
}
