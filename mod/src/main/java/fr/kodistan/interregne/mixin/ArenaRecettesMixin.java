package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaCamps;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lent equipment teaches no recipe (the « new recipes » notice came up in the middle of a fight). Only the recipes'
 * own advancements are refused, and only for the match: the same item got outside unlocks them as usual.
 */
@Mixin(PlayerAdvancements.class)
public abstract class ArenaRecettesMixin
{
    @Shadow
    private ServerPlayer player;

    @Inject(method = "award", at = @At("HEAD"), cancellable = true)
    private void interregne$noRecipe(final AdvancementHolder advancement, final String criterion, final CallbackInfoReturnable<Boolean> cir)
    {
        if (!advancement.value().rewards().recipes().isEmpty() && ArenaCamps.hasSession(player))
        {
            cir.setReturnValue(false);
        }
    }
}
