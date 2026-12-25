package fr.kodistan.interregne.mixin;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.network.messages.server.DecorationBuildRequestMessage;
import fr.kodistan.interregne.colony.BuildContext;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remember who requested a decoration (walls, roads, quarry pits...), so the instant builder knows who pays. The order is
 * not created in onExecute but once its plan is loaded, a few ticks later: the requester has to be there at that moment,
 * otherwise nobody pays.
 */
@Mixin(value = DecorationBuildRequestMessage.class, remap = false)
public abstract class DecorationBuildRequestMessageMixin
{
    @Unique
    private ServerPlayer interregne$demandeur;

    @Inject(method = "onExecute", at = @At("HEAD"))
    private void interregne$retenir(final IPayloadContext ctx, final ServerPlayer player, final CallbackInfo ci)
    {
        interregne$demandeur = player;
    }

    @Inject(method = "lambda$onExecute$2", at = @At("HEAD"))
    private void interregne$begin(final IColony colony, final Blueprint blueprint, final CallbackInfo ci)
    {
        BuildContext.begin(interregne$demandeur);
    }

    @Inject(method = "lambda$onExecute$2", at = @At("RETURN"))
    private void interregne$end(final IColony colony, final Blueprint blueprint, final CallbackInfo ci)
    {
        BuildContext.end();
    }
}
