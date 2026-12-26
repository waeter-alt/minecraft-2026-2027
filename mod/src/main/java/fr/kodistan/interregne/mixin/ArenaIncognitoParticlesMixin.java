package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaIncognito;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The particles an admin hidden in an arena makes are his alone ({@link ArenaIncognito#quietly}). */
@Mixin(ServerLevel.class)
public abstract class ArenaIncognitoParticlesMixin
{
    @Inject(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z", at = @At("HEAD"),
      cancellable = true)
    private void interregne$hisAlone(final ServerPlayer viewer, final boolean far, final double x, final double y, final double z,
      final Packet<?> packet, final CallbackInfoReturnable<Boolean> cir)
    {
        final ServerPlayer only = ArenaIncognito.only();
        if (only != null && viewer != only)
        {
            cir.setReturnValue(false);
        }
    }
}
