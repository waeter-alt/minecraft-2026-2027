package fr.kodistan.interregne.mixin;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.core.network.messages.client.OpenCantFoundColonyWarningMessage;
import com.minecolonies.core.network.messages.server.GetColonyInfoMessage;
import fr.kodistan.interregne.colony.Fondation;
import fr.kodistan.interregne.colony.FondationLimites;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Opening the founding window of a town hall: a creative player, or an admin's test player with his pass, is never sent
 * to the "destroy your old colony" warning, so they can found several colonies (see {@link CreateColonyMessageMixin}).
 * <p>
 * A town hall standing where no town may be founded (colony.Fondation: a starting camp unpacked too close to the city, a
 * hut block set by hand) gets our « cannot found » window with the missing distance, and is picked up as MineColonies' own
 * refusals are.
 */
@Mixin(value = GetColonyInfoMessage.class, remap = false)
public abstract class GetColonyInfoMessageMixin
{
    @Shadow
    BlockPos pos;

    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void interregne$foundingLimits(final IPayloadContext ctx, final ServerPlayer sender, final CallbackInfo ci)
    {
        if (sender == null)
        {
            return;
        }
        final FondationLimites.Refus refus = Fondation.refus(sender.level(), pos);
        if (refus != null)
        {
            new OpenCantFoundColonyWarningMessage(Component.translatable(refus.cle(), refus.manque()), pos, false).sendToPlayer(sender);
            ci.cancel();
            return;
        }
        // A member of a town, or a player still waiting after leaving one, founds nothing (politics/membres)
        final String membre = fr.kodistan.interregne.politics.membres.Membres.refusFondation(sender);
        if (membre != null)
        {
            new OpenCantFoundColonyWarningMessage(Component.literal(membre), pos, false).sendToPlayer(sender);
            ci.cancel();
        }
    }

    @Redirect(method = "onExecute", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/api/colony/IColonyManager;getIColonyByOwner(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;)Lcom/minecolonies/api/colony/IColony;"))
    private IColony interregne$creativeMayFoundSeveral(final IColonyManager manager, final Level world, final Player sender)
    {
        return fr.kodistan.interregne.admin.AdminTesteur.mayFoundSeveral(sender) ? null : manager.getIColonyByOwner(world, sender);
    }
}
