package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.kodistan.interregne.deplacement.Retenue;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

/** Un fichier de données attend le journal d'un déplacement, et dit quel déplacement il connaît : voir {@link Retenue}. */
@Mixin(SavedData.class)
public abstract class RetenueDonneesMixin
{
    @Inject(method = "save(Ljava/io/File;Lnet/minecraft/core/HolderLookup$Provider;)V", at = @At("HEAD"), cancellable = true)
    private void interregne$retenir(final File fichier, final HolderLookup.Provider registres, final CallbackInfo ci)
    {
        if (Retenue.donneesRetenues())
        {
            ci.cancel();
        }
    }

    @WrapOperation(method = "save(Ljava/io/File;Lnet/minecraft/core/HolderLookup$Provider;)V", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/nbt/NbtUtils;addCurrentDataVersion(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag interregne$marquer(final CompoundTag racine, final Operation<CompoundTag> version)
    {
        racine.putInt(Retenue.MARQUE, Retenue.marque(ServerLifecycleHooks.getCurrentServer()));
        return version.call(racine);
    }
}
