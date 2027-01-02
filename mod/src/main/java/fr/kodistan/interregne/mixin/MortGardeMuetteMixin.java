package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.war.WarAssaults;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Two red lines of chat for each guard who fell hid the spells in the middle of the battle. The recap counts them; a guard lost
 * outside a battle is still told, and so is any other citizen.
 */
@Mixin(value = EntityCitizen.class, remap = false)
public abstract class MortGardeMuetteMixin
{
    @WrapWithCondition(method = "die", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/api/util/MessageUtils$MessageBuilderColonyPlayerSelector;forManagers()V"))
    private boolean interregne$muetEnBataille(final MessageUtils.MessageBuilderColonyPlayerSelector message)
    {
        final EntityCitizen habitant = (EntityCitizen) (Object) this;
        final IColony ville = habitant.getCitizenColonyHandler().getColony();
        return ville == null || Garrison.kindOf(habitant.getCitizenData()) < 0 || !WarAssaults.hasAssault(ville);
    }
}
