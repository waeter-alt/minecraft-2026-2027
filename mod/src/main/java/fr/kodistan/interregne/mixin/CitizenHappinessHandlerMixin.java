package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.entity.citizen.happiness.IHappinessModifier;
import com.minecolonies.core.colony.jobs.AbstractJobGuard;
import com.minecolonies.core.entity.citizen.citizenhandlers.CitizenHappinessHandler;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;

/**
 * Security no longer asks for a guard-to-citizen ratio (about 2 for 3): guards are bought, not drafted from the
 * population. A colony with no garrison at all leaves its citizens worried; one bought guard is enough to reassure
 * them. The "no guard near my home/work" chatter stays as MineColonies wrote it: it only checks for a nearby tower.
 * <p>
 * Being jobless and living in a small house (below level 3) are no longer needs: both factors are taken out of every
 * citizen, including the ones read back from an older save, and the jobless no longer weigh on their neighbours'
 * "social" factor. Their daily complaints are switched off in {@link InteractionValidatorInitializerMixin}.
 */
@Mixin(value = CitizenHappinessHandler.class, remap = false)
public abstract class CitizenHappinessHandlerMixin
{
    private static final double NO_GARRISON = 0.5;
    private static final List<String> REMOVED_FACTORS = List.of("unemployment", "homelessness");

    @Shadow
    public Map<String, IHappinessModifier> happinessFactors;

    @Inject(method = "<init>(Lcom/minecolonies/api/colony/ICitizenData;)V", at = @At("TAIL"))
    private void interregne$dropFactorsOnCreate(final ICitizenData data, final CallbackInfo ci)
    {
        REMOVED_FACTORS.forEach(happinessFactors::remove);
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void interregne$dropFactorsOnRead(final HolderLookup.Provider provider, final CompoundTag tag, final boolean persist, final CallbackInfo ci)
    {
        REMOVED_FACTORS.forEach(happinessFactors::remove);
    }

    @Inject(method = "getGuardFactor", at = @At("HEAD"), cancellable = true)
    private static void interregne$garrisonSecurity(final IColony colony, final CallbackInfoReturnable<Double> cir)
    {
        for (final ICitizenData citizen : colony.getCitizenManager().getCitizens())
        {
            if (citizen.getJob() instanceof AbstractJobGuard<?>)
            {
                cir.setReturnValue(1.0);
                return;
            }
        }
        cir.setReturnValue(NO_GARRISON);
    }

    /** MineColonies averages only the factors that differ from 1: a citizen with no worry at all divided zero by zero (« NaN / 10 »). */
    @ModifyReturnValue(method = "getHappiness", at = @At("RETURN"))
    private double interregne$sansSouci(final double happiness)
    {
        return Double.isNaN(happiness) ? 10.0 : happiness;
    }

    /**
     * MineColonies' own count, minus the jobless: share of citizens who are housed, healthy and fed.
     */
    @Inject(method = "getSocialModifier", at = @At("HEAD"), cancellable = true)
    private static void interregne$socialWithoutJobless(final IColony colony, final CallbackInfoReturnable<Double> cir)
    {
        final List<ICitizenData> citizens = colony.getCitizenManager().getCitizens();
        if (citizens.isEmpty())
        {
            cir.setReturnValue(1.0);
            return;
        }
        double troubles = 0;
        for (final ICitizenData citizen : citizens)
        {
            if (citizen.getHomeBuilding() == null)
            {
                troubles++;
            }
            if (citizen.getEntity().isPresent() && citizen.getCitizenDiseaseHandler().isSick())
            {
                troubles++;
            }
            if (citizen.getSaturation() <= 1)
            {
                troubles++;
            }
        }
        cir.setReturnValue((citizens.size() - troubles) / citizens.size());
    }
}
