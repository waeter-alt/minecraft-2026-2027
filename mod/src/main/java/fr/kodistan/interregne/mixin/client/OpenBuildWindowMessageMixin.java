package fr.kodistan.interregne.mixin.client;

import com.ldtteam.common.network.AbstractServerPlayMessage;
import com.minecolonies.core.network.messages.client.OpenBuildWindowMessage;
import com.minecolonies.core.network.messages.client.OpenDecoBuildWindowMessage;
import com.minecolonies.core.network.messages.client.OpenPlantationFieldBuildWindowMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A decoration, an amenity (road, wall, bridge…) or a plantation's field placed with the build tool no longer opens MineColonies' "build this
 * decoration" window: the player already validated in the build mode, so the order it would send is sent at once. The
 * price is paid server side as before; a refusal comes back as a chat line.
 */
@Mixin(value = OpenBuildWindowMessage.class, remap = false)
public abstract class OpenBuildWindowMessageMixin
{
    @Shadow
    protected abstract AbstractServerPlayMessage createWorkOrderMessage(BlockPos builder);

    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void interregne$buildWithoutWindow(final IPayloadContext context, final Player player, final CallbackInfo ci)
    {
        if ((Object) this instanceof OpenDecoBuildWindowMessage || (Object) this instanceof OpenPlantationFieldBuildWindowMessage)
        {
            // No builder chosen: the instant builder does the work, as when the window's list was left on its first line
            createWorkOrderMessage(BlockPos.ZERO).sendToServer();
            ci.cancel();
        }
    }
}
