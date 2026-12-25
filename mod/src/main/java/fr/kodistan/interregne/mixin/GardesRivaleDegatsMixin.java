package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A raided town's citizens take no damage from players: not so for the rival's guards during its assault. */
@Mixin(value = EntityCitizen.class, remap = false)
public abstract class GardesRivaleDegatsMixin
{
    @ModifyExpressionValue(method = "checkIfValidDamageSource",
      at = @At(value = "INVOKE", target = "Lcom/minecolonies/api/colony/managers/interfaces/IRaiderManager;isRaided()Z"))
    private boolean interregne$assautDeLaRivale(final boolean raided, @Local(argsOnly = true) final DamageSource source)
    {
        final IColony colony = ((EntityCitizen) (Object) this).getCitizenColonyHandler().getColony();
        return raided && !(colony != null && source.getEntity() instanceof Player player && WarAssaults.affronteLaRivale(player, colony));
    }
}
