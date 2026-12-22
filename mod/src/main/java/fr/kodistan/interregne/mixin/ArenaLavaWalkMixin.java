package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.gimmick.FeuParts;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Forge ardente of Le Feu (mod/docs/arenes-retours-1/1-forge.md): whoever wears the effect {@code forge_ardente}
 * stands on lava as a strider does. Read on both sides from the same synced effect, so the client's prediction and the
 * server's check of the movement agree. The engine gives a surface only to a lava source with no lava above it: a
 * flowing lava (a cascade) still swallows, the effect's immunity still holds there.
 */
@Mixin(LivingEntity.class)
public abstract class ArenaLavaWalkMixin
{
    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void interregne$standOnLavaWithTheForge(final FluidState fluid, final CallbackInfoReturnable<Boolean> cir)
    {
        // the fluid first: this is asked for every living entity near any fluid
        if (fluid.is(FluidTags.LAVA) && ((LivingEntity) (Object) this).hasEffect(FeuParts.forgeArdente()))
        {
            cir.setReturnValue(true);
        }
    }
}
