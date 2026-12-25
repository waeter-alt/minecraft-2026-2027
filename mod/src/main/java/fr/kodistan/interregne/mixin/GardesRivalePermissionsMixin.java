package fr.kodistan.interregne.mixin;

import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.permissions.Permissions;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The guards of the tutorial's rival fight the player who storms it, and he may strike them: MineColonies asks these rights
 * before either. A hostile rank would give them too, but any rank makes the player a member of the rival (isColonyMember).
 */
@Mixin(value = Permissions.class, remap = false)
public abstract class GardesRivalePermissionsMixin
{
    @Shadow
    @Final
    private Colony colony;

    @Inject(method = "hasPermission(Lnet/minecraft/world/entity/player/Player;Lcom/minecolonies/api/colony/permissions/Action;)Z", at = @At("HEAD"), cancellable = true)
    private void interregne$assautDeLaRivale(final Player player, final Action action, final CallbackInfoReturnable<Boolean> cir)
    {
        if ((action == Action.GUARDS_ATTACK || action == Action.ATTACK_CITIZEN || action == Action.HURT_CITIZEN)
              && WarAssaults.affronteLaRivale(player, colony))
        {
            cir.setReturnValue(true);
        }
    }
}
