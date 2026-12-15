package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.rpg.liaison.SortsPortes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * The "curios" spell source of Spell Engine (worn items whose spells join the weapon in hand) no longer sees scrolls
 * nor spell books: a spell is bound at the table, against Couronnes (SortsPortes).
 */
@Mixin(targets = "net.spell_engine.neoforge.compat.curios.CuriosCompat", remap = false)
public abstract class CuriosSortsPortesMixin
{
    @Inject(method = "getEquippedStacks", at = @At("RETURN"), cancellable = true)
    private static void interregne$sansParchemins(final Player player, final CallbackInfoReturnable<List<ItemStack>> cir)
    {
        cir.setReturnValue(SortsPortes.sansParcheminsNiLivres(cir.getReturnValue()));
    }
}
