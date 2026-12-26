package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaIncognito;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A hidden admin earns no advancement in the arena: it would be announced to the whole server, with his name. */
@Mixin(PlayerAdvancements.class)
public abstract class ArenaIncognitoAdvancementsMixin
{
    @Shadow
    private ServerPlayer player;

    @Inject(method = "award", at = @At("HEAD"), cancellable = true)
    private void interregne$untold(final AdvancementHolder advancement, final String criterion, final CallbackInfoReturnable<Boolean> cir)
    {
        if (ArenaIncognito.is(player))
        {
            cir.setReturnValue(false);
        }
    }
}
