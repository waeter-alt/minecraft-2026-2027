package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.cite.CiteGarde;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LecternMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A lectern of the imperial city opens for reading (cite.CiteGarde), but its "Take Book" button does nothing for a
 * visitor: no event covers it, and the menu knows no position, so the reader's own spot decides.
 */
@Mixin(LecternMenu.class)
public abstract class LecternMenuMixin
{
    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void interregne$keepTheCitysBooks(final Player player, final int id, final CallbackInfoReturnable<Boolean> cir)
    {
        // 3: the menu's "Take Book" button
        if (id == 3 && !player.level().isClientSide() && CiteGarde.livreRefuse(player))
        {
            cir.setReturnValue(false);
        }
    }
}
