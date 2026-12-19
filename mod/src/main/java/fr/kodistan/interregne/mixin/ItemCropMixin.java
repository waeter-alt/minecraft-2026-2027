package fr.kodistan.interregne.mixin;

import com.minecolonies.core.items.ItemCrop;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Players plant MineColonies' vegetables by hand. MineColonies only lets a creative player do it and sends everyone else to
 * a farmer: a player now takes the creative path, which keeps the other conditions (its farmland, light, a free spot).
 */
@Mixin(value = ItemCrop.class, remap = false)
public abstract class ItemCropMixin
{
    @Redirect(method = "canPlace", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isCreative()Z", remap = true))
    private boolean interregne$anyoneMayPlant(final Player player)
    {
        return true;
    }
}
