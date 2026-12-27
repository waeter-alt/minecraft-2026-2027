package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaIncognito;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An item picked up by someone a client does not know flies to that client's own player: the hidden admin's goes unsaid. */
@Mixin(LivingEntity.class)
public abstract class ArenaIncognitoPickupMixin
{
    @Inject(method = "take", at = @At("HEAD"), cancellable = true)
    private void interregne$unseenPickup(final Entity item, final int amount, final CallbackInfo ci)
    {
        if ((Object) this instanceof ServerPlayer player && ArenaIncognito.is(player))
        {
            player.connection.send(new ClientboundTakeItemEntityPacket(item.getId(), player.getId(), amount));
            ci.cancel();
        }
    }
}
