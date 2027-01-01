package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.war.AssaultTroop;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No blow takes more than a fifth of a citizen's health: an assault troop's does on a guard, as the guard's does on it. At
 * level 5, 10 became 8 on one side only.
 */
@Mixin(value = EntityCitizen.class, remap = false)
public abstract class PlafondDegatsGardeMixin
{
    @ModifyExpressionValue(method = "handleDamagePerformed", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(FF)F", ordinal = 0))
    private float interregne$sansPlafond(final float plafonne, @Local(argsOnly = true) final DamageSource source, @Local(argsOnly = true) final float degats)
    {
        return source.getEntity() instanceof AssaultTroop && Garrison.kindOf(((EntityCitizen) (Object) this).getCitizenData()) >= 0 ? degats : plafonne;
    }
}
