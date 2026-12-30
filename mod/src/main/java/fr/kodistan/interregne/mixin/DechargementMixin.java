package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;
import java.util.function.BooleanSupplier;

/**
 * Un chunk à décharger pendant que ses voisins se génèrent se remet aussitôt dans la file : le jeu le reprenait en boucle jusqu'à
 * épuiser les 50 ms du tick. Un déplacement demande les futures terres de la ville, donc déclenchait cela. Chacun ne passe plus
 * qu'une fois par tick.
 */
@Mixin(ChunkMap.class)
public abstract class DechargementMixin
{
    @Unique
    private int interregne$restants;

    @Inject(method = "processUnloads", at = @At("HEAD"))
    private void interregne$compter(final BooleanSupplier temps, final CallbackInfo ci)
    {
        interregne$restants = -1;
    }

    @WrapOperation(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/util/Queue;poll()Ljava/lang/Object;"))
    private Object interregne$unSeulPassage(final Queue<Runnable> file, final Operation<Object> prendre)
    {
        if (interregne$restants < 0)
        {
            interregne$restants = file.size();
        }
        return interregne$restants-- > 0 ? prendre.call(file) : null;
    }
}
