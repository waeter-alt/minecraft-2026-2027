package fr.kodistan.interregne.mixin;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.minecolonies.core.network.messages.client.colony.OpenBuildingUIMessage;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.network.messages.client.OpenCantFoundColonyWarningMessage;
import fr.kodistan.interregne.colony.BuildContext;
import fr.kodistan.interregne.colony.Fondation;
import fr.kodistan.interregne.colony.FondationLimites;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * MineColonies lets a player own a single colony. A creative player (admin / test) may found as many as they like,
 * to link colonies together and test the routes between them.
 * <p>
 * Founding also orders the town hall's first level, as if the player had clicked "Build" in its window, so the
 * colony starts without a trip back to the hut block.
 * <p>
 * During the tutorial the town hall's window is not opened by the founding: no window ever opens by itself, the player
 * opens the hub from the hut block once the site is finished (Duncan's point 4, conception tutoriel-1b 2.6).
 */
@Mixin(value = CreateColonyMessage.class, remap = false)
public abstract class CreateColonyMessageMixin
{
    @Shadow
    @Final
    private BlockPos townHall;

    /**
     * Last net for a founding where no town may stand (colony.Fondation), whatever window sent it: refused with the same
     * window as the click on the town hall, which picks the block up. Creative or not.
     */
    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void interregne$foundingLimits(final IPayloadContext ctx, final ServerPlayer sender, final CallbackInfo ci)
    {
        if (sender == null)
        {
            return;
        }
        final FondationLimites.Refus refus = Fondation.refus(sender.level(), townHall);
        if (refus != null)
        {
            new OpenCantFoundColonyWarningMessage(Component.translatable(refus.cle(), refus.manque()), townHall, false).sendToPlayer(sender);
            ci.cancel();
            return;
        }
        // A member of a town, or a player still waiting after leaving one, founds nothing (politics/membres)
        final String membre = fr.kodistan.interregne.politics.membres.Membres.refusFondation(sender);
        if (membre != null)
        {
            new OpenCantFoundColonyWarningMessage(Component.literal(membre), townHall, false).sendToPlayer(sender);
            ci.cancel();
        }
    }

    @Redirect(method = "onExecute", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/api/colony/IColonyManager;getIColonyByOwner(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;)Lcom/minecolonies/api/colony/IColony;"))
    private IColony interregne$creativeMayFoundSeveral(final IColonyManager manager, final Level world, final Player sender)
    {
        // An admin playing as a test player holds a pass for one more town (admin/AdminTesteur)
        return fr.kodistan.interregne.admin.AdminTesteur.mayFoundSeveral(sender) ? null : manager.getIColonyByOwner(world, sender);
    }

    /** Right before the town hall window opens, so it already shows the work under way. */
    @Inject(method = "onExecute", at = @At(value = "NEW", target = "com/minecolonies/core/network/messages/client/colony/OpenBuildingUIMessage"))
    private void interregne$buildTownHall(final IPayloadContext ctx, final ServerPlayer sender, final CallbackInfo ci)
    {
        final IBuilding building = IColonyManager.getInstance().getBuilding(sender.level(), townHall);
        if (building == null || building.getBuildingLevel() > 0 || building.hasWorkOrder())
        {
            return;
        }
        fr.kodistan.interregne.economy.RegionalTreasury.get(sender.getServer())
          .credit(building.getColony(), fr.kodistan.interregne.Config.FOUNDING_TREASURY.get());
        BuildContext.begin(sender);
        try
        {
            building.requestUpgrade(sender, BlockPos.ZERO);
        }
        finally
        {
            BuildContext.end();
        }
    }

    @WrapWithCondition(method = "onExecute", at = @At(value = "INVOKE",
      target = "Lcom/minecolonies/core/network/messages/client/colony/OpenBuildingUIMessage;sendToPlayer(Lnet/minecraft/server/level/ServerPlayer;)V"))
    private boolean interregne$holdTownHallWindow(final OpenBuildingUIMessage message, final ServerPlayer player)
    {
        final IBuilding building = IColonyManager.getInstance().getBuilding(player.level(), townHall);
        return !fr.kodistan.interregne.tutorial.Tutorial.holdsFoundingWindow(player, building == null ? null : building.getColony());
    }
}
