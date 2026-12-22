package fr.kodistan.interregne.mixin;

import com.minecolonies.core.network.messages.server.AbstractColonyServerMessage;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Town members go only through our invitations (politics/membres): MineColonies' own doors to the member list are shut
 * for anyone but an operator. A modified client could still send the old Permissions screen's packets (add, remove,
 * change a rank), or abandon / delete its colony: they are dropped here, silently (no chat line, the screen that sent
 * them no longer exists).
 */
@Mixin(value = AbstractColonyServerMessage.class, remap = false)
public abstract class MembresPortesMixin
{
    @Inject(method = "onExecute(Lnet/neoforged/neoforge/network/handling/IPayloadContext;Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("HEAD"),
      cancellable = true)
    private void interregne$portesFermees(final IPayloadContext ctx, final ServerPlayer player, final CallbackInfo ci)
    {
        if (fr.kodistan.interregne.politics.membres.PortesFermees.refuse(this, player))
        {
            ci.cancel();
        }
    }
}
