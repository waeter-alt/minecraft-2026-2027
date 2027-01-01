package fr.kodistan.interregne.mixin.client;

import com.minecolonies.core.network.messages.client.OpenReactivateColonyMessage;
import fr.kodistan.interregne.client.colony.NomVilleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Taking over a town left in ruins opens our window to name it, not MineColonies' story.
 */
@Mixin(value = OpenReactivateColonyMessage.class, remap = false)
public abstract class ReprendreVilleMixin
{
    @Shadow
    private String closestName;

    @Shadow
    private int closestDistance;

    @Shadow
    private BlockPos townHallPos;


    @Inject(method = "onExecute", at = @At("HEAD"), cancellable = true)
    private void interregne$ourWindow(final IPayloadContext context, final Player player, final CallbackInfo ci)
    {
        NomVilleScreen.reprise(townHallPos, closestName, closestDistance);
        ci.cancel();
    }
}
