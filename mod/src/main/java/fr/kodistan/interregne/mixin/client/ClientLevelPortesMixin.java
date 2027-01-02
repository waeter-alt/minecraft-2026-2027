package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.cite.foule.FoulePortesClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A door the crowd opened on this client only is the server's again as soon as the server sets it. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelPortesMixin
{
    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
    private void interregne$porteDuServeur(final BlockPos pos, final BlockState state, final int flags, final CallbackInfo ci)
    {
        FoulePortesClient.serveur(pos);
    }
}
