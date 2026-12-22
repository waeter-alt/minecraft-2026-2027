package fr.kodistan.interregne.mixin.spellengine;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.spell_engine.spellbinding.SpellBindingScreenHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * No scroll in the game any more (docs/rpg-liaison.md, « Plus de parchemins »): the table's second slot (lapis or
 * scroll) is swapped for one that takes nothing and is never drawn nor clickable. It stays in the menu, so the slot
 * numbers Spell Engine and the client agree on do not move.
 */
@Mixin(value = SpellBindingScreenHandler.class, remap = false)
public abstract class SpellBindingSansParcheminMixin
{
    @Shadow
    @Final
    private Container inventory;

    @ModifyArg(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
      at = @At(value = "INVOKE", target = "Lnet/spell_engine/spellbinding/SpellBindingScreenHandler;addSlot(Lnet/minecraft/world/inventory/Slot;)Lnet/minecraft/world/inventory/Slot;", ordinal = 1))
    private Slot interregne$emplacementFerme(final Slot original)
    {
        return new Slot(inventory, original.getContainerSlot(), original.x, original.y)
        {
            @Override
            public boolean mayPlace(final ItemStack stack)
            {
                return false;
            }

            @Override
            public boolean isActive()
            {
                return false;
            }
        };
    }
}
