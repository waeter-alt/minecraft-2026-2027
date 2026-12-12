package fr.kodistan.interregne.mixin;

import com.mojang.serialization.Lifecycle;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Vanilla calls a world "experimental" as soon as it has a dimension beyond the three of its own, and a singleplayer
 * world then stops on a backup question every time it is opened (UiShot and RouteShot time out on it). The arena
 * dimensions (interregne:arene_*) are plain data dimensions: they do not make a world experimental. Any other
 * non-vanilla dimension still does.
 */
@Mixin(WorldDimensions.class)
public abstract class WorldDimensionsMixin
{
    @Inject(method = "bake", at = @At("RETURN"), cancellable = true)
    private void interregne$ourDimensionsAreStable(final Registry<LevelStem> stemRegistry, final CallbackInfoReturnable<WorldDimensions.Complete> cir)
    {
        final WorldDimensions.Complete complete = cir.getReturnValue();
        final Registry<LevelStem> dimensions = complete.dimensions();
        if (dimensions.registryLifecycle() == Lifecycle.stable())
        {
            return;
        }
        boolean ours = false;
        for (final Holder.Reference<LevelStem> stem : dimensions.holders().toList())
        {
            if (InterregneMod.MODID.equals(stem.key().location().getNamespace()))
            {
                ours = true;
            }
            else if (dimensions.registrationInfo(stem.key()).map(info -> info.lifecycle() != Lifecycle.stable()).orElse(true))
            {
                return;
            }
        }
        if (!ours)
        {
            return;
        }
        final MappedRegistry<LevelStem> stable = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        dimensions.holders().forEach(stem -> stable.register(stem.key(), stem.value(), new RegistrationInfo(Optional.empty(), Lifecycle.stable())));
        cir.setReturnValue(new WorldDimensions.Complete(stable.freeze(), complete.specialWorldProperty()));
    }
}
