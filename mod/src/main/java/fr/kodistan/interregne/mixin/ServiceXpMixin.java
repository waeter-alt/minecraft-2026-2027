package fr.kodistan.interregne.mixin;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.core.entity.citizen.citizenhandlers.CitizenExperienceHandler;
import fr.kodistan.interregne.production.ServiceHuts;
import fr.kodistan.interregne.production.ServiceRules;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Every citizen gains more experience with the town's schools and libraries ({@link ServiceHuts#xpPercent(com.minecolonies.api.colony.IColony)}).
 */
@Mixin(value = CitizenExperienceHandler.class, remap = false)
public abstract class ServiceXpMixin
{
    @Shadow
    @Final
    private AbstractEntityCitizen citizen;

    @ModifyVariable(method = "addExperience", at = @At("HEAD"), argsOnly = true)
    private double interregne$schoolBonus(final double xp)
    {
        if (xp <= 0 || citizen.level().isClientSide())
        {
            return xp;
        }
        final ICitizenData data = citizen.getCitizenData();
        return data == null || data.getColony() == null ? xp : ServiceRules.withBonus(xp, ServiceHuts.xpPercent(data.getColony()));
    }
}
