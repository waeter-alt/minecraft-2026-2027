package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.war.CampsVus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A colony member's glowing outline takes their colony's color. The outline reads {@code getTeamColor}, which only
 * knows the 16 vanilla team colors; colony colors are RGB (see {@link ColonyColors}). In an assault, blue or red comes
 * first ({@link CampsVus}, empty on the server).
 */
@Mixin(value = Entity.class, remap = false)
public abstract class PlayerTeamColorMixin
{
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true, remap = false)
    private void interregne$colonyColor(final CallbackInfoReturnable<Integer> cir)
    {
        if ((Object) this instanceof Player player)
        {
            final Integer camp = CampsVus.contour(player);
            final Integer color = camp != null ? camp : ColonyColors.of(player);
            if (color != null)
            {
                cir.setReturnValue(color);
            }
        }
    }
}
