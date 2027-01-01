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
 * During an assault, the town's guards fight the players who storm it, and they may strike them: MineColonies asks these
 * rights before either. Whoever fights there may also draw his bow, and walk over an item (each refusal wrote « Tu n'as pas
 * le droit » in the chat). The town's other citizens stay out of reach, but for the tutorial's rival, where nobody plays.
 * A hostile rank would give these rights too, but any rank makes the player a member of the town (isColonyMember).
 */
@Mixin(value = Permissions.class, remap = false)
public abstract class AssautPermissionsMixin
{
    @Shadow
    @Final
    private Colony colony;

    @Inject(method = "hasPermission(Lnet/minecraft/world/entity/player/Player;Lcom/minecolonies/api/colony/permissions/Action;)Z", at = @At("HEAD"), cancellable = true)
    private void interregne$assaut(final Player player, final Action action, final CallbackInfoReturnable<Boolean> cir)
    {
        final boolean ouvert = switch (action)
        {
            case GUARDS_ATTACK, HURT_CITIZEN -> WarAssaults.affronte(player, colony);
            case ATTACK_CITIZEN -> WarAssaults.affronteLaRivale(player, colony);
            case SHOOT_ARROW, THROW_POTION, PICKUP_ITEM -> WarAssaults.combat(player, colony);
            default -> false;
        };
        if (ouvert)
        {
            cir.setReturnValue(true);
        }
    }
}
