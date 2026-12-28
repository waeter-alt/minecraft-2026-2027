package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.kodistan.interregne.tutorial.CaseUne;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tells {@link CaseUne} an object picked up from the ground from one handed over: both go through {@code Inventory.add}. */
@Mixin(ItemEntity.class)
public abstract class ItemEntityRamassageMixin
{
    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean interregne$ramasser(final Inventory inventaire, final ItemStack stack, final Operation<Boolean> original)
    {
        return CaseUne.ramasser(() -> original.call(inventaire, stack));
    }
}
