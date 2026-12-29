package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.deplacement.Suivi;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Un coffre, un four ou une hutte change pendant qu'un bâtiment se prépare à partir : voir {@link Suivi}. */
@Mixin(Level.class)
public abstract class SuiviContenuMixin
{
    @Inject(method = "blockEntityChanged", at = @At("HEAD"))
    private void interregne$suivre(final BlockPos pos, final CallbackInfo ci)
    {
        Suivi.contenu((Level) (Object) this, pos);
    }
}
