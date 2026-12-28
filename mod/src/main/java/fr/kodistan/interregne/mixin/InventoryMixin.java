package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.tutorial.CaseUne;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The empty slot a new object takes during the tutorial ({@link CaseUne}); -1 still means full. */
@Mixin(Inventory.class)
public abstract class InventoryMixin
{
    @Shadow
    @Final
    public Player player;

    @Inject(method = "getFreeSlot", at = @At("HEAD"), cancellable = true)
    private void interregne$caseUneLibre(final CallbackInfoReturnable<Integer> cir)
    {
        if (player instanceof final ServerPlayer joueur)
        {
            final int place = CaseUne.place(joueur);
            if (place >= 0)
            {
                cir.setReturnValue(place);
            }
        }
    }
}
