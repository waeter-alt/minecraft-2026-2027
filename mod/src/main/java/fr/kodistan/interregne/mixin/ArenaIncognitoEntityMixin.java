package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaIncognito;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An arrow, a potion or an item coming out of nowhere would point at the hidden admin: only he sees what he throws. */
@Mixin(Entity.class)
public abstract class ArenaIncognitoEntityMixin
{
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void interregne$hisAlone(final ServerPlayer viewer, final CallbackInfoReturnable<Boolean> cir)
    {
        final ServerPlayer sender = ArenaIncognito.sender((Entity) (Object) this);
        if (sender != null && sender != viewer)
        {
            cir.setReturnValue(false);
        }
    }
}
