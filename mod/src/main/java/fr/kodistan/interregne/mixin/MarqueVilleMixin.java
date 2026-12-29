package fr.kodistan.interregne.mixin;

import com.minecolonies.core.colony.Colony;
import fr.kodistan.interregne.deplacement.Retenue;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * La ville dit quel déplacement elle connaît. Dans son propre NBT : MineColonies avale une erreur d'écriture et garde l'ancien, dont
 * l'ancienne marque reste alors vraie.
 */
@Mixin(value = Colony.class, remap = false)
public abstract class MarqueVilleMixin
{
    @Inject(method = "write", at = @At("HEAD"))
    private void interregne$marquer(final CompoundTag tag, final HolderLookup.Provider registres, final CallbackInfoReturnable<CompoundTag> cir)
    {
        tag.putInt(Retenue.MARQUE, Retenue.marque(ServerLifecycleHooks.getCurrentServer()));
    }
}
