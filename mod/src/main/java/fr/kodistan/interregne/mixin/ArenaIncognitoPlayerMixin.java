package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.kodistan.interregne.arena.ArenaIncognito;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An admin hidden in an arena ({@link ArenaIncognito}) is sent to nobody's client: no body, no name, nothing in hand. */
@Mixin(ServerPlayer.class)
public abstract class ArenaIncognitoPlayerMixin
{
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void interregne$unseen(final ServerPlayer viewer, final CallbackInfoReturnable<Boolean> cir)
    {
        if (ArenaIncognito.is((ServerPlayer) (Object) this))
        {
            cir.setReturnValue(false);
        }
    }

    @WrapMethod(method = "doTick")
    private void interregne$quietTick(final Operation<Void> original)
    {
        ArenaIncognito.quietly((ServerPlayer) (Object) this, original::call);
    }
}
