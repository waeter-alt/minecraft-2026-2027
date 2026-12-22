package fr.kodistan.interregne.mixin;

import com.minecolonies.core.datalistener.model.Disease;
import com.minecolonies.core.entity.citizen.citizenhandlers.CitizenDiseaseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Makes a citizen sick whatever his immunity and the town's size, which {@code setDisease} checks: the tutorial's grievance
 * ({@link fr.kodistan.interregne.tutorial.Doleance}) must come to a town of four as well.
 */
@Mixin(value = CitizenDiseaseHandler.class, remap = false)
public interface CitizenDiseaseAccessor
{
    @Accessor("disease")
    void interregne$setDisease(Disease disease);
}
