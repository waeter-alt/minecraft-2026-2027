package fr.kodistan.interregne.mixin;

import fr.kodistan.interregne.arena.ArenaIncognito;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The sounds and level effects an admin hidden in an arena makes are his alone ({@link ArenaIncognito#quietly}). */
@Mixin(PlayerList.class)
public abstract class ArenaIncognitoSoundsMixin
{
    @Inject(method = "broadcast", at = @At("HEAD"), cancellable = true)
    private void interregne$hisAlone(@Nullable final Player except, final double x, final double y, final double z, final double radius,
      final ResourceKey<Level> dimension, final Packet<?> packet, final CallbackInfo ci)
    {
        final ServerPlayer only = ArenaIncognito.only();
        if (only != null)
        {
            if (only != except && only.level().dimension() == dimension && only.distanceToSqr(x, y, z) < radius * radius)
            {
                only.connection.send(packet);
            }
            ci.cancel();
        }
    }

    @Inject(method = "broadcastAll(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/resources/ResourceKey;)V", at = @At("HEAD"), cancellable = true)
    private void interregne$hisAloneToo(final Packet<?> packet, final ResourceKey<Level> dimension, final CallbackInfo ci)
    {
        final ServerPlayer only = ArenaIncognito.only();
        if (only != null)
        {
            if (only.level().dimension() == dimension)
            {
                only.connection.send(packet);
            }
            ci.cancel();
        }
    }
}
