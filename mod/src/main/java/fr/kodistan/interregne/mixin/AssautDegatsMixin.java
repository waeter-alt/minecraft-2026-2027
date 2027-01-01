package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.colony.jobs.AbstractJobGuard;
import com.minecolonies.core.entity.citizen.EntityCitizen;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A raided town's citizens take no damage from players: not so for its guards, struck by the players who storm it. The other
 * citizens still take none, whatever hits them (a sword's sweep, an arrow, a spell), but for the tutorial's rival.
 */
@Mixin(value = EntityCitizen.class, remap = false)
public abstract class AssautDegatsMixin
{
    @ModifyExpressionValue(method = "checkIfValidDamageSource",
      at = @At(value = "INVOKE", target = "Lcom/minecolonies/api/colony/managers/interfaces/IRaiderManager;isRaided()Z"))
    private boolean interregne$assaut(final boolean raided, @Local(argsOnly = true) final DamageSource source)
    {
        final EntityCitizen citizen = (EntityCitizen) (Object) this;
        final IColony colony = citizen.getCitizenColonyHandler().getColony();
        if (colony == null || !(source.getEntity() instanceof Player player) || !WarAssaults.affronte(player, colony))
        {
            return raided;
        }
        return !(citizen.getCitizenJobHandler().getColonyJob() instanceof AbstractJobGuard) && !WarAssaults.affronteLaRivale(player, colony);
    }
}
