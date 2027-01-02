package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaFaim;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hunger stands still in an arena: nothing lost, nothing healed by it ({@link ArenaFaim} heals instead). */
@Mixin(FoodData.class)
public abstract class ArenaFaimMixin
{
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void interregne$stillInAnArena(final Player player, final CallbackInfo ci)
    {
        if (ArenaFaim.still(player))
        {
            ci.cancel();
        }
    }
}
